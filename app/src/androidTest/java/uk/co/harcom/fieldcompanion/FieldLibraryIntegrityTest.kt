package uk.co.harcom.fieldcompanion

import android.graphics.Bitmap
import android.graphics.Canvas
import com.caverock.androidsvg.SVG
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FieldLibraryIntegrityTest {
    @Test
    fun bundledLibraryHasUniqueRecordsAndResolvableReferences() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val root = context.assets.open("field-library/content/uk-core-v1.json")
            .bufferedReader().use { JSONObject(it.readText()) }

        val categories = root.getJSONArray("categories")
        val sources = root.getJSONArray("sources")
        val articles = root.getJSONArray("articles")

        val categoryIds = buildSet {
            for (index in 0 until categories.length()) {
                add(categories.getJSONObject(index).getString("id"))
            }
        }
        val sourceIds = buildSet {
            for (index in 0 until sources.length()) {
                add(sources.getJSONObject(index).getString("id"))
            }
        }
        val articleIds = mutableSetOf<String>()

        assertEquals(18, categoryIds.size)
        assertEquals(48, sourceIds.size)
        assertEquals(48, articles.length())

        for (index in 0 until articles.length()) {
            val article = articles.getJSONObject(index)
            val id = article.getString("id")
            assertTrue("Duplicate article id: $id", articleIds.add(id))
            assertFalse("Article title is blank: $id", article.getString("title").isBlank())
            assertTrue("Unknown category on $id", categoryIds.contains(article.getString("categoryId")))
            assertFalse("Missing safety/help guidance on $id", article.getString("stopAndGetHelp").isBlank())

            val references = article.getJSONArray("sourceIds")
            assertTrue("Article has no source references: $id", references.length() > 0)
            for (sourceIndex in 0 until references.length()) {
                assertTrue(
                    "Unknown source reference on $id",
                    sourceIds.contains(references.getString(sourceIndex))
                )
            }

            val illustration = article.optString("illustration")
            if (illustration.isNotBlank()) {
                val filename = illustration.substringAfterLast('/')
                context.assets.open("field-library/illustrations/$filename").use { }
            }
        }
    }

    @Test
    fun everyBundledIllustrationParsesAndRenders() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val root = context.assets.open("field-library/content/uk-core-v1.json")
            .bufferedReader().use { JSONObject(it.readText()) }
        val articles = root.getJSONArray("articles")
        val illustrationNames = buildSet {
            for (index in 0 until articles.length()) {
                val path = articles.getJSONObject(index).optString("illustration")
                if (path.isNotBlank()) add(path.substringAfterLast('/'))
            }
        }

        assertEquals("Expected seven unique offline illustrations", 7, illustrationNames.size)
        illustrationNames.forEach { filename ->
            val svg = SVG.getFromAsset(context.assets, "field-library/illustrations/$filename")
            val bitmap = Bitmap.createBitmap(720, 420, Bitmap.Config.ARGB_8888)
            try {
                assertTrue("Invalid SVG dimensions for $filename", svg.documentWidth > 0f && svg.documentHeight > 0f)
                svg.renderToCanvas(Canvas(bitmap))
            } finally {
                bitmap.recycle()
            }
        }
    }
}
