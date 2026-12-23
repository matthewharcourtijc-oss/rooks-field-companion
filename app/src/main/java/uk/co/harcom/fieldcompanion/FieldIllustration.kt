package uk.co.harcom.fieldcompanion

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.caverock.androidsvg.SVG
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Renders only bundled, named field illustrations. No user-provided SVG or external
 * resource reference is loaded through this component.
 */
@Composable
internal fun FieldIllustration(
    relativePath: String,
    contentDescription: String
) {
    val context = LocalContext.current
    val fileName = relativePath.substringAfterLast('/')
        .takeIf { Regex("[a-z0-9-]+\\.svg").matches(it) }

    val bitmap by produceState<Bitmap?>(initialValue = null, fileName) {
        value = fileName?.let { safeName ->
            withContext(Dispatchers.IO) {
                runCatching {
                    val svg = SVG.getFromAsset(
                        context.assets,
                        "field-library/illustrations/$safeName"
                    )
                    Bitmap.createBitmap(720, 420, Bitmap.Config.ARGB_8888).also { output ->
                        try {
                            svg.renderToCanvas(Canvas(output))
                        } catch (error: Exception) {
                            output.recycle()
                            throw error
                        }
                    }
                }.getOrNull()
            }
        }
    }

    DisposableEffect(bitmap) {
        onDispose { bitmap?.takeIf { !it.isRecycled }?.recycle() }
    }

    bitmap?.let { rendered ->
        Image(
            bitmap = rendered.asImageBitmap(),
            contentDescription = contentDescription,
            modifier = Modifier.fillMaxWidth().height(210.dp),
            contentScale = ContentScale.Fit
        )
    }
}
