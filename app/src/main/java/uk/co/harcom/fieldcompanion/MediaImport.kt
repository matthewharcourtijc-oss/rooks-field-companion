package uk.co.harcom.fieldcompanion

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uk.co.harcom.fieldcompanion.data.MediaAssetEntity
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID

private const val MAX_MEDIA_BYTES = 25L * 1024L * 1024L

internal suspend fun importPickedMedia(context: Context, uri: Uri): MediaAssetEntity =
    withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val displayName = resolver.query(
            uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }?.take(180)?.takeIf { it.isNotBlank() } ?: "Imported file"

        val mime = resolver.getType(uri) ?: "application/octet-stream"
        require(mime.startsWith("image/") || mime == "application/pdf" || mime == "text/plain") {
            "This file type is not supported."
        }

        val mediaId = UUID.randomUUID().toString()
        val folder = File(context.filesDir, "media")
        check(folder.exists() || folder.mkdirs()) { "Could not create private media storage." }

        val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_").take(90).ifBlank { "file" }
        val temporary = File(folder, ".$mediaId.importing")
        val target = File(folder, "$mediaId-$safeName")
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L

        try {
            val input = resolver.openInputStream(uri) ?: error("Could not open the selected file.")
            input.use { source ->
                FileOutputStream(temporary).use { destination ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val count = source.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= MAX_MEDIA_BYTES) { "Files must be 25 MB or smaller." }
                        digest.update(buffer, 0, count)
                        destination.write(buffer, 0, count)
                    }
                    destination.fd.sync()
                }
            }

            check(temporary.renameTo(target)) { "Could not safely finish the media import." }

            MediaAssetEntity(
                id = mediaId,
                displayName = displayName,
                relativePath = "media/${target.name}",
                mimeType = mime,
                byteSize = total,
                sha256 = digest.digest().joinToString("") { "%02x".format(it) }
            )
        } catch (error: Exception) {
            temporary.delete()
            target.delete()
            throw error
        }
    }
