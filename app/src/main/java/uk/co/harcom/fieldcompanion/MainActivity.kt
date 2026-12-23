package uk.co.harcom.fieldcompanion

import android.os.Bundle
import android.content.Intent
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.NoteAlt
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import uk.co.harcom.fieldcompanion.data.EquipmentEntity
import uk.co.harcom.fieldcompanion.data.FieldDatabase
import uk.co.harcom.fieldcompanion.data.MediaAssetEntity
import uk.co.harcom.fieldcompanion.data.TripEntity
import java.util.UUID

private val HarcomOrange = Color(0xFFE87524)
private val Graphite = Color(0xFF171B1F)
private val Panel = Color(0xFF242A30)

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
    MEDIA("Media", Icons.Default.PhotoLibrary)
}

@Composable
private fun CompanionApp(database: FieldDatabase) {
    var selected by remember { mutableStateOf(Destination.HOME) }
    Scaffold(
        containerColor = Graphite,
        bottomBar = {
            NavigationBar(containerColor = Panel) {
                Destination.entries.forEach { destination ->
                    NavigationBarItem(
                        selected = selected == destination,
                        onClick = { selected = destination },
                        icon = { androidx.compose.material3.Icon(destination.icon, contentDescription = destination.label) },
                        label = { Text(destination.label) }
                    )
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp, vertical = 14.dp)) {
            Text("HARCOM INDUSTRIES", color = HarcomOrange, style = MaterialTheme.typography.labelLarge)
            Text("FIELD COMPANION", color = Color.White, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(16.dp))
            when (selected) {
                Destination.HOME -> HomeScreen()
                Destination.LIBRARY -> LibraryScreen()
                Destination.KIT -> EquipmentScreen(database)
                Destination.TRIPS -> TripsScreen(database)
                Destination.NOTES -> NotesScreen(database)
                Destination.MEDIA -> MediaLibraryScreen(database)
            }
        }
    }
}

@Composable
private fun HomeScreen() {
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
}

@Composable
private fun LibraryScreen() {
    Text("OFFLINE LIBRARY", color = HarcomOrange, style = MaterialTheme.typography.titleLarge)
    Text("The native content catalogue is being migrated from the existing field manual. This screen is deliberately honest until the reviewed articles and illustrations are bundled.", color = Color.White)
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

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                val resolver = context.contentResolver
                val displayName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                    ?: "Imported file"
                val mime = resolver.getType(uri) ?: "application/octet-stream"
                val folder = File(context.filesDir, "media").apply { mkdirs() }
                val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_").take(90).ifBlank { "file" }
                val mediaId = UUID.randomUUID().toString()
                val target = File(folder, "$mediaId-$safeName")
                val digest = MessageDigest.getInstance("SHA-256")
                val size = withContext(Dispatchers.IO) {
                    resolver.openInputStream(uri)?.use { input ->
                        target.outputStream().use { output ->
                            val buffer = ByteArray(8192)
                            var total = 0L
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                digest.update(buffer, 0, count)
                                output.write(buffer, 0, count)
                                total += count
                            }
                            total
                        }
                    } ?: error("Could not open the selected file.")
                }
                database.fieldDao().saveMedia(
                    MediaAssetEntity(
                        id = mediaId,
                        displayName = displayName,
                        relativePath = "media/${target.name}",
                        mimeType = mime,
                        byteSize = size,
                        sha256 = digest.digest().joinToString("") { "%02x".format(it) }
                    )
                )
                message = "Imported: $displayName"
            } catch (error: Exception) {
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
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text(asset.displayName, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("${asset.mimeType} • ${asset.byteSize} bytes", color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                    }
                    Button(onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) { File(context.filesDir, asset.relativePath).delete() }
                            database.fieldDao().deleteMedia(asset.id)
                        }
                    }) { Text("DELETE") }
                }
            }
        }
    }
}
