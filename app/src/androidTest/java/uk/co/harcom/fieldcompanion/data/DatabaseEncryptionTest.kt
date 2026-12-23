package uk.co.harcom.fieldcompanion.data

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.security.SecureRandom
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
    fun keystoreKeyIsStableAndRoomDatabaseIsEncrypted() = runBlocking {
        val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
        val firstKey = DatabaseKeyStore.loadOrCreate(context)
        val secondKey = DatabaseKeyStore.loadOrCreate(context)
        assertArrayEquals(firstKey, secondKey)

        System.loadLibrary("sqlcipher")
        val databaseName = "cipher-test-${UUID.randomUUID()}.db"
        val passphrase = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val database = Room.databaseBuilder(
            context,
            FieldDatabase::class.java,
            databaseName
        )
            .openHelperFactory(SupportOpenHelperFactory(passphrase))
            .build()

        try {
            database.fieldDao().saveNote(NoteEntity("cipher-check", "Encrypted", "Room write test"))
            val saved = database.fieldDao().notes().first().single()
            assertEquals("Encrypted", saved.title)
        } finally {
            database.close()
        }

        val databaseFile = context.getDatabasePath(databaseName)
        try {
            assertTrue("Encrypted database file must exist", databaseFile.exists())
            assertTrue("Encrypted database file must not be empty", databaseFile.length() > 16)
            assertFalse("Database header must not be plain SQLite", hasPlainSqliteHeader(databaseFile))
        } finally {
            context.deleteDatabase(databaseName)
            passphrase.fill(0)
            firstKey.fill(0)
            secondKey.fill(0)
        }
    }

    private fun hasPlainSqliteHeader(file: File): Boolean {
        if (!file.exists() || file.length() < 16) return false
        val header = ByteArray(16)
        file.inputStream().use { input ->
            if (input.read(header) != header.size) return false
        }
        return header.contentEquals("SQLite format 3\u0000".toByteArray(Charsets.US_ASCII))
    }
}
