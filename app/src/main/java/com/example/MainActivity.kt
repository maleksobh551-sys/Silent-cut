package com.example

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.dsp.ExportFormat
import com.example.data.AppLanguage
import com.example.data.UserPreferencesRepository
import com.example.ui.SilentCutViewModel
import com.example.ui.components.FloatingBottomNavBar
import com.example.ui.components.MainNavTab
import com.example.ui.components.audioErrorToText
import com.example.ui.screens.BatchScreen
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.HistoryStatsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ImportDetailsScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.ProcessingScreen
import com.example.ui.screens.RecorderScreen
import com.example.ui.screens.RecycleBinScreen
import com.example.ui.screens.ResultsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SilentCutTheme
import com.example.ui.theme.SunsetOrange
import java.util.Locale

private object Routes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val EDITOR = "editor"
    const val RECORD = "record"
    const val LIBRARY = "library"
    const val SETTINGS = "settings"
    const val IMPORT_DETAILS = "import_details"
    const val PROCESSING = "processing"
    const val RESULTS = "results"
    const val RECYCLE_BIN = "recycle_bin"
    const val HISTORY = "history"
    const val BATCH = "batch"
}

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        val lang = UserPreferencesRepository.readLanguageSync(newBase)
        val wrapped = applyLanguageContext(newBase, lang)
        super.attachBaseContext(wrapped)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: SilentCutViewModel = viewModel()
            SilentCutAppRoot(viewModel = vm)
        }
    }
}

private fun applyLanguageContext(base: Context, language: AppLanguage): Context {
    if (language == AppLanguage.SYSTEM) return base
    val locale = when (language) {
        AppLanguage.AR -> Locale.forLanguageTag("ar")
        AppLanguage.EN -> Locale.forLanguageTag("en")
        AppLanguage.SYSTEM -> return base
    }
    Locale.setDefault(locale)
    val config = Configuration(base.resources.configuration)
    config.setLocale(locale)
    config.setLayoutDirection(locale)
    return base.createConfigurationContext(config)
}

@Composable
fun SilentCutAppRoot(viewModel: SilentCutViewModel) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val resolvedLocale = remember(prefs.appLanguage) {
        when (prefs.appLanguage) {
            AppLanguage.AR -> Locale.forLanguageTag("ar")
            AppLanguage.EN -> Locale.forLanguageTag("en")
            AppLanguage.SYSTEM -> Locale.getDefault()
        }
    }
    val isArabic = resolvedLocale.language.equals("ar", ignoreCase = true)
    val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

    // D12: Pause playback cleanly when app enters background
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.onAppBackgrounded()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Keep LocalContext untouched (always the real Activity!) so NavController, Dialogs, and Intents never crash
    CompositionLocalProvider(
        LocalLayoutDirection provides layoutDirection
    ) {
        SilentCutTheme(
            themeMode = prefs.themeMode,
            isArabic = isArabic
        ) {
            SilentCutNavShell(
                viewModel = viewModel,
                activityContext = context,
                onboardingCompleted = prefs.onboardingCompleted
            )
        }
    }
}

@Composable
private fun SilentCutNavShell(
    viewModel: SilentCutViewModel,
    activityContext: Context,
    onboardingCompleted: Boolean
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val activeProjects by viewModel.activeProjects.collectAsStateWithLifecycle()
    val recycleBin by viewModel.recycleBinProjects.collectAsStateWithLifecycle()
    val history by viewModel.historyEntries.collectAsStateWithLifecycle()
    val totalSilenceMs by viewModel.totalSilenceRemovedMs.collectAsStateWithLifecycle()
    val totalCleaned by viewModel.totalTracksCleaned.collectAsStateWithLifecycle()
    val totalOriginalMs by viewModel.totalOriginalDurationMs.collectAsStateWithLifecycle()
    val recoverableRecording by viewModel.recoverableRecording.collectAsStateWithLifecycle()
    val cacheSizeBytes by viewModel.cacheSizeBytes.collectAsStateWithLifecycle()

    val importState by viewModel.importState.collectAsStateWithLifecycle()
    val editorState by viewModel.editorState.collectAsStateWithLifecycle()
    val recorderState by viewModel.recorderState.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val simplePlayingUri by viewModel.simplePlayingUri.collectAsStateWithLifecycle()
    val operationState by viewModel.operationState.collectAsStateWithLifecycle()
    val resultsState by viewModel.resultsState.collectAsStateWithLifecycle()
    val batchState by viewModel.batchState.collectAsStateWithLifecycle()
    val uiError by viewModel.uiError.collectAsStateWithLifecycle()
    val toastRes by viewModel.toastMessageRes.collectAsStateWithLifecycle()

    val toastText = toastRes?.let { stringResource(it) }
    LaunchedEffect(toastText) {
        if (toastText != null) {
            snackbarHostState.showSnackbar(toastText)
            viewModel.consumeToast()
        }
    }

    // SAF Single Audio File Picker (Section 5: ACTION_OPEN_DOCUMENT)
    val openAudioLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.inspectImportUri(uri) {
                navController.navigate(Routes.IMPORT_DETAILS) {
                    launchSingleTop = true
                }
            }
        }
    }

    // SAF Multiple Audio File Picker for Batch Processing (D15)
    val openBatchLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addBatchUris(uris)
        }
    }

    // SAF Save Exported File (Section 5.8: ACTION_CREATE_DOCUMENT)
    val saveWavLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/wav")
    ) { destUri ->
        if (destUri != null) {
            viewModel.saveExportedFileToUri(destUri, R.string.saved_to_device_msg)
        }
    }
    val saveM4aLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/mp4")
    ) { destUri ->
        if (destUri != null) {
            viewModel.saveExportedFileToUri(destUri, R.string.saved_to_device_msg)
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val topTabs = remember { MainNavTab.entries.associateBy { it.route } }
    val activeTopTab = topTabs[currentRoute]

    // Start straight on Home if onboarding completed, or Onboarding on first run (sync read -> zero flicker!)
    val startDestination = remember {
        if (onboardingCompleted) Routes.HOME else Routes.ONBOARDING
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { _ ->
        Box(modifier = Modifier.fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = startDestination,
                modifier = Modifier.fillMaxSize()
            ) {
                composable(Routes.ONBOARDING) {
                    OnboardingScreen(
                        onFinish = {
                            viewModel.completeOnboarding()
                            navController.navigate(Routes.HOME) {
                                popUpTo(Routes.ONBOARDING) { inclusive = true }
                            }
                        }
                    )
                }

                composable(Routes.HOME) {
                    HomeScreen(
                        recentProjects = activeProjects,
                        totalSilenceRemovedMs = totalSilenceMs,
                        totalTracksCleaned = totalCleaned,
                        recycleBinCount = recycleBin.size,
                        recoverableRecording = recoverableRecording,
                        onImportClick = { openAudioLauncher.launch(arrayOf("audio/*")) },
                        onRecordClick = {
                            navController.navigate(Routes.RECORD) { launchSingleTop = true }
                        },
                        onOpenProject = { project ->
                            navController.navigate(Routes.PROCESSING) { launchSingleTop = true }
                            viewModel.openProjectInEditor(project) {
                                navController.navigate(Routes.EDITOR) {
                                    popUpTo(Routes.PROCESSING) { inclusive = true }
                                    launchSingleTop = true
                                }
                            }
                        },
                        onViewAllLibrary = {
                            navController.navigate(Routes.LIBRARY) { launchSingleTop = true }
                        },
                        onOpenHistory = {
                            navController.navigate(Routes.HISTORY) { launchSingleTop = true }
                        },
                        onOpenBatch = {
                            navController.navigate(Routes.BATCH) { launchSingleTop = true }
                        },
                        onOpenRecycleBin = {
                            navController.navigate(Routes.RECYCLE_BIN) { launchSingleTop = true }
                        },
                        onOpenSettings = {
                            navController.navigate(Routes.SETTINGS) { launchSingleTop = true }
                        },
                        onRecoverRecording = {
                            viewModel.recoverAbandonedRecording {
                                navController.navigate(Routes.EDITOR) { launchSingleTop = true }
                            }
                        },
                        onDiscardRecovery = { viewModel.discardAbandonedRecording() }
                    )
                }

                composable(Routes.IMPORT_DETAILS) {
                    ImportDetailsScreen(
                        importState = importState,
                        playingUri = simplePlayingUri,
                        onBack = {
                            viewModel.uriPlayer.stop()
                            navController.popBackStack()
                        },
                        onReplaceFile = { openAudioLauncher.launch(arrayOf("audio/*")) },
                        onTogglePreview = { uriStr -> viewModel.uriPlayer.togglePlay(uriStr) },
                        onConfirmAnalyze = {
                            viewModel.confirmImportAndOpenEditor(
                                onProcessingStart = {
                                    navController.navigate(Routes.PROCESSING) {
                                        popUpTo(Routes.IMPORT_DETAILS) { inclusive = true }
                                    }
                                },
                                onReady = {
                                    navController.navigate(Routes.EDITOR) {
                                        popUpTo(Routes.PROCESSING) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }
                    )
                }

                composable(Routes.EDITOR) {
                    LaunchedEffect(Unit) {
                        viewModel.restoreLastProjectIfNeeded()
                    }
                    EditorScreen(
                        editorState = editorState,
                        playbackState = playbackState,
                        onImportClick = { openAudioLauncher.launch(arrayOf("audio/*")) },
                        onRecordClick = {
                            navController.navigate(Routes.RECORD) { launchSingleTop = true }
                        },
                        onSeekFrame = { viewModel.seekToFrame(it) },
                        onSeekBySeconds = { viewModel.seekBySeconds(it) },
                        onSelectRange = { viewModel.setSelectedRange(it) },
                        onTogglePlayOriginal = { viewModel.togglePlayOriginal() },
                        onTogglePreviewCut = { viewModel.togglePreviewCut() },
                        onAuditionRange = { viewModel.auditionRange(it) },
                        onMarkKeep = { viewModel.markKeepOnSelectionOrPlayhead() },
                        onMarkCut = { viewModel.markCutOnSelection() },
                        onToggleAutoSegment = { seg, currentlyCut ->
                            viewModel.toggleAutoCutSegmentKeep(seg, currentlyCut)
                        },
                        onUndo = { viewModel.undoEdit() },
                        onRedo = { viewModel.redoEdit() },
                        onZoomChange = { viewModel.setWaveformZoom(it) },
                        onScrollChange = { viewModel.setWaveformScroll(it) },
                        onUpdateConfig = { viewModel.updateAnalysisConfig(it) },
                        onApplyPreset = { viewModel.applyPreset(it) },
                        onSetAdvancedMode = { viewModel.setEditorAdvancedMode(it) },
                        onSetExportFormat = { viewModel.setEditorExportFormat(it) },
                        onRemoveSilenceExport = {
                            viewModel.exportCurrentProject(
                                onStarted = {
                                    navController.navigate(Routes.PROCESSING) { launchSingleTop = true }
                                },
                                onDone = {
                                    navController.navigate(Routes.RESULTS) {
                                        popUpTo(Routes.PROCESSING) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }
                    )
                }

                composable(Routes.RECORD) {
                    RecorderScreen(
                        recorderState = recorderState,
                        playingUri = simplePlayingUri,
                        onStart = { viewModel.startRecording() },
                        onPause = { viewModel.pauseRecording() },
                        onResume = { viewModel.resumeRecording() },
                        onStopAndSave = { viewModel.stopAndSaveRecording() },
                        onDiscard = { viewModel.discardRecording() },
                        onResetNew = { viewModel.recorderEngine.resetToIdle() },
                        onTogglePreviewSaved = { uriStr -> viewModel.uriPlayer.togglePlay(uriStr) },
                        onOpenSavedInEditor = {
                            viewModel.openSavedRecordingInEditor(
                                onProcessingStart = {
                                    navController.navigate(Routes.PROCESSING) { launchSingleTop = true }
                                },
                                onReady = {
                                    navController.navigate(Routes.EDITOR) {
                                        popUpTo(Routes.PROCESSING) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }
                    )
                }

                composable(Routes.PROCESSING) {
                    ProcessingScreen(
                        operationState = operationState,
                        onCancel = { viewModel.cancelHeavyOperation() },
                        onDoneBack = {
                            viewModel.resetOperationState()
                            navController.popBackStack()
                        }
                    )
                }

                composable(Routes.RESULTS) {
                    ResultsScreen(
                        results = resultsState,
                        playingUri = simplePlayingUri,
                        onBack = {
                            viewModel.uriPlayer.stop()
                            navController.popBackStack()
                        },
                        onTogglePlayOutput = { uriStr -> viewModel.uriPlayer.togglePlay(uriStr) },
                        onSaveToDevice = {
                            val exp = resultsState.exported ?: return@ResultsScreen
                            if (exp.format == ExportFormat.M4A) {
                                saveM4aLauncher.launch(exp.outputFile.name)
                            } else {
                                saveWavLauncher.launch(exp.outputFile.name)
                            }
                        },
                        onShare = {
                            val exp = resultsState.exported ?: return@ResultsScreen
                            val intent = viewModel.buildShareIntentForFile(exp.outputFile, exp.format.mimeType)
                            if (intent != null) {
                                activityContext.startActivity(Intent.createChooser(intent, exp.outputFile.name))
                            }
                        },
                        onReEdit = {
                            viewModel.uriPlayer.stop()
                            navController.navigate(Routes.EDITOR) {
                                popUpTo(Routes.RESULTS) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    )
                }

                composable(Routes.LIBRARY) {
                    LibraryScreen(
                        projects = activeProjects,
                        recycleBinCount = recycleBin.size,
                        playingUri = simplePlayingUri,
                        onOpenInEditor = { project ->
                            navController.navigate(Routes.PROCESSING) { launchSingleTop = true }
                            viewModel.openProjectInEditor(project) {
                                navController.navigate(Routes.EDITOR) {
                                    popUpTo(Routes.PROCESSING) { inclusive = true }
                                    launchSingleTop = true
                                }
                            }
                        },
                        onTogglePlay = { uriStr -> viewModel.uriPlayer.togglePlay(uriStr) },
                        onRename = { id, newName -> viewModel.renameProject(id, newName) },
                        onShare = { file, mime ->
                            val intent = viewModel.buildShareIntentForFile(file, mime)
                            if (intent != null) {
                                activityContext.startActivity(Intent.createChooser(intent, file.name))
                            }
                        },
                        onMoveToBin = { viewModel.moveToRecycleBin(it) },
                        onOpenRecycleBin = {
                            navController.navigate(Routes.RECYCLE_BIN) { launchSingleTop = true }
                        },
                        onOpenBatch = {
                            navController.navigate(Routes.BATCH) { launchSingleTop = true }
                        }
                    )
                }

                composable(Routes.RECYCLE_BIN) {
                    RecycleBinScreen(
                        binnedProjects = recycleBin,
                        onBack = { navController.popBackStack() },
                        onRestore = { viewModel.restoreProject(it) },
                        onDeletePermanently = { viewModel.deletePermanently(it) },
                        onEmptyBin = { viewModel.emptyRecycleBin() }
                    )
                }

                composable(Routes.HISTORY) {
                    HistoryStatsScreen(
                        history = history,
                        totalSilenceRemovedMs = totalSilenceMs,
                        totalTracksCleaned = totalCleaned,
                        totalOriginalDurationMs = totalOriginalMs,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.BATCH) {
                    BatchScreen(
                        batchState = batchState,
                        onBack = { navController.popBackStack() },
                        onAddFiles = { openBatchLauncher.launch(arrayOf("audio/*")) },
                        onRemoveItem = { viewModel.removeBatchItem(it) },
                        onSelectPreset = { viewModel.setBatchPreset(it) },
                        onSelectFormat = { viewModel.setBatchExportFormat(it) },
                        onStartBatch = { viewModel.startBatchProcessing() },
                        onCancelBatch = { viewModel.cancelHeavyOperation() }
                    )
                }

                composable(Routes.SETTINGS) {
                    LaunchedEffect(Unit) { viewModel.refreshCacheSize() }
                    SettingsScreen(
                        prefs = prefs,
                        cacheSizeBytes = cacheSizeBytes,
                        onSetThemeMode = { viewModel.setThemeMode(it) },
                        onSetLanguage = { lang ->
                            if (lang != prefs.appLanguage) {
                                viewModel.setAppLanguage(lang)
                                (activityContext as? Activity)?.recreate()
                            }
                        },
                        onUpdateDefaults = { t, m, p, f ->
                            viewModel.updateDefaultProcessing(t, m, p, f)
                        },
                        onClearCache = { viewModel.clearInactiveCache(R.string.cache_cleared_msg) }
                    )
                }
            }

            // Floating Sunset Orange Bottom Navigation Bar on top-level tabs (Exact PDF Page 2 Clone)
            if (activeTopTab != null) {
                FloatingBottomNavBar(
                    currentTab = activeTopTab,
                    onSelectTab = { tab ->
                        if (tab.route != currentRoute) {
                            navController.navigate(tab.route) {
                                popUpTo(Routes.HOME) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }

    // Localized Error Dialog for AudioError
    uiError?.let { err ->
        AlertDialog(
            onDismissRequest = { viewModel.clearUiError() },
            title = { Text(stringResource(R.string.app_name)) },
            text = { Text(audioErrorToText(err)) },
            confirmButton = {
                Button(
                    onClick = { viewModel.clearUiError() },
                    colors = ButtonDefaults.buttonColors(containerColor = SunsetOrange, contentColor = PureWhite)
                ) {
                    Text(stringResource(R.string.confirm))
                }
            }
        )
    }
}
