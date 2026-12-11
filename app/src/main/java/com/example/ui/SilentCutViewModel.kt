package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.dsp.AnalysisConfig
import com.example.core.dsp.AudioError
import com.example.core.dsp.AudioPreset
import com.example.core.dsp.CutPlan
import com.example.core.dsp.CutPlanner
import com.example.core.dsp.EditHistory
import com.example.core.dsp.ExportFormat
import com.example.core.dsp.FrameRange
import com.example.core.dsp.OperationState
import com.example.core.dsp.ProcessingStage
import com.example.core.dsp.SilenceDetector
import com.example.core.media.AudioExporter
import com.example.core.media.AudioFileInfo
import com.example.core.media.AudioRecorderEngine
import com.example.core.media.CachedAudioSession
import com.example.core.media.DecodeResult
import com.example.core.media.ExportOutcome
import com.example.core.media.ExportedAudioResult
import com.example.core.media.MetadataResult
import com.example.core.media.PcmAudioPlayer
import com.example.core.media.PlaybackState
import com.example.core.media.RecorderSnapshot
import com.example.core.media.SimpleUriPlayer
import com.example.core.media.StorageHelper
import com.example.data.AppLanguage
import com.example.data.AudioProjectEntity
import com.example.data.AudioRepository
import com.example.data.HistoryStatus
import com.example.data.ProcessingHistoryEntity
import com.example.data.ProjectSourceType
import com.example.data.SilentCutDatabase
import com.example.data.ThemeMode
import com.example.data.UserPreferences
import com.example.data.UserPreferencesRepository
import com.example.service.AudioProcessingService
import com.example.service.AudioRecordingService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class EditorUiState(
    val project: AudioProjectEntity? = null,
    val session: CachedAudioSession? = null,
    val config: AnalysisConfig = AnalysisConfig(),
    val editHistory: EditHistory = EditHistory(),
    val cutPlan: CutPlan? = null,
    val selectedRange: FrameRange? = null,
    val isAdvancedMode: Boolean = false,
    val selectedPreset: AudioPreset? = AudioPreset.VOICE_NOTE,
    val exportFormat: ExportFormat = ExportFormat.WAV,
    val aacSupported: Boolean = false,
    val zoomLevel: Float = 1f,
    val scrollFraction: Float = 0f,
    val isLoadingProject: Boolean = false
)

enum class BatchItemStatus {
    PENDING,
    RUNNING,
    DONE,
    FAILED
}

data class BatchItem(
    val uri: Uri,
    val displayName: String,
    val status: BatchItemStatus = BatchItemStatus.PENDING,
    val silenceSavedMs: Long = 0L,
    val error: AudioError? = null
)

data class BatchUiState(
    val items: List<BatchItem> = emptyList(),
    val preset: AudioPreset = AudioPreset.VOICE_NOTE,
    val exportFormat: ExportFormat = ExportFormat.WAV,
    val isRunning: Boolean = false
)

data class ImportDetailsState(
    val isInspecting: Boolean = false,
    val info: AudioFileInfo? = null,
    val error: AudioError? = null
)

data class ResultsUiState(
    val project: AudioProjectEntity? = null,
    val originalDurationMs: Long = 0L,
    val originalSizeBytes: Long = 0L,
    val exported: ExportedAudioResult? = null
)

class SilentCutViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val storageHelper = StorageHelper(appContext)
    private val prefsRepo = UserPreferencesRepository(appContext)
    private val database: SilentCutDatabase = SilentCutDatabase.getInstance(appContext)

    val repository = AudioRepository(
        context = appContext,
        database = database,
        storageHelper = storageHelper,
        prefs = prefsRepo
    )

    val recorderEngine = AudioRecorderEngine(appContext, storageHelper)
    val pcmPlayer = PcmAudioPlayer(appContext)
    val uriPlayer = SimpleUriPlayer(appContext)

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferences.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        UserPreferences(
            onboardingCompleted = UserPreferencesRepository.isOnboardingCompletedSync(appContext),
            appLanguage = UserPreferencesRepository.readLanguageSync(appContext)
        )
    )

    val activeProjects: StateFlow<List<AudioProjectEntity>> = repository.activeProjects.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    val recycleBinProjects: StateFlow<List<AudioProjectEntity>> = repository.recycleBinProjects.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    val historyEntries: StateFlow<List<ProcessingHistoryEntity>> = repository.history.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    val totalSilenceRemovedMs: StateFlow<Long> = repository.totalSilenceRemovedMs.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        0L
    )

    val totalTracksCleaned: StateFlow<Int> = repository.totalTracksCleaned.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        0
    )

    val totalOriginalDurationMs: StateFlow<Long> = repository.totalOriginalDurationMs.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        0L
    )

    val recorderState: StateFlow<RecorderSnapshot> = recorderEngine.state
    val playbackState: StateFlow<PlaybackState> = pcmPlayer.state
    val simplePlayingUri: StateFlow<String?> = uriPlayer.playingUri

    private val _editorState = MutableStateFlow(EditorUiState())
    val editorState: StateFlow<EditorUiState> = _editorState.asStateFlow()

    private val _importState = MutableStateFlow(ImportDetailsState())
    val importState: StateFlow<ImportDetailsState> = _importState.asStateFlow()

    private val _operationState = MutableStateFlow<OperationState<ExportedAudioResult>>(OperationState.Idle)
    val operationState: StateFlow<OperationState<ExportedAudioResult>> = _operationState.asStateFlow()

    private val _resultsState = MutableStateFlow(ResultsUiState())
    val resultsState: StateFlow<ResultsUiState> = _resultsState.asStateFlow()

    private val _batchState = MutableStateFlow(BatchUiState())
    val batchState: StateFlow<BatchUiState> = _batchState.asStateFlow()

    private val _recoverableRecording = MutableStateFlow<File?>(null)
    val recoverableRecording: StateFlow<File?> = _recoverableRecording.asStateFlow()

    private val _cacheSizeBytes = MutableStateFlow(0L)
    val cacheSizeBytes: StateFlow<Long> = _cacheSizeBytes.asStateFlow()

    private val _uiError = MutableStateFlow<AudioError?>(null)
    val uiError: StateFlow<AudioError?> = _uiError.asStateFlow()

    private val _toastMessageRes = MutableStateFlow<Int?>(null)
    val toastMessageRes: StateFlow<Int?> = _toastMessageRes.asStateFlow()

    private var activeHeavyJob: Job? = null

    init {
        AudioProcessingService.onTimeoutCancelCallback = { cancelHeavyOperation() }
        viewModelScope.launch(Dispatchers.IO) {
            storageHelper.cleanInactiveCache()
            _cacheSizeBytes.value = storageHelper.computeCacheSizeBytes()
            val recoverable = storageHelper.findRecoverableRecordingParts().firstOrNull()
            _recoverableRecording.value = recoverable
        }
    }

    fun clearUiError() {
        _uiError.value = null
    }

    fun consumeToast() {
        _toastMessageRes.value = null
    }

    fun postToast(resId: Int) {
        _toastMessageRes.value = resId
    }

    /** D12: Pause preview playback cleanly when app enters background. */
    fun onAppBackgrounded() {
        pcmPlayer.pause()
        uriPlayer.stop()
    }

    // --- Onboarding & Preferences ---

    fun completeOnboarding() {
        prefsRepo.writeOnboardingSync(true)
        viewModelScope.launch { prefsRepo.setOnboardingCompleted(true) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun setAppLanguage(language: AppLanguage) {
        prefsRepo.writeAppLanguageSync(language)
        viewModelScope.launch { prefsRepo.setAppLanguage(language) }
    }

    fun updateDefaultProcessing(
        thresholdDb: Float = preferences.value.defaultThresholdDb,
        minSilenceSec: Float = preferences.value.defaultMinSilenceSec,
        paddingMs: Int = preferences.value.defaultPaddingMs,
        exportFormat: ExportFormat = preferences.value.defaultExportFormat
    ) {
        viewModelScope.launch {
            prefsRepo.setDefaultThresholdDb(thresholdDb)
            prefsRepo.setDefaultMinSilenceSec(minSilenceSec)
            prefsRepo.setDefaultPaddingMs(paddingMs)
            prefsRepo.setDefaultExportFormat(exportFormat)
        }
    }

    fun refreshCacheSize() {
        viewModelScope.launch(Dispatchers.IO) {
            _cacheSizeBytes.value = storageHelper.computeCacheSizeBytes()
        }
    }

    fun clearInactiveCache(toastRes: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            storageHelper.cleanInactiveCache()
            _cacheSizeBytes.value = storageHelper.computeCacheSizeBytes()
            _toastMessageRes.value = toastRes
        }
    }

    // --- Crash Recovery for Recordings (Section 5.7) ---

    fun recoverAbandonedRecording(onOpened: () -> Unit) {
        val part = _recoverableRecording.value ?: return
        viewModelScope.launch {
            val recovered = withContext(Dispatchers.IO) {
                storageHelper.recoverRecordingPart(part)
            }
            _recoverableRecording.value = null
            if (recovered != null) {
                val project = repository.registerAppOwnedAudioFile(
                    file = recovered,
                    sourceType = ProjectSourceType.RECORDING,
                    defaults = preferences.value,
                    customDisplayName = "Recovered_${recovered.nameWithoutExtension}.wav"
                )
                if (project != null) {
                    openProjectInEditor(project, onReady = onOpened)
                }
            }
        }
    }

    fun discardAbandonedRecording() {
        val part = _recoverableRecording.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            part.delete()
            _recoverableRecording.value = null
        }
    }

    // --- Import Flow ---

    fun inspectImportUri(uri: Uri, onInspected: () -> Unit) {
        uriPlayer.stop()
        pcmPlayer.pause()
        _importState.value = ImportDetailsState(isInspecting = true)
        viewModelScope.launch {
            when (val res = repository.inspectImportedUri(uri)) {
                is MetadataResult.Success -> {
                    _importState.value = ImportDetailsState(isInspecting = false, info = res.info)
                    onInspected()
                }
                is MetadataResult.Error -> {
                    _importState.value = ImportDetailsState(isInspecting = false, error = res.error)
                    _uiError.value = res.error
                }
            }
        }
    }

    fun confirmImportAndOpenEditor(onReady: () -> Unit, onProcessingStart: () -> Unit) {
        val info = _importState.value.info ?: return
        uriPlayer.stop()
        viewModelScope.launch {
            val project = repository.registerImportedProject(info, preferences.value)
            onProcessingStart()
            openProjectInEditor(project, onReady = onReady)
        }
    }

    // --- Recorder Flow ---

    fun startRecording() {
        pcmPlayer.pause()
        uriPlayer.stop()
        if (recorderEngine.startNew()) {
            AudioRecordingService.start(appContext)
        }
    }

    fun pauseRecording() {
        recorderEngine.pause()
    }

    fun resumeRecording() {
        if (recorderEngine.resume()) {
            AudioRecordingService.start(appContext)
        }
    }

    fun stopAndSaveRecording(onSavedProject: ((AudioProjectEntity) -> Unit)? = null) {
        AudioRecordingService.stop(appContext)
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) { recorderEngine.finishAndSave() }
            if (file != null) {
                val project = repository.registerAppOwnedAudioFile(
                    file = file,
                    sourceType = ProjectSourceType.RECORDING,
                    defaults = preferences.value
                )
                if (project != null) {
                    onSavedProject?.invoke(project)
                }
            }
        }
    }

    fun discardRecording() {
        AudioRecordingService.stop(appContext)
        recorderEngine.discard()
    }

    fun openSavedRecordingInEditor(onReady: () -> Unit, onProcessingStart: () -> Unit) {
        val saved = recorderState.value.savedFile ?: return
        uriPlayer.stop()
        viewModelScope.launch {
            val existing = activeProjects.value.firstOrNull {
                it.sourceUri == Uri.fromFile(saved).toString()
            } ?: repository.registerAppOwnedAudioFile(
                file = saved,
                sourceType = ProjectSourceType.RECORDING,
                defaults = preferences.value
            )
            if (existing != null) {
                onProcessingStart()
                openProjectInEditor(existing, onReady = onReady)
            }
        }
    }

    // --- Editor & Analysis ---

    fun restoreLastProjectIfNeeded() {
        if (_editorState.value.session != null || _editorState.value.isLoadingProject) return
        val lastId = preferences.value.lastOpenProjectId ?: return
        viewModelScope.launch {
            val proj = repository.getProject(lastId) ?: return@launch
            if (!proj.isInRecycleBin) {
                openProjectInEditor(proj)
            }
        }
    }

    fun openProjectInEditor(
        project: AudioProjectEntity,
        onReady: () -> Unit = {}
    ) {
        pcmPlayer.pause()
        uriPlayer.stop()
        activeHeavyJob?.cancel()

        _editorState.update { it.copy(project = project, isLoadingProject = true) }
        _operationState.value = OperationState.Running(ProcessingStage.DECODING)

        activeHeavyJob = viewModelScope.launch {
            AudioProcessingService.start(appContext)
            try {
                val decodeRes = repository.decodeProject(project) { done, estTotal ->
                    _operationState.value = OperationState.Running(
                        stage = ProcessingStage.DECODING,
                        framesDone = done,
                        framesTotal = estTotal
                    )
                }
                when (decodeRes) {
                    is DecodeResult.Success -> {
                        val session = decodeRes.session
                        val config = project.toAnalysisConfig()
                        val editModel = project.toEditModel()
                        _operationState.value = OperationState.Running(ProcessingStage.ANALYZING)
                        val autoCuts = withContext(Dispatchers.Default) {
                            SilenceDetector.detectCuts(session.index, config)
                        }
                        val plan = CutPlanner.buildPlan(session.index.totalFrames, autoCuts, editModel)
                        val aacOk = AudioExporter.isAacSupported(
                            session.index.sampleRate,
                            session.index.channelCount
                        )
                        val chosenFormat = if (preferences.value.defaultExportFormat == ExportFormat.M4A && aacOk) {
                            ExportFormat.M4A
                        } else ExportFormat.WAV

                        pcmPlayer.loadSession(session)
                        prefsRepo.setLastOpenProjectId(project.id)
                        val trimmedMs = (plan.removedFrames * 1000L) / session.index.sampleRate.toLong()
                        repository.persistProjectEdits(project.id, config, editModel, trimmedMs)
                        refreshCacheSize()

                        _editorState.value = EditorUiState(
                            project = project.copy(
                                sampleRate = session.index.sampleRate,
                                channelCount = session.index.channelCount,
                                durationMs = session.index.durationMs,
                                trimmedPreviewMs = trimmedMs
                            ),
                            session = session,
                            config = config,
                            editHistory = EditHistory(current = editModel),
                            cutPlan = plan,
                            selectedRange = null,
                            isAdvancedMode = _editorState.value.isAdvancedMode,
                            selectedPreset = findMatchingPreset(config),
                            exportFormat = chosenFormat,
                            aacSupported = aacOk,
                            zoomLevel = 1f,
                            scrollFraction = 0f,
                            isLoadingProject = false
                        )
                        _operationState.value = OperationState.Idle
                        onReady()
                    }
                    is DecodeResult.Error -> {
                        _editorState.update { it.copy(isLoadingProject = false) }
                        _operationState.value = OperationState.Failed(decodeRes.error)
                        _uiError.value = decodeRes.error
                    }
                }
            } catch (_: CancellationException) {
                _editorState.update { it.copy(isLoadingProject = false) }
                _operationState.value = OperationState.Cancelled
            } finally {
                AudioProcessingService.stop(appContext)
            }
        }
    }

    fun updateAnalysisConfig(transform: (AnalysisConfig) -> AnalysisConfig) {
        val state = _editorState.value
        val session = state.session ?: return
        val newConfig = transform(state.config).coerced()
        recomputePlan(session, newConfig, state.editHistory, findMatchingPreset(newConfig))
    }

    fun applyPreset(preset: AudioPreset) {
        val state = _editorState.value
        val session = state.session ?: return
        val newConfig = state.config.copy(
            thresholdDb = preset.thresholdDb,
            minSilenceSec = preset.minSilenceSec,
            paddingMs = preset.paddingMs,
            autoDetectEnabled = true
        ).coerced()
        recomputePlan(session, newConfig, state.editHistory, preset)
    }

    fun setEditorAdvancedMode(advanced: Boolean) {
        _editorState.update { it.copy(isAdvancedMode = advanced) }
    }

    fun setEditorExportFormat(format: ExportFormat) {
        val state = _editorState.value
        if (format == ExportFormat.M4A && !state.aacSupported) {
            _uiError.value = AudioError.EncoderUnavailable
            return
        }
        _editorState.update { it.copy(exportFormat = format) }
    }

    fun setWaveformZoom(zoom: Float) {
        _editorState.update { it.copy(zoomLevel = zoom.coerceIn(1f, 32f)) }
    }

    fun setWaveformScroll(fraction: Float) {
        _editorState.update { it.copy(scrollFraction = fraction.coerceIn(0f, 1f)) }
    }

    fun setSelectedRange(range: FrameRange?) {
        _editorState.update { it.copy(selectedRange = range) }
    }

    fun markKeepOnSelectionOrPlayhead() {
        val state = _editorState.value
        val session = state.session ?: return
        val plan = state.cutPlan ?: return
        val targetRange = state.selectedRange
            ?: plan.finalCuts.firstOrNull { it.containsFrame(playbackState.value.currentFrame) }
            ?: return

        val nextModel = state.editHistory.current.addKeep(targetRange, session.index.totalFrames)
        val nextHistory = state.editHistory.apply(nextModel)
        recomputePlan(session, state.config, nextHistory, state.selectedPreset)
    }

    fun markCutOnSelection() {
        val state = _editorState.value
        val session = state.session ?: return
        val targetRange = state.selectedRange ?: return
        val nextModel = state.editHistory.current.addDelete(targetRange, session.index.totalFrames)
        val nextHistory = state.editHistory.apply(nextModel)
        recomputePlan(session, state.config, nextHistory, state.selectedPreset)
    }

    fun toggleAutoCutSegmentKeep(segment: FrameRange, currentlyCut: Boolean) {
        val state = _editorState.value
        val session = state.session ?: return
        val nextModel = if (currentlyCut) {
            state.editHistory.current.addKeep(segment, session.index.totalFrames)
        } else {
            state.editHistory.current.clearRange(segment, session.index.totalFrames)
        }
        val nextHistory = state.editHistory.apply(nextModel)
        recomputePlan(session, state.config, nextHistory, state.selectedPreset)
    }

    fun undoEdit() {
        val state = _editorState.value
        val session = state.session ?: return
        if (!state.editHistory.canUndo) return
        recomputePlan(session, state.config, state.editHistory.undo(), state.selectedPreset)
    }

    fun redoEdit() {
        val state = _editorState.value
        val session = state.session ?: return
        if (!state.editHistory.canRedo) return
        recomputePlan(session, state.config, state.editHistory.redo(), state.selectedPreset)
    }

    private fun recomputePlan(
        session: CachedAudioSession,
        config: AnalysisConfig,
        history: EditHistory,
        preset: AudioPreset?
    ) {
        val autoCuts = SilenceDetector.detectCuts(session.index, config)
        val plan = CutPlanner.buildPlan(session.index.totalFrames, autoCuts, history.current)
        val trimmedMs = (plan.removedFrames * 1000L) / session.index.sampleRate.toLong()
        val projectId = _editorState.value.project?.id

        _editorState.update {
            it.copy(
                config = config,
                editHistory = history,
                cutPlan = plan,
                selectedPreset = preset,
                project = it.project?.copy(trimmedPreviewMs = trimmedMs)
            )
        }

        if (projectId != null) {
            viewModelScope.launch {
                repository.persistProjectEdits(projectId, config, history.current, trimmedMs)
            }
        }
    }

    // --- Editor Playback ---

    fun togglePlayOriginal() {
        val session = _editorState.value.session ?: return
        if (playbackState.value.isPlaying) {
            pcmPlayer.pause()
        } else {
            pcmPlayer.playOriginal(session, playbackState.value.currentFrame)
        }
    }

    fun togglePreviewCut() {
        val state = _editorState.value
        val session = state.session ?: return
        val plan = state.cutPlan ?: return
        if (plan.isNothingToExport) {
            _uiError.value = AudioError.NothingToExport
            return
        }
        if (playbackState.value.isPlaying) {
            pcmPlayer.pause()
        } else {
            pcmPlayer.playPreviewCut(session, plan.keptRanges, playbackState.value.currentFrame)
        }
    }

    fun auditionRange(range: FrameRange) {
        val session = _editorState.value.session ?: return
        pcmPlayer.playSegment(session, range)
    }

    fun seekBySeconds(deltaSeconds: Int) {
        val session = _editorState.value.session ?: return
        val deltaFrames = deltaSeconds.toLong() * session.index.sampleRate.toLong()
        val target = (playbackState.value.currentFrame + deltaFrames).coerceIn(0L, session.index.totalFrames)
        val wasPlaying = playbackState.value.isPlaying
        val prevMode = playbackState.value.mode
        pcmPlayer.seekTo(target)
        if (wasPlaying) {
            if (prevMode == com.example.core.media.PlaybackMode.PREVIEW_CUT) {
                val kept = _editorState.value.cutPlan?.keptRanges ?: return
                pcmPlayer.playPreviewCut(session, kept, target)
            } else {
                pcmPlayer.playOriginal(session, target)
            }
        }
    }

    fun seekToFrame(frame: Long) {
        val session = _editorState.value.session ?: return
        val wasPlaying = playbackState.value.isPlaying
        pcmPlayer.seekTo(frame)
        if (wasPlaying) {
            pcmPlayer.playOriginal(session, frame)
        }
    }

    // --- Export Flow ---

    fun exportCurrentProject(onStarted: () -> Unit, onDone: () -> Unit) {
        val state = _editorState.value
        val project = state.project ?: return
        val session = state.session ?: return
        val plan = state.cutPlan ?: return

        if (plan.isNothingToExport) {
            _uiError.value = AudioError.NothingToExport
            return
        }

        pcmPlayer.pause()
        uriPlayer.stop()
        activeHeavyJob?.cancel()
        onStarted()

        _operationState.value = OperationState.Running(
            stage = ProcessingStage.EXPORTING,
            framesDone = 0L,
            framesTotal = plan.keptFrames
        )

        activeHeavyJob = viewModelScope.launch {
            AudioProcessingService.start(appContext)
            try {
                val outcome = repository.exportProject(
                    project = project,
                    session = session,
                    plan = plan,
                    format = state.exportFormat,
                    defaults = preferences.value,
                    onProgress = { done, total ->
                        _operationState.value = OperationState.Running(
                            stage = ProcessingStage.EXPORTING,
                            framesDone = done,
                            framesTotal = total
                        )
                    },
                    onVerifying = {
                        _operationState.value = OperationState.Running(
                            stage = ProcessingStage.VERIFYING,
                            framesDone = plan.keptFrames,
                            framesTotal = plan.keptFrames
                        )
                    }
                )
                when (outcome) {
                    is ExportOutcome.Success -> {
                        _resultsState.value = ResultsUiState(
                            project = project,
                            originalDurationMs = session.index.durationMs,
                            originalSizeBytes = project.fileSizeBytes,
                            exported = outcome.result
                        )
                        _operationState.value = OperationState.Done(outcome.result)
                        onDone()
                    }
                    is ExportOutcome.Error -> {
                        _operationState.value = OperationState.Failed(outcome.error)
                        _uiError.value = outcome.error
                    }
                }
            } catch (_: CancellationException) {
                repository.recordHistoryEntry(
                    ProcessingHistoryEntity(
                        projectId = project.id,
                        displayName = project.displayName,
                        originalDurationMs = session.index.durationMs,
                        finalDurationMs = 0L,
                        silenceRemovedMs = 0L,
                        segmentsCut = 0,
                        outputFormat = state.exportFormat.name,
                        outputUri = null,
                        originalSizeBytes = project.fileSizeBytes,
                        finalSizeBytes = 0L,
                        status = HistoryStatus.CANCELLED.name
                    )
                )
                _operationState.value = OperationState.Cancelled
            } finally {
                AudioProcessingService.stop(appContext)
            }
        }
    }

    fun cancelHeavyOperation() {
        activeHeavyJob?.cancel()
        activeHeavyJob = null
        AudioProcessingService.stop(appContext)
        _operationState.value = OperationState.Cancelled
        _batchState.update { it.copy(isRunning = false) }
    }

    fun resetOperationState() {
        _operationState.value = OperationState.Idle
    }

    // --- Save & Share Exported File ---

    fun saveExportedFileToUri(destUri: Uri, successToastRes: Int) {
        val file = _resultsState.value.exported?.outputFile ?: return
        viewModelScope.launch {
            val ok = repository.copyFileToDocumentUri(file, destUri)
            if (ok) {
                _toastMessageRes.value = successToastRes
            } else {
                _uiError.value = AudioError.AccessLost
            }
        }
    }

    fun buildShareIntentForFile(file: File, mimeType: String): Intent? =
        repository.createShareIntent(file, mimeType)

    // --- Library & Recycle Bin ---

    fun renameProject(id: String, newName: String) {
        viewModelScope.launch { repository.renameProject(id, newName) }
    }

    fun moveToRecycleBin(id: String) {
        viewModelScope.launch {
            if (_editorState.value.project?.id == id) {
                pcmPlayer.pause()
                _editorState.value = EditorUiState()
                prefsRepo.setLastOpenProjectId(null)
            }
            repository.moveToRecycleBin(id)
        }
    }

    fun restoreProject(id: String) {
        viewModelScope.launch { repository.restoreFromRecycleBin(id) }
    }

    fun deletePermanently(project: AudioProjectEntity) {
        viewModelScope.launch {
            repository.deletePermanently(project)
            refreshCacheSize()
        }
    }

    fun emptyRecycleBin() {
        viewModelScope.launch {
            repository.emptyRecycleBin()
            refreshCacheSize()
        }
    }

    // --- Batch Processing (D15) ---

    fun addBatchUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val newItems = uris.map { uri ->
                repository.takePersistableReadPermission(uri)
                val name = when (val meta = repository.inspectImportedUri(uri)) {
                    is MetadataResult.Success -> meta.info.displayName
                    is MetadataResult.Error -> uri.lastPathSegment?.substringAfterLast('/') ?: "Audio"
                }
                BatchItem(uri = uri, displayName = name)
            }
            _batchState.update { state ->
                val existingUris = state.items.map { it.uri }.toSet()
                state.copy(items = state.items + newItems.filterNot { it.uri in existingUris })
            }
        }
    }

    fun removeBatchItem(uri: Uri) {
        if (_batchState.value.isRunning) return
        _batchState.update { s -> s.copy(items = s.items.filterNot { it.uri == uri }) }
    }

    fun setBatchPreset(preset: AudioPreset) {
        _batchState.update { it.copy(preset = preset) }
    }

    fun setBatchExportFormat(format: ExportFormat) {
        _batchState.update { it.copy(exportFormat = format) }
    }

    fun startBatchProcessing() {
        val current = _batchState.value
        if (current.isRunning || current.items.isEmpty()) return
        activeHeavyJob?.cancel()

        _batchState.update { it.copy(isRunning = true) }
        activeHeavyJob = viewModelScope.launch {
            AudioProcessingService.start(appContext)
            try {
                val preset = _batchState.value.preset
                val requestedFormat = _batchState.value.exportFormat
                val config = AnalysisConfig(
                    thresholdDb = preset.thresholdDb,
                    minSilenceSec = preset.minSilenceSec,
                    paddingMs = preset.paddingMs
                )

                val snapshotItems = _batchState.value.items
                for (item in snapshotItems) {
                    if (item.status == BatchItemStatus.DONE) continue
                    updateBatchItem(item.uri) { it.copy(status = BatchItemStatus.RUNNING, error = null) }

                    val metaRes = repository.inspectImportedUri(item.uri)
                    if (metaRes is MetadataResult.Error) {
                        updateBatchItem(item.uri) {
                            it.copy(status = BatchItemStatus.FAILED, error = metaRes.error)
                        }
                        continue
                    }
                    val info = (metaRes as MetadataResult.Success).info
                    val project = repository.registerImportedProject(info, preferences.value)
                    val decRes = repository.decodeProject(project) { _, _ -> }
                    if (decRes is DecodeResult.Error) {
                        updateBatchItem(item.uri) {
                            it.copy(status = BatchItemStatus.FAILED, error = decRes.error)
                        }
                        continue
                    }
                    val session = (decRes as DecodeResult.Success).session
                    val cuts = withContext(Dispatchers.Default) {
                        SilenceDetector.detectCuts(session.index, config)
                    }
                    val plan = CutPlanner.buildPlan(session.index.totalFrames, cuts, com.example.core.dsp.EditModel())
                    if (plan.isNothingToExport) {
                        updateBatchItem(item.uri) {
                            it.copy(status = BatchItemStatus.FAILED, error = AudioError.NothingToExport)
                        }
                        continue
                    }

                    val effectiveFormat = if (requestedFormat == ExportFormat.M4A &&
                        AudioExporter.isAacSupported(session.index.sampleRate, session.index.channelCount)
                    ) ExportFormat.M4A else ExportFormat.WAV

                    val exportRes = repository.exportProject(
                        project = project,
                        session = session,
                        plan = plan,
                        format = effectiveFormat,
                        defaults = preferences.value,
                        onProgress = { _, _ -> },
                        onVerifying = {}
                    )
                    when (exportRes) {
                        is ExportOutcome.Success -> {
                            val savedMs = (exportRes.result.removedFrames * 1000L) / session.index.sampleRate.toLong()
                            updateBatchItem(item.uri) {
                                it.copy(status = BatchItemStatus.DONE, silenceSavedMs = savedMs)
                            }
                        }
                        is ExportOutcome.Error -> {
                            updateBatchItem(item.uri) {
                                it.copy(status = BatchItemStatus.FAILED, error = exportRes.error)
                            }
                        }
                    }
                }
            } finally {
                _batchState.update { it.copy(isRunning = false) }
                AudioProcessingService.stop(appContext)
                refreshCacheSize()
            }
        }
    }

    private fun updateBatchItem(uri: Uri, transform: (BatchItem) -> BatchItem) {
        _batchState.update { state ->
            state.copy(items = state.items.map { if (it.uri == uri) transform(it) else it })
        }
    }

    private fun findMatchingPreset(config: AnalysisConfig): AudioPreset? {
        return AudioPreset.entries.firstOrNull { p ->
            p.thresholdDb == config.thresholdDb &&
                p.minSilenceSec == config.minSilenceSec &&
                p.paddingMs == config.paddingMs
        }
    }

    override fun onCleared() {
        super.onCleared()
        pcmPlayer.pause()
        uriPlayer.stop()
        recorderEngine.pause()
        AudioRecordingService.stop(appContext)
        AudioProcessingService.stop(appContext)
    }
}
