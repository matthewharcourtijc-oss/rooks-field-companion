package uk.co.harcom.fieldcompanion

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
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

    @Test
    fun rendersOnlyFirstPdfPageWithinPreviewBoundsAndRejectsInvalidPdf() {
        val context = InstrumentationRegistry.getInstrumentation().context
        val valid = File(context.cacheDir, "preview-${System.nanoTime()}.pdf")
        val invalid = File(context.cacheDir, "invalid-${System.nanoTime()}.pdf")
        val document = PdfDocument()
        try {
            val page = document.startPage(PdfDocument.PageInfo.Builder(2400, 3200, 1).create())
            page.canvas.drawText("HARCOM PDF preview", 80f, 120f, Paint())
            document.finishPage(page)
            FileOutputStream(valid).use { document.writeTo(it) }

            val preview = decodePdfPreview(valid)
            assertNotNull("Valid PDF should render its first page", preview)
            assertTrue("PDF preview width must be bounded", preview!!.width <= 1200)
            assertTrue("PDF preview height must be bounded", preview.height <= 1200)
            preview.recycle()

            invalid.writeText("not a PDF")
            assertNull("Invalid PDF must fail closed", decodePdfPreview(invalid))
        } finally {
            document.close()
            valid.delete()
            invalid.delete()
        }
    }


    @Test
    fun textPreviewReadsOnlyTheConfiguredBound() {
        val context = InstrumentationRegistry.getInstrumentation().context
        val file = File(context.cacheDir, "text-preview-${System.nanoTime()}.txt")
        try {
            file.writeText("A".repeat(12000))
            assertEquals(1024, readTextPreview(file, 1024)?.length)
        } finally {
            file.delete()
        }
    }

}
