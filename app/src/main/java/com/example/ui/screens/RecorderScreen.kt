package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.core.media.RecorderSnapshot
import com.example.core.media.RecorderStatus
import com.example.core.media.StorageHelper
import com.example.ui.components.SilentCutBrandLogo
import com.example.ui.components.audioErrorToText
import com.example.ui.theme.BurntOrange
import com.example.ui.theme.DeepBrown
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SilentCutThemeTokens
import com.example.ui.theme.SunsetOrange
import com.example.ui.theme.WarmAmber
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun RecorderScreen(
    recorderState: RecorderSnapshot,
    playingUri: String?,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStopAndSave: () -> Unit,
    onDiscard: () -> Unit,
    onResetNew: () -> Unit,
    onTogglePreviewSaved: (String) -> Unit,
    onOpenSavedInEditor: () -> Unit
) {
    val context = LocalContext.current
    val palette = SilentCutThemeTokens.colors

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionDeniedOnce by remember { mutableStateOf(false) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        // Notification permission denial never blocks recording (Section 5.1)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            onStart()
        } else {
            permissionDeniedOnce = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SilentCutBrandLogo(size = 42.dp, cornerRadius = 12.dp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.recorder_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.primaryText
                        )
                        Text(
                            text = stringResource(R.string.record_specs_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.mutedText
                        )
                    }
                }
            }

            // Permission rationale card if mic not yet granted
            if (!hasMicPermission && recorderState.status == RecorderStatus.IDLE) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = palette.surface,
                    border = BorderStroke(1.dp, palette.divider),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = palette.peachTint,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Mic,
                                        contentDescription = null,
                                        tint = SunsetOrange
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.mic_permission_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.primaryText
                            )
                        }
                        Text(
                            text = stringResource(R.string.mic_permission_rationale),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.mutedText
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SunsetOrange,
                                    contentColor = PureWhite
                                ),
                                modifier = Modifier.testTag("grant_mic_button")
                            ) {
                                Text(stringResource(R.string.grant_permission))
                            }
                            if (permissionDeniedOnce) {
                                OutlinedButton(
                                    onClick = {
                                        val intent = Intent(
                                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            Uri.fromParts("package", context.packageName, null)
                                        ).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(intent)
                                    },
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.testTag("open_app_settings_button")
                                ) {
                                    Text(stringResource(R.string.open_settings))
                                }
                            }
                        }
                    }
                }
            }

            // Main Studio Recorder Card (Dark Deep Brown card matching PDF visual aesthetic)
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = palette.darkCardBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Status Pill
                    val statusText = when {
                        recorderState.micSilenced -> stringResource(R.string.recorder_silenced)
                        recorderState.limitReached -> stringResource(R.string.recorder_limit_reached)
                        recorderState.status == RecorderStatus.RECORDING -> stringResource(R.string.recorder_recording)
                        recorderState.status == RecorderStatus.PAUSED -> stringResource(R.string.recorder_paused)
                        recorderState.status == RecorderStatus.SAVED -> stringResource(R.string.recorder_saved_msg)
                        else -> stringResource(R.string.recorder_ready)
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (recorderState.status == RecorderStatus.RECORDING) {
                            SunsetOrange.copy(alpha = 0.22f)
                        } else {
                            PureWhite.copy(alpha = 0.10f)
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (recorderState.micSilenced) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                contentDescription = null,
                                tint = if (recorderState.status == RecorderStatus.RECORDING) WarmAmber else palette.darkCardSubtext,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.darkCardText
                            )
                        }
                    }

                    // Tabular Monospace Timer (from actual PCM frames written, never wall clock!)
                    Text(
                        text = StorageHelper.formatDurationMs(recorderState.elapsedMs),
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 44.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = palette.darkCardText
                    )

                    Text(
                        text = String.format(
                            Locale.US,
                            "%.0f dBFS • / 60:00",
                            recorderState.currentDb.coerceIn(-96f, 0f)
                        ),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFamily
                        ),
                        color = palette.darkCardSubtext
                    )

                    // Real Live PCM Waveform Visualizer (Strictly LTR per D16!)
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = DeepBrown.copy(alpha = 0.55f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(110.dp)
                        ) {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp, vertical = 14.dp)
                            ) {
                                val bars = recorderState.livePeaks
                                val maxBars = 64
                                val step = size.width / maxBars.toFloat()
                                val cy = size.height / 2f

                                if (bars.isEmpty()) {
                                    drawLine(
                                        color = WarmAmber.copy(alpha = 0.25f),
                                        start = Offset(0f, cy),
                                        end = Offset(size.width, cy),
                                        strokeWidth = 2f
                                    )
                                } else {
                                    val visible = bars.takeLast(maxBars)
                                    val startOffset = maxBars - visible.size
                                    for (i in visible.indices) {
                                        val amp = visible[i].coerceIn(0.05f, 1f)
                                        val half = (size.height * 0.45f) * amp
                                        val x = (startOffset + i) * step + step / 2f
                                        drawLine(
                                            color = if (i % 2 == 0) WarmAmber else SunsetOrange,
                                            start = Offset(x, cy - half),
                                            end = Offset(x, cy + half),
                                            strokeWidth = (step * 0.55f).coerceAtLeast(3f),
                                            cap = StrokeCap.Round
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Error message inside recorder card if any
                    recorderState.error?.let { err ->
                        Text(
                            text = audioErrorToText(err),
                            style = MaterialTheme.typography.bodySmall,
                            color = WarmAmber
                        )
                    }

                    // Tactile Transport Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        when (recorderState.status) {
                            RecorderStatus.IDLE -> {
                                Button(
                                    onClick = {
                                        if (hasMicPermission) {
                                            onStart()
                                        } else {
                                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = SunsetOrange,
                                        contentColor = PureWhite
                                    ),
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier
                                        .size(76.dp)
                                        .testTag("recorder_start_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Mic,
                                        contentDescription = stringResource(R.string.recorder_start),
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }

                            RecorderStatus.RECORDING -> {
                                Surface(
                                    onClick = onDiscard,
                                    shape = CircleShape,
                                    color = PureWhite.copy(alpha = 0.14f),
                                    modifier = Modifier
                                        .size(54.dp)
                                        .testTag("recorder_discard_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = stringResource(R.string.recorder_discard),
                                            tint = palette.darkCardText
                                        )
                                    }
                                }

                                Button(
                                    onClick = onPause,
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = WarmAmber,
                                        contentColor = DeepBrown
                                    ),
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier
                                        .size(74.dp)
                                        .testTag("recorder_pause_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Pause,
                                        contentDescription = stringResource(R.string.recorder_pause),
                                        modifier = Modifier.size(34.dp)
                                    )
                                }

                                Surface(
                                    onClick = onStopAndSave,
                                    shape = CircleShape,
                                    color = SunsetOrange,
                                    modifier = Modifier
                                        .size(54.dp)
                                        .testTag("recorder_stop_save_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Stop,
                                            contentDescription = stringResource(R.string.recorder_stop),
                                            tint = PureWhite
                                        )
                                    }
                                }
                            }

                            RecorderStatus.PAUSED -> {
                                Surface(
                                    onClick = onDiscard,
                                    shape = CircleShape,
                                    color = PureWhite.copy(alpha = 0.14f),
                                    modifier = Modifier
                                        .size(54.dp)
                                        .testTag("recorder_discard_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = stringResource(R.string.recorder_discard),
                                            tint = palette.darkCardText
                                        )
                                    }
                                }

                                Button(
                                    onClick = onResume,
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = SunsetOrange,
                                        contentColor = PureWhite
                                    ),
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier
                                        .size(74.dp)
                                        .testTag("recorder_resume_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Mic,
                                        contentDescription = stringResource(R.string.recorder_resume),
                                        modifier = Modifier.size(34.dp)
                                    )
                                }

                                Surface(
                                    onClick = onStopAndSave,
                                    shape = CircleShape,
                                    color = WarmAmber,
                                    modifier = Modifier
                                        .size(54.dp)
                                        .testTag("recorder_finish_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = stringResource(R.string.recorder_stop),
                                            tint = DeepBrown
                                        )
                                    }
                                }
                            }

                            RecorderStatus.SAVED -> {
                                Button(
                                    onClick = onResetNew,
                                    shape = RoundedCornerShape(50),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = PureWhite.copy(alpha = 0.16f),
                                        contentColor = palette.darkCardText
                                    ),
                                    modifier = Modifier.testTag("recorder_new_button")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.recorder_new))
                                }
                            }
                        }
                    }
                }
            }

            // Saved Recording Action Card: Preview & Direct Jump to Silence Editor
            val savedFile = recorderState.savedFile
            if (recorderState.status == RecorderStatus.SAVED && savedFile != null) {
                val savedUriStr = Uri.fromFile(savedFile).toString()
                val isPlayingSaved = playingUri == savedUriStr
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = palette.surface,
                    border = BorderStroke(1.dp, palette.divider),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = savedFile.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.primaryText
                        )
                        Text(
                            text = "${StorageHelper.formatDurationMs(recorderState.elapsedMs)} • WAV 48 kHz • ${StorageHelper.formatBytes(savedFile.length())}",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.mutedText
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onTogglePreviewSaved(savedUriStr) },
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("recorder_preview_saved")
                            ) {
                                Icon(
                                    imageVector = if (isPlayingSaved) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = null
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    stringResource(if (isPlayingSaved) R.string.pause else R.string.play)
                                )
                            }
                        }

                        Button(
                            onClick = onOpenSavedInEditor,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SunsetOrange,
                                contentColor = PureWhite
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("recorder_open_editor_button")
                        ) {
                            Icon(Icons.Rounded.ContentCut, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.recorder_open_editor),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }
        }
    }
}
