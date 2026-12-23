package uk.co.harcom.fieldcompanion.data

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseEncryptionTest {
    @Test
    fun keystoreWrappedKeyOpensEncryptedRoomDatabase() = runBlocking {
        // Use the instrumentation package, not the target app package: tests must never
        // create, replace, or inspect the user's real Field Companion database/key files.
        val context: Context = InstrumentationRegistry.getInstrumentation().context
        val firstKey = DatabaseKeyStore.loadOrCreate(context)
        val secondKey = DatabaseKeyStore.loadOrCreate(context)
        val passphrase = firstKey.copyOf()
        val databaseName = "cipher-test-${UUID.randomUUID()}.db"
        val databaseFile = context.getDatabasePath(databaseName)
        val database = try {
            assertArrayEquals("Keystore-wrapped key must be stable", firstKey, secondKey)
            System.loadLibrary("sqlcipher")
            Room.databaseBuilder(context, FieldDatabase::class.java, databaseName)
                .openHelperFactory(SupportOpenHelperFactory(passphrase))
                .build()
        } catch (error: Exception) {
            firstKey.fill(0)
            secondKey.fill(0)
            passphrase.fill(0)
            throw error
        }

        try {
            database.fieldDao().saveNote(NoteEntity("cipher-check", "Encrypted", "Room write test"))
            val saved = database.fieldDao().notes().first().single()
            assertEquals("Encrypted", saved.title)
        } finally {
            database.close()
        }

        try {
            assertTrue("Encrypted database file must exist", databaseFile.exists())
            assertTrue("Encrypted database file must not be empty", databaseFile.length() > 16)
            assertFalse("Database header must not be plain SQLite", hasPlainSqliteHeader(databaseFile))
        } finally {
            context.deleteDatabase(databaseName)
            firstKey.fill(0)
            secondKey.fill(0)
            passphrase.fill(0)
        }
    }

    private fun hasPlainSqliteHeader(file: File): Boolean {
        if (!file.exists() || file.length() < 16) return false
        val header = ByteArray(16)
        file.inputStream().use { input ->
            if (input.read(header) != header.size) return false
        }
        return header.contentEquals("SQLite format 3\\u0000".toByteArray(Charsets.US_ASCII))
    }
}
