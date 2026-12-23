package uk.co.harcom.fieldcompanion

import android.os.Bundle
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.NoteAlt
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import uk.co.harcom.fieldcompanion.data.BookmarkEntity
import uk.co.harcom.fieldcompanion.data.EquipmentEntity
import uk.co.harcom.fieldcompanion.data.FieldDatabase
import uk.co.harcom.fieldcompanion.data.MediaAssetEntity
import uk.co.harcom.fieldcompanion.data.TaskEntity
import uk.co.harcom.fieldcompanion.data.MissionLogEntity
import uk.co.harcom.fieldcompanion.data.ReadinessRecordEntity
import uk.co.harcom.fieldcompanion.data.LegacyBackupBatch
import uk.co.harcom.fieldcompanion.data.importLegacyBatch
import uk.co.harcom.fieldcompanion.data.importPwaBackup
import uk.co.harcom.fieldcompanion.data.TripEntity
import java.util.UUID
import java.security.MessageDigest
import org.json.JSONObject

private val HarcomOrange = Color(0xFFE87524)
private val Graphite = Color(0xFF171B1F)
private val Panel = Color(0xFF242A30)

internal suspend fun verifyPrivateMedia(context: android.content.Context, asset: MediaAssetEntity): File =
    withContext(Dispatchers.IO) {
        val mediaRoot = File(context.filesDir, "media").canonicalFile
        val file = File(context.filesDir, asset.relativePath).canonicalFile
        require(file.parentFile == mediaRoot) { "Invalid private media path." }
        require(file.isFile && file.length() == asset.byteSize) { "The stored file is missing or has changed size." }

        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        require(actual.equals(asset.sha256, ignoreCase = true)) { "Integrity check failed. The file was not opened." }
        file
    }

internal suspend fun deletePrivateMedia(context: android.content.Context, asset: MediaAssetEntity) =
    withContext(Dispatchers.IO) {
        val mediaRoot = File(context.filesDir, "media").canonicalFile
        val file = File(context.filesDir, asset.relativePath).canonicalFile
        require(file.parentFile == mediaRoot) { "Invalid private media path." }
        if (file.exists()) check(file.isFile && file.delete()) { "Could not delete the private media file." }
    }

internal fun decodePdfPreview(file: File): Bitmap? = runCatching {
    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
        PdfRenderer(descriptor).use { renderer ->
            if (renderer.pageCount < 1) return@runCatching null
            renderer.openPage(0).use { page ->
                val scale = minOf(1f, 1200f / page.width, 1200f / page.height)
                val width = (page.width * scale).toInt().coerceAtLeast(1)
                val height = (page.height * scale).toInt().coerceAtLeast(1)
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                try {
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap
                } catch (error: Exception) {
                    bitmap.recycle()
                    throw error
                }
            }
        }
    }
}.getOrNull()

internal fun readTextPreview(file: File, maxBytes: Int = 8192): String? = runCatching {
    require(maxBytes in 1..65536)
    file.inputStream().use { input ->
        val bytes = ByteArray(maxBytes)
        var offset = 0
        while (offset < bytes.size) {
            val count = input.read(bytes, offset, bytes.size - offset)
            if (count < 0) break
            offset += count
        }
        String(bytes, 0, offset, Charsets.UTF_8)
    }
}.getOrNull()

private fun decodeMediaPreview(file: File): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sampleSize = 1
    while (bounds.outWidth / sampleSize > 1200 || bounds.outHeight / sampleSize > 1200) {
        sampleSize *= 2
    }
    val options = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.RGB_565
    }
    return BitmapFactory.decodeFile(file.absolutePath, options)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val database = FieldDatabase.get(this)
        setContent {
            MaterialTheme {
                Surface(color = Graphite, modifier = Modifier.fillMaxSize()) {
                    CompanionApp(database)
                }
            }
        }
    }
}

private enum class Destination(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Default.Home),
    LIBRARY("Library", Icons.Default.Book),
    KIT("Kit", Icons.Default.Inventory2),
    TRIPS("Trips", Icons.Default.Map),
    NOTES("Notes", Icons.Default.NoteAlt),
    MEDIA("Media", Icons.Default.PhotoLibrary),
    RECORDS("Records", Icons.Default.CheckCircle)
}

@Composable
private fun CompanionApp(database: FieldDatabase) {
    var selected by remember { mutableStateOf(Destination.HOME) }
    var showMore by remember { mutableStateOf(false) }
    val primaryDestinations = listOf(
        Destination.HOME, Destination.LIBRARY, Destination.KIT, Destination.RECORDS
    )
    Scaffold(
        containerColor = Graphite,
        bottomBar = {
            NavigationBar(containerColor = Panel) {
                primaryDestinations.forEach { destination ->
                    NavigationBarItem(
                        selected = selected == destination,
                        onClick = { selected = destination },
                        icon = { androidx.compose.material3.Icon(destination.icon, contentDescription = destination.label) },
                        label = { Text(destination.label) }
                    )
                }
                NavigationBarItem(
                    selected = selected in listOf(Destination.TRIPS, Destination.NOTES, Destination.MEDIA),
                    onClick = { showMore = true },
                    icon = { androidx.compose.material3.Icon(Icons.Default.MoreHoriz, contentDescription = "More sections") },
                    label = { Text("More") }
                )
            }
        }
    ) { padding ->
        if (showMore) {
            AlertDialog(
                onDismissRequest = { showMore = false },
                title = { Text("MORE FIELD SYSTEMS") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(Destination.TRIPS, Destination.NOTES, Destination.MEDIA).forEach { destination ->
                            TextButton(onClick = {
                                selected = destination
                                showMore = false
                            }) { Text(destination.label) }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showMore = false }) { Text("CLOSE") }
                }
            )
        }
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp, vertical = 14.dp)) {
            Text("HARCOM INDUSTRIES", color = HarcomOrange, style = MaterialTheme.typography.labelLarge)
            Text("FIELD COMPANION", color = Color.White, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(16.dp))
            when (selected) {
                Destination.HOME -> HomeScreen(database)
                Destination.LIBRARY -> LibraryScreen(database)
                Destination.KIT -> EquipmentScreen(database)
                Destination.TRIPS -> TripsScreen(database)
                Destination.NOTES -> NotesScreen(database)
                Destination.MEDIA -> MediaLibraryScreen(database)
                Destination.RECORDS -> RecordsScreen(database)
            }
        }
    }
}

@Composable
private fun HomeScreen(database: FieldDatabase) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingImport by remember { mutableStateOf<LegacyBackupBatch?>(null) }
    var importStatus by remember { mutableStateOf("Your existing PWA data stays untouched until you choose a backup to import.") }
    val backupPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                pendingImport = importPwaBackup(context, uri)
                importStatus = "Backup validated. Review its record counts before importing."
            } catch (error: Exception) {
                importStatus = "Backup not imported: ${error.message ?: "invalid backup"}"
            }
        }
    }

    Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.padding(18.dp)) {
            Text("FIELD SYSTEMS", color = HarcomOrange, style = MaterialTheme.typography.labelLarge)
            Text("Ready when you are.", color = Color.White, style = MaterialTheme.typography.headlineSmall)
            Text("Your reference library and personal field records live on this device.", color = Color.LightGray)
        }
    }
    Spacer(Modifier.height(14.dp))
    Text("CORE MODULES", color = HarcomOrange, style = MaterialTheme.typography.labelLarge)
    Text("• Offline reference library\n• Equipment inventory\n• Trip planning\n• Notes and field records\n• Private on-device media library", color = Color.White)
    Spacer(Modifier.height(18.dp))
    Text("MOVE YOUR EXISTING FIELD RECORDS", color = HarcomOrange, style = MaterialTheme.typography.titleMedium)
    Text("Import a standard JSON backup exported from the existing PWA. Records are added in one database transaction; matching imported IDs are skipped, never overwritten.", color = Color.LightGray)
    Button(onClick = { backupPicker.launch(arrayOf("application/json", "text/plain")) }) {
        Text("SELECT PWA BACKUP")
    }
    Text(importStatus, color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
    pendingImport?.let { batch ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("IMPORT FIELD RECORDS?") },
            text = { Text("Validated backup contains ${batch.tasks.size} tasks, ${batch.notes.size} notes and ${batch.logs.size} mission logs. Existing records will not be replaced. Proceed?") },
            confirmButton = {
                TextButton(onClick = {
                    pendingImport = null
                    scope.launch {
                        try {
                            val result = database.importLegacyBatch(batch)
                            importStatus = "Imported ${result.tasksAdded} tasks, ${result.notesAdded} notes and ${result.logsAdded} logs. Existing matching IDs were skipped."
                        } catch (error: Exception) {
                            importStatus = "Import failed safely; database transaction rolled back: ${error.message ?: "unknown error"}"
                        }
                    }
                }) { Text("IMPORT") }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("CANCEL") } }
        )
    }
}


@Composable
private fun RecordsScreen(database: FieldDatabase) {
    val dao = database.fieldDao()
    val tasks by dao.tasks().collectAsState(initial = emptyList())
    val logs by dao.missionLogs().collectAsState(initial = emptyList())
    val readiness by dao.readinessRecords().collectAsState(initial = emptyList())
    // Imported backups can contain thousands of rows. Keep this screen bounded on phones.
    val visibleTasks = tasks.take(100)
    val visibleLogs = logs.take(100)
    val visibleReadiness = readiness.take(100)
    val scope = rememberCoroutineScope()
    var taskText by remember { mutableStateOf("") }
    var logTitle by remember { mutableStateOf("") }
    var logBody by remember { mutableStateOf("") }
    var readinessTitle by remember { mutableStateOf("") }
    var readinessStatus by remember { mutableStateOf("unknown") }
    var readinessDetails by remember { mutableStateOf("") }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("FIELD RECORDS", color = HarcomOrange, style = MaterialTheme.typography.titleLarge)

        Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("TASKS & CHECKLISTS", color = HarcomOrange, style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(taskText, { taskText = it }, label = { Text("New task") }, modifier = Modifier.fillMaxWidth())
                Button(onClick = {
                    if (taskText.isNotBlank()) scope.launch {
                        dao.saveTask(TaskEntity(UUID.randomUUID().toString(), taskText.trim()))
                        taskText = ""
                    }
                }) { Text("ADD TASK") }
                if (tasks.isEmpty()) Text("No tasks recorded.", color = Color.LightGray)
                if (tasks.size > visibleTasks.size) Text("Showing the latest 100 of ${tasks.size} tasks.", color = Color.LightGray)
                visibleTasks.forEach { task ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Checkbox(
                            checked = task.isComplete,
                            onCheckedChange = { checked ->
                                scope.launch { dao.saveTask(task.copy(isComplete = checked, updatedAt = System.currentTimeMillis())) }
                            }
                        )
                        Text(task.title, color = Color.White, modifier = Modifier.weight(1f).padding(top = 12.dp))
                        Button(onClick = { scope.launch { dao.deleteTask(task.id) } }) { Text("DELETE") }
                    }
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("MISSION LOG", color = HarcomOrange, style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(logTitle, { logTitle = it }, label = { Text("Entry title") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(logBody, { logBody = it }, label = { Text("What happened?") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
                Button(onClick = {
                    if (logTitle.isNotBlank() && logBody.isNotBlank()) scope.launch {
                        dao.saveMissionLog(MissionLogEntity(UUID.randomUUID().toString(), logTitle.trim(), logBody.trim()))
                        logTitle = ""; logBody = ""
                    }
                }) { Text("SAVE LOG ENTRY") }
                if (logs.isEmpty()) Text("No mission log entries.", color = Color.LightGray)
                if (logs.size > visibleLogs.size) Text("Showing the latest 100 of ${logs.size} log entries.", color = Color.LightGray)
                visibleLogs.forEach { log ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(log.title, color = Color.White, modifier = Modifier.weight(1f))
                            Button(onClick = { scope.launch { dao.deleteMissionLog(log.id) } }) { Text("DELETE") }
                        }
                        Text(log.body, color = Color.LightGray)
                    }
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("READINESS CHECKS", color = HarcomOrange, style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(readinessTitle, { readinessTitle = it }, label = { Text("Check item") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(readinessStatus, { readinessStatus = it }, label = { Text("Status (e.g. ready / check / replace)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(readinessDetails, { readinessDetails = it }, label = { Text("Details") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                Button(onClick = {
                    if (readinessTitle.isNotBlank()) scope.launch {
                        dao.saveReadinessRecord(ReadinessRecordEntity(UUID.randomUUID().toString(), readinessTitle.trim(), readinessStatus.trim().ifBlank { "unknown" }, readinessDetails.trim()))
                        readinessTitle = ""; readinessStatus = "unknown"; readinessDetails = ""
                    }
                }) { Text("SAVE READINESS CHECK") }
                if (readiness.isEmpty()) Text("No readiness checks recorded.", color = Color.LightGray)
                if (readiness.size > visibleReadiness.size) Text("Showing the latest 100 of ${readiness.size} checks.", color = Color.LightGray)
                visibleReadiness.forEach { record ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(record.title, color = Color.White)
                            Text(record.status, color = HarcomOrange)
                            if (record.details.isNotBlank()) Text(record.details, color = Color.LightGray)
                        }
                        Button(onClick = { scope.launch { dao.deleteReadinessRecord(record.id) } }) { Text("DELETE") }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryScreen(database: FieldDatabase) {
    val context = LocalContext.current
    val articles = remember {
        val json = context.assets.open("field-library/content/uk-core-v1.json").bufferedReader().use { it.readText() }
        val array = JSONObject(json).getJSONArray("articles")
        List(array.length()) { array.getJSONObject(it) }
    }
    val savedBookmarks by database.fieldDao().bookmarks().collectAsState(initial = emptyList())
    val savedIds = remember(savedBookmarks) { savedBookmarks.map { it.articleId }.toSet() }
    val scope = rememberCoroutineScope()
    var showSaved by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var selectedArticle by remember { mutableStateOf<JSONObject?>(null) }

    if (selectedArticle != null) {
        val article = selectedArticle!!
        Button(onClick = { selectedArticle = null }) { Text("BACK TO LIBRARY") }
        Text(article.optString("title"), color = HarcomOrange, style = MaterialTheme.typography.titleLarge)
        Text(article.optString("summary"), color = Color.LightGray)
        article.optString("illustration").takeIf { it.isNotBlank() }?.let { illustration ->
            Spacer(Modifier.height(10.dp))
            FieldIllustration(
                relativePath = illustration,
                contentDescription = article.optString("illustrationAlt", article.optString("title"))
            )
        }
        val articleId = article.optString("id")
        val isSaved = articleId in savedIds
        Button(onClick = {
            scope.launch {
                if (isSaved) database.fieldDao().deleteBookmark(articleId)
                else database.fieldDao().saveBookmark(BookmarkEntity(articleId, article.optString("title")))
            }
        }) { Text(if (isSaved) "REMOVE BOOKMARK" else "SAVE BOOKMARK") }
        Spacer(Modifier.height(8.dp))
        Text(article.optString("body"), color = Color.White)
        val steps = article.optJSONArray("steps")
        if (steps != null && steps.length() > 0) {
            Spacer(Modifier.height(10.dp))
            Text("WHAT TO DO", color = HarcomOrange, style = MaterialTheme.typography.titleMedium)
            for (index in 0 until steps.length()) Text("${index + 1}. ${steps.getString(index)}", color = Color.White, modifier = Modifier.padding(vertical = 3.dp))
        }
        val dangers = article.optJSONArray("dangers")
        if (dangers != null && dangers.length() > 0) {
            Spacer(Modifier.height(10.dp))
            Text("DANGERS", color = HarcomOrange, style = MaterialTheme.typography.titleMedium)
            for (index in 0 until dangers.length()) Text("• ${dangers.getString(index)}", color = Color.White, modifier = Modifier.padding(vertical = 3.dp))
        }
        Text(article.optString("stopAndGetHelp"), color = Color(0xFFFFB18A), modifier = Modifier.padding(top = 10.dp))
    } else {
        Text("OFFLINE FIELD LIBRARY", color = HarcomOrange, style = MaterialTheme.typography.titleLarge)
        Text("${articles.size} reference articles bundled in this app.", color = Color.LightGray)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { showSaved = false }) { Text(if (!showSaved) "ALL ARTICLES ✓" else "ALL ARTICLES") }
            Button(onClick = { showSaved = true }) { Text(if (showSaved) "SAVED ✓" else "SAVED (${savedBookmarks.size})") }
        }
        OutlinedTextField(query, { query = it }, label = { Text("Search field guidance") }, modifier = Modifier.fillMaxWidth())
        val filtered = articles.filter { article ->
            (!showSaved || article.optString("id") in savedIds) &&
            (listOf("title", "summary", "body", "categoryId").any { article.optString(it).contains(query, ignoreCase = true) } ||
                article.optJSONArray("tags")?.let { tags -> (0 until tags.length()).any { tags.getString(it).contains(query, true) } } == true)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
            items(filtered, key = { it.getString("id") }) { article ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { selectedArticle = article },
                    colors = CardDefaults.cardColors(containerColor = Panel)
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(article.optString("title"), color = Color.White, style = MaterialTheme.typography.titleMedium)
                        Text(article.optString("summary"), color = Color.LightGray, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Text(article.optString("categoryId").uppercase(), color = HarcomOrange, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun EquipmentScreen(database: FieldDatabase) {
    val items by database.fieldDao().equipment().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var quantity by remember { mutableStateOf("1") }
    Text("EQUIPMENT INVENTORY", color = HarcomOrange, style = MaterialTheme.typography.titleLarge)
    OutlinedTextField(name, { name = it }, label = { Text("Equipment name") }, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(quantity, { quantity = it }, label = { Text("Quantity") }, modifier = Modifier.fillMaxWidth())
    Button(onClick = {
        if (name.isNotBlank()) {
            scope.launch {
                database.fieldDao().saveEquipment(EquipmentEntity(UUID.randomUUID().toString(), name.trim(), quantity.trim().ifBlank { "1" }))
                name = ""
            }
        }
    }) { Text("ADD TO KIT") }
    LazyColumn(contentPadding = PaddingValues(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(items, key = { it.id }) { item ->
            Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text(item.name, color = Color.White)
                        Text("Quantity: ${item.quantity}", color = Color.LightGray)
                    }
                    Button(onClick = { scope.launch { database.fieldDao().deleteEquipment(item.id) } }) { Text("REMOVE") }
                }
            }
        }
    }
}

@Composable
private fun TripsScreen(database: FieldDatabase) {
    val trips by database.fieldDao().trips().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    Text("TRIP PLANNER", color = HarcomOrange, style = MaterialTheme.typography.titleLarge)
    OutlinedTextField(title, { title = it }, label = { Text("Trip title") }, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(location, { location = it }, label = { Text("Location") }, modifier = Modifier.fillMaxWidth())
    Button(onClick = {
        if (title.isNotBlank()) scope.launch {
            database.fieldDao().saveTrip(TripEntity(UUID.randomUUID().toString(), title.trim(), location.trim()))
            title = ""; location = ""
        }
    }) { Text("SAVE TRIP") }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(trips, key = { it.id }) { trip ->
            Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text(trip.title, color = Color.White)
                    Text(trip.location, color = Color.LightGray)
                }
            }
        }
    }
}

@Composable
private fun NotesScreen(database: FieldDatabase) {
    val notes by database.fieldDao().notes().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    Text("FIELD NOTES", color = HarcomOrange, style = MaterialTheme.typography.titleLarge)
    OutlinedTextField(title, { title = it }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(body, { body = it }, label = { Text("Note") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
    Button(onClick = {
        if (title.isNotBlank() && body.isNotBlank()) scope.launch {
            database.fieldDao().saveNote(uk.co.harcom.fieldcompanion.data.NoteEntity(UUID.randomUUID().toString(), title.trim(), body.trim()))
            title = ""; body = ""
        }
    }) { Text("SAVE NOTE") }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(notes, key = { it.id }) { note ->
            Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text(note.title, color = Color.White)
                    Text(note.body, color = Color.LightGray)
                }
            }
        }
    }
}

@Composable
private fun MediaLibraryScreen(database: FieldDatabase) {
    val context = LocalContext.current
    val assets by database.fieldDao().media().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf("Files are copied into this app's private storage.") }

    LaunchedEffect(database) {
        val storedAssets = database.fieldDao().media().first()
        val knownPaths = storedAssets.map { it.relativePath }.toSet()
        withContext(Dispatchers.IO) {
            val folder = File(context.filesDir, "media")
            folder.listFiles()?.filter { file ->
                file.isFile && (
                    file.name.endsWith(".importing") ||
                        "media/${file.name}" !in knownPaths
                    )
            }?.forEach { it.delete() }
        }
        storedAssets.filter { !File(context.filesDir, it.relativePath).isFile }
            .forEach { database.fieldDao().deleteMedia(it.id) }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            var importedPath: File? = null
            try {
                val asset = importPickedMedia(context, uri)
                importedPath = File(context.filesDir, asset.relativePath)
                database.fieldDao().saveMedia(asset)
                message = "Imported: ${asset.displayName}"
            } catch (error: Exception) {
                importedPath?.delete()
                message = "Import failed: ${error.message ?: "unknown error"}"
            }
        }
    }

    Text("PRIVATE MEDIA LIBRARY", color = HarcomOrange, style = MaterialTheme.typography.titleLarge)
    Text("Photos and documents are copied into this app's private storage. Nothing is uploaded.", color = Color.LightGray)
    Spacer(Modifier.height(8.dp))
    Button(onClick = { picker.launch(arrayOf("image/*", "application/pdf", "text/plain")) }) {
        Text("IMPORT PHOTO OR DOCUMENT")
    }
    Text(message, color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(assets, key = { it.id }) { asset ->
            Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    if (asset.mimeType.startsWith("image/") || asset.mimeType == "application/pdf") {
                        val bitmap by produceState<Bitmap?>(initialValue = null, asset.id) {
                            value = withContext(Dispatchers.IO) {
                                runCatching {
                                    val verified = verifyPrivateMedia(context, asset)
                                    if (asset.mimeType == "application/pdf") decodePdfPreview(verified)
                                    else decodeMediaPreview(verified)
                                }.getOrNull()
                            }
                        }
                        DisposableEffect(bitmap) {
                            onDispose { bitmap?.takeIf { !it.isRecycled }?.recycle() }
                        }
                        bitmap?.let {
                            Image(bitmap = it.asImageBitmap(), contentDescription = "${asset.displayName} preview", modifier = Modifier.fillMaxWidth().height(if (asset.mimeType == "application/pdf") 240.dp else 180.dp))
                        }
                    } else if (asset.mimeType == "text/plain") {
                        val preview by produceState<String?>(initialValue = null, asset.id) {
                            value = withContext(Dispatchers.IO) {
                                runCatching { readTextPreview(verifyPrivateMedia(context, asset)) }.getOrNull()
                            }
                        }
                        preview?.takeIf { it.isNotBlank() }?.let {
                            Text(it, color = Color.LightGray, maxLines = 8, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(asset.displayName, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text("${asset.mimeType} • ${asset.byteSize} bytes", color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                        }
                        Column {
                            TextButton(onClick = {
                                scope.launch {
                                    try {
                                        val file = verifyPrivateMedia(context, asset)
                                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                        val viewIntent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, asset.mimeType)
                                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        context.startActivity(Intent.createChooser(viewIntent, "Open field file"))
                                        message = "Integrity verified: ${asset.displayName}"
                                    } catch (error: Exception) {
                                        message = "Could not open file: ${error.message ?: "unknown error"}"
                                    }
                                }
                            }) { Text("OPEN") }
                            TextButton(onClick = {
                                scope.launch {
                                    try {
                                        deletePrivateMedia(context, asset)
                                        database.fieldDao().deleteMedia(asset.id)
                                        message = "Deleted: ${asset.displayName}"
                                    } catch (error: Exception) {
                                        message = "Delete failed safely: ${error.message ?: "unknown error"}"
                                    }
                                }
                            }) { Text("DELETE") }
                        }
                    }
                }
            }
        }
    }
}
