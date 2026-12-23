package uk.co.harcom.fieldcompanion.data

import android.content.Context
import androidx.room.Database
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "equipment")
data class EquipmentEntity(
    @PrimaryKey val id: String,
    val name: String,
    val quantity: String = "1",
    val category: String = "General",
    val condition: String = "check",
    val notes: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "trips")
data class TripEntity(
    @PrimaryKey val id: String,
    val title: String,
    val location: String = "",
    val startDate: String = "",
    val endDate: String = "",
    val routeNotes: String = "",
    val checkInPlan: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey val id: String,
    val title: String,
    val body: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val isComplete: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "mission_logs")
data class MissionLogEntity(
    @PrimaryKey val id: String,
    val title: String,
    val body: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey val articleId: String,
    val title: String,
    val savedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "media_assets")
data class MediaAssetEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val relativePath: String,
    val mimeType: String,
    val byteSize: Long,
    val sha256: String,
    val importedAt: Long = System.currentTimeMillis()
)

@Dao
interface FieldDao {
    @Query("SELECT * FROM equipment ORDER BY name COLLATE NOCASE")
    fun equipment(): Flow<List<EquipmentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveEquipment(item: EquipmentEntity)

    @Query("DELETE FROM equipment WHERE id = :id")
    suspend fun deleteEquipment(id: String)

    @Query("SELECT * FROM trips ORDER BY startDate")
    fun trips(): Flow<List<TripEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveTrip(item: TripEntity)

    @Query("DELETE FROM trips WHERE id = :id")
    suspend fun deleteTrip(id: String)

    @Query("SELECT * FROM notes ORDER BY updatedAt DESC")
    fun notes(): Flow<List<NoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveNote(note: NoteEntity)

    @Query("SELECT * FROM tasks ORDER BY updatedAt DESC")
    fun tasks(): Flow<List<TaskEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveTask(task: TaskEntity)

    @Query("SELECT * FROM mission_logs ORDER BY createdAt DESC")
    fun missionLogs(): Flow<List<MissionLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveMissionLog(log: MissionLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveMedia(asset: MediaAssetEntity)

    @Query("SELECT * FROM media_assets ORDER BY importedAt DESC")
    fun media(): Flow<List<MediaAssetEntity>>

    @Query("DELETE FROM media_assets WHERE id = :id")
    suspend fun deleteMedia(id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveBookmark(bookmark: BookmarkEntity)

    @Query("SELECT * FROM bookmarks ORDER BY savedAt DESC")
    fun bookmarks(): Flow<List<BookmarkEntity>>
}

@Database(
    entities = [
        EquipmentEntity::class, TripEntity::class, NoteEntity::class,
        TaskEntity::class, MissionLogEntity::class, BookmarkEntity::class,
        MediaAssetEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class FieldDatabase : RoomDatabase() {
    abstract fun fieldDao(): FieldDao

    companion object {
        @Volatile private var INSTANCE: FieldDatabase? = null

        fun get(context: Context): FieldDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(
                context.applicationContext,
                FieldDatabase::class.java,
                "harcom-field-companion.db"
            ).build().also { INSTANCE = it }
        }
    }
}
