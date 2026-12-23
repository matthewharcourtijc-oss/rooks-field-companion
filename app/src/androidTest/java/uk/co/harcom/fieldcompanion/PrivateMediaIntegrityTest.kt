package uk.co.harcom.fieldcompanion

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import uk.co.harcom.fieldcompanion.data.MediaAssetEntity

@RunWith(AndroidJUnit4::class)
class PrivateMediaIntegrityTest {
    @Test
    fun verifiesImportedMediaAndRejectsTamperingAndPathTraversal() = runBlocking {
        // Instrumentation package storage is isolated from the user's real app data.
        val context = InstrumentationRegistry.getInstrumentation().context
        val mediaDir = File(context.filesDir, "media").apply { mkdirs() }
        val name = "integrity-${System.nanoTime()}.txt"
        val file = File(mediaDir, name)
        val original = "HARCOM private media integrity test".toByteArray()
        try {
            file.writeBytes(original)
            val digest = MessageDigest.getInstance("SHA-256").digest(original)
                .joinToString("") { "%02x".format(it) }
            val asset = MediaAssetEntity(
                id = "test",
                displayName = name,
                relativePath = "media/$name",
                mimeType = "text/plain",
                byteSize = original.size.toLong(),
                sha256 = digest
            )

            assertEquals(file.canonicalFile, verifyPrivateMedia(context, asset).canonicalFile)

            file.appendText("tampered")
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { verifyPrivateMedia(context, asset) }
            }

            val traversal = asset.copy(relativePath = "media/../$name")
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { verifyPrivateMedia(context, traversal) }
            }
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { deletePrivateMedia(context, traversal) }
            }
            assertTrue(file.exists())
        } finally {
            file.delete()
            mediaDir.delete()
        }
    }
}
