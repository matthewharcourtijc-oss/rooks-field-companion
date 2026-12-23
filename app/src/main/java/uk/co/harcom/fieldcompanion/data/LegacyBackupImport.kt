package uk.co.harcom.fieldcompanion.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.UUID

internal data class LegacyBackupBatch(
    val tasks: List<TaskEntity>,
    val notes: List<NoteEntity>,
    val logs: List<MissionLogEntity>
)

internal data class LegacyImportResult(
    val tasksAdded: Int,
    val notesAdded: Int,
    val logsAdded: Int
)

private const val MAX_BACKUP_BYTES = 2 * 1024 * 1024
private const val MAX_TASKS = 2_000
private const val MAX_NOTES = 2_000
private const val MAX_LOGS = 5_000
private const val MAX_FUTURE_MS = 365L * 24 * 60 * 60 * 1000

internal fun parseLegacyBackup(raw: String): LegacyBackupBatch {
    require(raw.toByteArray(Charsets.UTF_8).size <= MAX_BACKUP_BYTES) {
        "Backup exceeds the 2 MB import limit."
    }
    val root = JSONObject(raw)
    require(root.optString("format") != "harcom-encrypted-backup-v1") {
        "This is an encrypted PWA backup. Open it in the original Field Companion, decrypt it, then export a standard JSON backup."
    }
    val taskArray = root.optJSONArray("tasks") ?: error("Backup is missing its tasks array.")
    val noteArray = root.optJSONArray("notes") ?: error("Backup is missing its notes array.")
    val logArray = root.optJSONArray("logs") ?: error("Backup is missing its logs array.")
    require(taskArray.length() <= MAX_TASKS) { "Backup contains too many tasks." }
    require(noteArray.length() <= MAX_NOTES) { "Backup contains too many notes." }
    require(logArray.length() <= MAX_LOGS) { "Backup contains too many mission logs." }

    val now = System.currentTimeMillis()
    fun timestamp(item: JSONObject, key: String, label: String): Long {
        val raw = item.opt(key)
        require(raw is Number) { "Invalid timestamp in $label." }
        val value = raw.toDouble()
        require(value.isFinite() && value > 0.0 && value <= now + MAX_FUTURE_MS) {
            "Invalid timestamp in $label."
        }
        return value.toLong()
    }
    fun requiredString(item: JSONObject, key: String, max: Int, label: String): String {
        val value = item.opt(key)
        require(value is String && value.isNotBlank() && value.length <= max) {
            "Invalid $key in $label."
        }
        return value
    }
    fun requiredId(item: JSONObject, label: String): String =
        requiredString(item, "id", 100, label)

    val tasks = ArrayList<TaskEntity>(taskArray.length())
    val taskIds = HashSet<String>()
    for (i in 0 until taskArray.length()) {
        val item = taskArray.optJSONObject(i) ?: error("Invalid task record at index $i.")
        val id = requiredId(item, "task")
        require(taskIds.add(id)) { "Duplicate task ID in backup." }
        val text = requiredString(item, "text", 5_000, "task")
        require(item.has("completed") && item.opt("completed") is Boolean) { "Invalid task completion state." }
        val createdAt = timestamp(item, "createdAt", "task")
        tasks += TaskEntity("pwa-task:$id", text, item.getBoolean("completed"), createdAt)
    }

    val notes = ArrayList<NoteEntity>(noteArray.length())
    val noteIds = HashSet<String>()
    for (i in 0 until noteArray.length()) {
        val item = noteArray.optJSONObject(i) ?: error("Invalid note record at index $i.")
        val id = requiredId(item, "note")
        require(noteIds.add(id)) { "Duplicate note ID in backup." }
        val body = requiredString(item, "text", 10_000, "note")
        val title = if (item.has("title")) {
            val value = item.opt("title")
            require(value is String && value.length <= 500) { "Invalid note title." }
            value.ifBlank { "Imported field note" }
        } else {
            "Imported field note"
        }
        val createdAt = timestamp(item, "createdAt", "note")
        notes += NoteEntity("pwa-note:$id", title, body, createdAt)
    }

    val logs = ArrayList<MissionLogEntity>(logArray.length())
    val logIds = HashSet<String>()
    for (i in 0 until logArray.length()) {
        val item = logArray.optJSONObject(i) ?: error("Invalid mission log record at index $i.")
        val id = requiredId(item, "mission log")
        require(logIds.add(id)) { "Duplicate mission log ID in backup." }
        val body = requiredString(item, "text", 5_000, "mission log")
        val createdAt = timestamp(item, "timestamp", "mission log")
        logs += MissionLogEntity("pwa-log:$id", "Imported field log", body, createdAt)
    }

    return LegacyBackupBatch(tasks, notes, logs)
}

internal suspend fun importPwaBackup(context: Context, uri: Uri): LegacyBackupBatch =
    withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(uri)
            ?: error("Could not open the selected backup file.")
        val output = ByteArrayOutputStream()
        input.use { source ->
            val buffer = ByteArray(8 * 1024)
            while (true) {
                val count = source.read(buffer)
                if (count < 0) break
                require(output.size().toLong() + count <= MAX_BACKUP_BYTES) {
                    "Backup exceeds the 2 MB import limit."
                }
                output.write(buffer, 0, count)
            }
        }
        parseLegacyBackup(output.toString(Charsets.UTF_8.name()))
    }

internal suspend fun FieldDatabase.importLegacyBatch(batch: LegacyBackupBatch): LegacyImportResult =
    withTransaction {
        val dao = fieldDao()
        LegacyImportResult(
            tasksAdded = dao.importTasks(batch.tasks).count { it != -1L },
            notesAdded = dao.importNotes(batch.notes).count { it != -1L },
            logsAdded = dao.importMissionLogs(batch.logs).count { it != -1L }
        )
    }
