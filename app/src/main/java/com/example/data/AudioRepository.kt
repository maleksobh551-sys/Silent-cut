package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import com.example.core.dsp.AnalysisConfig
import com.example.core.dsp.CutPlan
import com.example.core.dsp.EditModel
import com.example.core.dsp.ExportFormat
import com.example.core.media.AudioDecoder
import com.example.core.media.AudioExporter
import com.example.core.media.AudioFileInfo
import com.example.core.media.AudioMetadataReader
import com.example.core.media.CachedAudioSession
import com.example.core.media.DecodeResult
import com.example.core.media.ExportOutcome
import com.example.core.media.MetadataResult
import com.example.core.media.StorageHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.util.UUID

/**
 * Single source of truth coordinating Room persistence, PCM decoding, export, SAF save, and sharing.
 * Uses a Mutex so only one heavy media operation runs at a time (Section 3).
 */
class AudioRepository(
    private val context: Context,
    private val database: SilentCutDatabase,
    val storageHelper: StorageHelper,
    val prefs: UserPreferencesRepository
) {
    private val projectDao = database.projectDao()
    private val historyDao = database.historyDao()
    private val decoder = AudioDecoder(context, storageHelper)
    private val exporter = AudioExporter(storageHelper)
    private val heavyOpMutex = Mutex()

    val activeProjects: Flow<List<AudioProjectEntity>> = projectDao.observeActiveProjects()
    val recycleBinProjects: Flow<List<AudioProjectEntity>> = projectDao.observeRecycleBin()
    val history: Flow<List<ProcessingHistoryEntity>> = historyDao.observeHistory()
    val totalSilenceRemovedMs: Flow<Long> = historyDao.observeTotalSilenceRemovedMs()
    val totalTracksCleaned: Flow<Int> = historyDao.observeTotalTracksCleaned()
    val totalOriginalDurationMs: Flow<Long> = historyDao.observeTotalOriginalDurationMs()

    fun takePersistableReadPermission(uri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Exception) {
        }
    }

    suspend fun inspectImportedUri(uri: Uri): MetadataResult {
        takePersistableReadPermission(uri)
        return AudioMetadataReader.inspectUri(context, uri)
    }

    suspend fun registerImportedProject(
        info: AudioFileInfo,
        defaults: UserPreferences
    ): AudioProjectEntity {
        val entity = AudioProjectEntity(
            id = UUID.randomUUID().toString(),
            displayName = info.displayName,
            sourceUri = info.uriString,
            isAppOwnedFile = false,
            sourceType = ProjectSourceType.IMPORTED.name,
            formatLabel = info.formatLabel,
            mimeType = info.mimeType,
            sampleRate = info.sampleRate,
            channelCount = info.channelCount,
            durationMs = info.durationMs,
            fileSizeBytes = info.sizeBytes,
            thresholdDb = defaults.defaultThresholdDb,
            minSilenceSec = defaults.defaultMinSilenceSec,
            paddingMs = defaults.defaultPaddingMs
        )
        projectDao.upsert(entity)
        return entity
    }

    suspend fun registerAppOwnedAudioFile(
        file: File,
        sourceType: ProjectSourceType,
        defaults: UserPreferences,
        customDisplayName: String? = null,
        trimmedMs: Long = 0L
    ): AudioProjectEntity? {
        val meta = AudioMetadataReader.inspectFile(file)
        if (meta !is MetadataResult.Success) return null
        val info = meta.info
        val entity = AudioProjectEntity(
            id = UUID.randomUUID().toString(),
            displayName = customDisplayName ?: info.displayName,
            sourceUri = Uri.fromFile(file).toString(),
            isAppOwnedFile = true,
            sourceType = sourceType.name,
            formatLabel = info.formatLabel,
            mimeType = info.mimeType,
            sampleRate = info.sampleRate,
            channelCount = info.channelCount,
            durationMs = info.durationMs,
            fileSizeBytes = file.length(),
            trimmedPreviewMs = trimmedMs,
            thresholdDb = defaults.defaultThresholdDb,
            minSilenceSec = defaults.defaultMinSilenceSec,
            paddingMs = defaults.defaultPaddingMs
        )
        projectDao.upsert(entity)
        return entity
    }

    suspend fun getProject(id: String): AudioProjectEntity? = projectDao.getById(id)

    suspend fun persistProjectEdits(
        projectId: String,
        config: AnalysisConfig,
        editModel: EditModel,
        trimmedPreviewMs: Long
    ) {
        val current = projectDao.getById(projectId) ?: return
        projectDao.update(
            current.copy(
                thresholdDb = config.thresholdDb,
                minSilenceSec = config.minSilenceSec,
                paddingMs = config.paddingMs,
                hysteresisEnabled = config.hysteresisEnabled,
                autoDetectEnabled = config.autoDetectEnabled,
                keepRangesSerialized = RangeCodec.encode(editModel.keepRanges),
                deleteRangesSerialized = RangeCodec.encode(editModel.deleteRanges),
                trimmedPreviewMs = trimmedPreviewMs,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun decodeProject(
        project: AudioProjectEntity,
        onProgress: (Long, Long?) -> Unit
    ): DecodeResult = heavyOpMutex.withLock {
        decoder.decodeToCache(
            sourceUri = Uri.parse(project.sourceUri),
            projectKey = project.id,
            onProgress = onProgress
        ).also { res ->
            if (res is DecodeResult.Success) {
                val idx = res.session.index
                projectDao.update(
                    project.copy(
                        sampleRate = idx.sampleRate,
                        channelCount = idx.channelCount,
                        durationMs = idx.durationMs,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    suspend fun exportProject(
        project: AudioProjectEntity,
        session: CachedAudioSession,
        plan: CutPlan,
        format: ExportFormat,
        defaults: UserPreferences,
        onProgress: (Long, Long) -> Unit,
        onVerifying: () -> Unit
    ): ExportOutcome = heavyOpMutex.withLock {
        val outcome = exporter.export(
            session = session,
            plan = plan,
            baseDisplayName = project.displayName,
            format = format,
            onProgress = onProgress,
            onVerifying = onVerifying
        )
        when (outcome) {
            is ExportOutcome.Success -> {
                val res = outcome.result
                val silenceRemovedMs = (res.removedFrames * 1000L) / session.index.sampleRate.toLong()
                val outName = "${project.displayName.substringBeforeLast('.')} (Trimmed).${format.extension}"
                registerAppOwnedAudioFile(
                    file = res.outputFile,
                    sourceType = ProjectSourceType.PROCESSED,
                    defaults = defaults,
                    customDisplayName = outName,
                    trimmedMs = silenceRemovedMs
                )
                historyDao.insert(
                    ProcessingHistoryEntity(
                        projectId = project.id,
                        displayName = project.displayName,
                        originalDurationMs = session.index.durationMs,
                        finalDurationMs = res.durationMs,
                        silenceRemovedMs = silenceRemovedMs,
                        segmentsCut = res.segmentsCut,
                        outputFormat = format.name,
                        outputUri = Uri.fromFile(res.outputFile).toString(),
                        originalSizeBytes = project.fileSizeBytes,
                        finalSizeBytes = res.fileSizeBytes,
                        status = HistoryStatus.SUCCESS.name
                    )
                )
            }
            is ExportOutcome.Error -> {
                historyDao.insert(
                    ProcessingHistoryEntity(
                        projectId = project.id,
                        displayName = project.displayName,
                        originalDurationMs = session.index.durationMs,
                        finalDurationMs = 0L,
                        silenceRemovedMs = 0L,
                        segmentsCut = 0,
                        outputFormat = format.name,
                        outputUri = null,
                        originalSizeBytes = project.fileSizeBytes,
                        finalSizeBytes = 0L,
                        status = HistoryStatus.FAILED.name,
                        errorDetail = outcome.error.toString()
                    )
                )
            }
        }
        outcome
    }

    suspend fun recordHistoryEntry(entry: ProcessingHistoryEntity) {
        historyDao.insert(entry)
    }

    suspend fun renameProject(id: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isNotEmpty()) {
            projectDao.rename(id, trimmed)
        }
    }

    suspend fun moveToRecycleBin(id: String) {
        projectDao.moveToRecycleBin(id)
    }

    suspend fun restoreFromRecycleBin(id: String) {
        projectDao.restoreFromRecycleBin(id)
    }

    /**
     * Permanently removes project from Room.
     * For app-owned files (recordings/exports), deletes the underlying app file and PCM cache.
     * For imported external files, NEVER deletes the original user file on device!
     */
    suspend fun deletePermanently(project: AudioProjectEntity) = withContext(Dispatchers.IO) {
        if (project.isAppOwnedFile) {
            runCatching {
                val uri = Uri.parse(project.sourceUri)
                if (uri.scheme == "file" && uri.path != null) {
                    File(uri.path!!).delete()
                }
            }
        }
        storageHelper.pcmFileFor(project.id).delete()
        storageHelper.indexFileFor(project.id).delete()
        projectDao.deletePermanently(project.id)
    }

    suspend fun emptyRecycleBin() = withContext(Dispatchers.IO) {
        val binned = projectDao.getAllInRecycleBin()
        binned.forEach { deletePermanently(it) }
        projectDao.clearRecycleBin()
    }

    /** Copies an exported file to a SAF destination URI; deletes the created document on copy failure (5.8). */
    suspend fun copyFileToDocumentUri(sourceFile: File, destUri: Uri): Boolean = withContext(Dispatchers.IO) {
        if (!sourceFile.exists()) return@withContext false
        try {
            context.contentResolver.openOutputStream(destUri)?.use { out ->
                FileInputStream(sourceFile).use { inp ->
                    inp.copyTo(out, bufferSize = 32_768)
                }
                out.flush()
            } ?: return@withContext false
            true
        } catch (_: Exception) {
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, destUri) }
            false
        }
    }

    /** Creates a FileProvider share intent with temporary read permission (Section 5.8). */
    fun createShareIntent(file: File, mimeType: String): Intent? {
        if (!file.exists()) return null
        return try {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, contentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } catch (_: Exception) {
            null
        }
    }
}
