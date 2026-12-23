package uk.co.harcom.fieldcompanion.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal class DatabaseKeyRecoveryRequiredException(message: String, cause: Throwable? = null) :
    IllegalStateException(message, cause)

/**
 * Protects a random SQLCipher database key with a non-exportable Android Keystore AES-GCM key.
 * The wrapped key lives in noBackupFilesDir so Android Auto Backup cannot restore a DB without it.
 */
internal object DatabaseKeyStore {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "harcom.fieldcompanion.database.wrap.v1"
    private const val WRAPPED_KEY_FILE = "field-database-key.v1"
    private const val DB_NAME = "harcom-field-companion.db"
    private const val MAGIC = "HFCDBK01"
    private const val IV_BYTES = 12
    private const val DATABASE_KEY_BYTES = 32
    private const val GCM_TAG_BITS = 128

    @Synchronized
    fun loadOrCreate(context: Context): ByteArray {
        val wrappedFile = File(context.noBackupFilesDir, WRAPPED_KEY_FILE)
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }

        if (wrappedFile.exists()) {
            val wrappingKey = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
                ?: throw DatabaseKeyRecoveryRequiredException(
                    "The database wrapping key is unavailable. Restore from an encrypted backup; do not reset the database."
                )
            return try {
                unwrap(wrappedFile, wrappingKey)
            } catch (error: Exception) {
                throw DatabaseKeyRecoveryRequiredException(
                    "The database key could not be recovered. Existing data has been left untouched.",
                    error
                )
            }
        }

        if (context.getDatabasePath(DB_NAME).exists()) {
            throw DatabaseKeyRecoveryRequiredException(
                "The database exists but its protected key file is missing. Refusing to create a replacement key."
            )
        }

        // A key without its wrapped database key can only be a failed first-run setup.
        if (keyStore.containsAlias(KEY_ALIAS)) keyStore.deleteEntry(KEY_ALIAS)
        val wrappingKey = createWrappingKey()
        val databaseKey = ByteArray(DATABASE_KEY_BYTES).also { SecureRandom().nextBytes(it) }
        try {
            wrap(wrappedFile, wrappingKey, databaseKey)
            return databaseKey
        } catch (error: Exception) {
            databaseKey.fill(0)
            runCatching { keyStore.deleteEntry(KEY_ALIAS) }
            throw error
        }
    }

    private fun createWrappingKey(): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private fun wrap(file: File, key: SecretKey, databaseKey: ByteArray) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val encrypted = cipher.doFinal(databaseKey)
        val atomic = AtomicFile(file)
        val output = atomic.startWrite()
        try {
            output.write(MAGIC.toByteArray(Charsets.US_ASCII))
            output.write(cipher.iv)
            output.write(encrypted)
            output.fd.sync()
            atomic.finishWrite(output)
        } catch (error: Exception) {
            atomic.failWrite(output)
            throw error
        }
    }

    private fun unwrap(file: File, key: SecretKey): ByteArray {
        val expectedSize = MAGIC.length + IV_BYTES + DATABASE_KEY_BYTES + 16
        // Read at most the expected payload plus one byte. AtomicFile.openRead()
        // also recovers its backup after an interrupted atomic replacement.
        val bytes = ByteArray(expectedSize + 1)
        var total = 0
        try {
            AtomicFile(file).openRead().use { input ->
                while (total < bytes.size) {
                    val count = input.read(bytes, total, bytes.size - total)
                    if (count < 0) break
                    total += count
                }
            }
            if (total != expectedSize) throw GeneralSecurityException("Invalid wrapped-key file size.")
            val magic = bytes.copyOfRange(0, MAGIC.length).toString(Charsets.US_ASCII)
            if (magic != MAGIC) throw GeneralSecurityException("Unknown wrapped-key file format.")

            val iv = bytes.copyOfRange(MAGIC.length, MAGIC.length + IV_BYTES)
            val encrypted = bytes.copyOfRange(MAGIC.length + IV_BYTES, expectedSize)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            return cipher.doFinal(encrypted).also {
                if (it.size != DATABASE_KEY_BYTES) {
                    it.fill(0)
                    throw GeneralSecurityException("Invalid database key length.")
                }
            }
        } finally {
            bytes.fill(0)
        }
    }
}
