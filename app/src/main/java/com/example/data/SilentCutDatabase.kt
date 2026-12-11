package com.example.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
import com.example.core.dsp.AnalysisConfig
import com.example.core.dsp.EditModel
import com.example.core.dsp.FrameRange
import kotlinx.coroutines.flow.Flow

enum class ProjectSourceType {
    IMPORTED,
    RECORDING,
    PROCESSED
}

enum class HistoryStatus {
    SUCCESS,
    FAILED,
    CANCELLED
}

@Entity(tableName = "audio_projects")
data class AudioProjectEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val sourceUri: String,
    val isAppOwnedFile: Boolean,
    val sourceType: String, // ProjectSourceType.name
    val formatLabel: String,
    val mimeType: String,
    val sampleRate: Int,
    val channelCount: Int,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val trimmedPreviewMs: Long = 0L,
    val thresholdDb: Float = -40f,
    val minSilenceSec: Float = 0.5f,
    val paddingMs: Int = 100,
    val hysteresisEnabled: Boolean = false,
    val autoDetectEnabled: Boolean = true,
    val keepRangesSerialized: String = "",
    val deleteRangesSerialized: String = "",
    val isInRecycleBin: Boolean = false,
    val deletedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun toAnalysisConfig(): AnalysisConfig = AnalysisConfig(
        thresholdDb = thresholdDb,
        minSilenceSec = minSilenceSec,
        paddingMs = paddingMs,
        hysteresisEnabled = hysteresisEnabled,
        autoDetectEnabled = autoDetectEnabled
    ).coerced()

    fun toEditModel(): EditModel = EditModel(
        keepRanges = RangeCodec.decode(keepRangesSerialized),
        deleteRanges = RangeCodec.decode(deleteRangesSerialized)
    )

    val parsedSourceType: ProjectSourceType
        get() = runCatching { ProjectSourceType.valueOf(sourceType) }.getOrDefault(ProjectSourceType.IMPORTED)
}

@Entity(tableName = "processing_history")
data class ProcessingHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val projectId: String,
    val displayName: String,
    val originalDurationMs: Long,
    val finalDurationMs: Long,
    val silenceRemovedMs: Long,
    val segmentsCut: Int,
    val outputFormat: String,
    val outputUri: String?,
    val originalSizeBytes: Long,
    val finalSizeBytes: Long,
    val status: String, // HistoryStatus.name
    val errorDetail: String? = null,
    val timestamp: Long = System.currentTimeMillis()
) {
    val parsedStatus: HistoryStatus
        get() = runCatching { HistoryStatus.valueOf(status) }.getOrDefault(HistoryStatus.SUCCESS)
}

object RangeCodec {
    fun encode(ranges: List<FrameRange>): String =
        ranges.joinToString(";") { "${it.start}:${it.end}" }

    fun decode(raw: String): List<FrameRange> {
        if (raw.isBlank()) return emptyList()
        return raw.split(";").mapNotNull { token ->
            val parts = token.split(":")
            if (parts.size != 2) return@mapNotNull null
            val s = parts[0].toLongOrNull() ?: return@mapNotNull null
            val e = parts[1].toLongOrNull() ?: return@mapNotNull null
            if (s >= 0L && e > s) FrameRange(s, e) else null
        }
    }
}

@Dao
interface AudioProjectDao {
    @Query("SELECT * FROM audio_projects WHERE isInRecycleBin = 0 ORDER BY updatedAt DESC")
    fun observeActiveProjects(): Flow<List<AudioProjectEntity>>

    @Query("SELECT * FROM audio_projects WHERE isInRecycleBin = 1 ORDER BY deletedAt DESC")
    fun observeRecycleBin(): Flow<List<AudioProjectEntity>>

    @Query("SELECT * FROM audio_projects WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): AudioProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(project: AudioProjectEntity)

    @Update
    suspend fun update(project: AudioProjectEntity)

    @Query("UPDATE audio_projects SET displayName = :newName, updatedAt = :now WHERE id = :id")
    suspend fun rename(id: String, newName: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE audio_projects SET isInRecycleBin = 1, deletedAt = :now WHERE id = :id")
    suspend fun moveToRecycleBin(id: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE audio_projects SET isInRecycleBin = 0, deletedAt = NULL, updatedAt = :now WHERE id = :id")
    suspend fun restoreFromRecycleBin(id: String, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM audio_projects WHERE id = :id")
    suspend fun deletePermanently(id: String)

    @Query("SELECT * FROM audio_projects WHERE isInRecycleBin = 1")
    suspend fun getAllInRecycleBin(): List<AudioProjectEntity>

    @Query("DELETE FROM audio_projects WHERE isInRecycleBin = 1")
    suspend fun clearRecycleBin()
}

@Dao
interface ProcessingHistoryDao {
    @Query("SELECT * FROM processing_history ORDER BY timestamp DESC")
    fun observeHistory(): Flow<List<ProcessingHistoryEntity>>

    @Query("SELECT COALESCE(SUM(silenceRemovedMs), 0) FROM processing_history WHERE status = 'SUCCESS'")
    fun observeTotalSilenceRemovedMs(): Flow<Long>

    @Query("SELECT COUNT(*) FROM processing_history WHERE status = 'SUCCESS'")
    fun observeTotalTracksCleaned(): Flow<Int>

    @Query("SELECT COALESCE(SUM(originalDurationMs), 0) FROM processing_history WHERE status = 'SUCCESS'")
    fun observeTotalOriginalDurationMs(): Flow<Long>

    @Insert
    suspend fun insert(entry: ProcessingHistoryEntity): Long
}

@Database(
    entities = [AudioProjectEntity::class, ProcessingHistoryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class SilentCutDatabase : RoomDatabase() {
    abstract fun projectDao(): AudioProjectDao
    abstract fun historyDao(): ProcessingHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: SilentCutDatabase? = null

        fun getInstance(context: android.content.Context): SilentCutDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: androidx.room.Room.databaseBuilder(
                    context.applicationContext,
                    SilentCutDatabase::class.java,
                    "silent_cut_local.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
