package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.dsp.AnalysisConfig
import com.example.core.dsp.AudioPreset
import com.example.core.dsp.ExportFormat
import com.example.core.dsp.FrameRange
import com.example.core.media.PlaybackMode
import com.example.core.media.PlaybackState
import com.example.core.media.StorageHelper
import com.example.ui.EditorUiState
import com.example.ui.components.InteractiveWaveformCanvas
import com.example.ui.components.SilentCutBrandLogo
import com.example.ui.theme.DeepBrown
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SilentCutThemeTokens
import com.example.ui.theme.SunsetOrange
import com.example.ui.theme.WarmAmber
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun EditorScreen(
    editorState: EditorUiState,
    playbackState: PlaybackState,
    onImportClick: () -> Unit,
    onRecordClick: () -> Unit,
    onSeekFrame: (Long) -> Unit,
    onSeekBySeconds: (Int) -> Unit,
    onSelectRange: (FrameRange?) -> Unit,
    onTogglePlayOriginal: () -> Unit,
    onTogglePreviewCut: () -> Unit,
    onAuditionRange: (FrameRange) -> Unit,
    onMarkKeep: () -> Unit,
    onMarkCut: () -> Unit,
    onToggleAutoSegment: (FrameRange, Boolean) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onZoomChange: (Float) -> Unit,
    onScrollChange: (Float) -> Unit,
    onUpdateConfig: ((AnalysisConfig) -> AnalysisConfig) -> Unit,
    onApplyPreset: (AudioPreset) -> Unit,
    onSetAdvancedMode: (Boolean) -> Unit,
    onSetExportFormat: (ExportFormat) -> Unit,
    onRemoveSilenceExport: () -> Unit
) {
    val palette = SilentCutThemeTokens.colors
    val project = editorState.project
    val session = editorState.session
    val plan = editorState.cutPlan

    if (project == null || session == null || plan == null) {
        EmptyEditorState(
            onImportClick = onImportClick,
            onRecordClick = onRecordClick
        )
        return
    }

    val sr = session.index.sampleRate.coerceAtLeast(1)
    val keepMs = (plan.keptFrames * 1000L) / sr.toLong()
    val silenceMs = (plan.removedFrames * 1000L) / sr.toLong()
    var showOverflow by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Track Header Bar (Exact PDF Page 2 Right Clone)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        SilentCutBrandLogo(size = 44.dp, cornerRadius = 13.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = project.displayName,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = palette.primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${project.formatLabel} • ${StorageHelper.formatDurationMs(session.index.durationMs)} • ${sr / 1000} kHz",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.mutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Box {
                        Surface(
                            onClick = { showOverflow = true },
                            shape = CircleShape,
                            color = palette.surface,
                            border = BorderStroke(1.dp, palette.divider),
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("editor_overflow_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreHoriz,
                                    contentDescription = stringResource(R.string.cd_more_options),
                                    tint = palette.primaryText
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showOverflow,
                            onDismissRequest = { showOverflow = false }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (editorState.isAdvancedMode) stringResource(R.string.mode_auto)
                                        else stringResource(R.string.mode_advanced)
                                    )
                                },
                                onClick = {
                                    showOverflow = false
                                    onSetAdvancedMode(!editorState.isAdvancedMode)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.replace_file)) },
                                onClick = {
                                    showOverflow = false
                                    onImportClick()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_clear_selection)) },
                                onClick = {
                                    showOverflow = false
                                    onSelectRange(null)
                                }
                            )
                        }
                    }
                }
            }

            // Legend Pill Row (Exact PDF Page 2 Right Clone + Accessible Icons)
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = palette.peachTint.copy(alpha = if (palette.isDark) 0.55f else 0.5f),
                    border = BorderStroke(1.dp, palette.divider),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LegendItem(
                            dotColor = SunsetOrange,
                            icon = Icons.Rounded.CheckCircle,
                            label = stringResource(R.string.legend_keep, StorageHelper.formatDurationMs(keepMs))
                        )
                        LegendItem(
                            dotColor = palette.waveformCutLabel,
                            icon = Icons.Rounded.ContentCut,
                            label = stringResource(R.string.legend_silence, StorageHelper.formatDurationMs(silenceMs))
                        )
                        LegendItem(
                            dotColor = WarmAmber,
                            icon = Icons.Rounded.SelectAll,
                            label = stringResource(R.string.legend_selected)
                        )
                    }
                }
            }

            // Interactive Waveform Canvas + Zoom/Scroll Controls
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    InteractiveWaveformCanvas(
                        index = session.index,
                        cutPlan = plan,
                        currentFrame = playbackState.currentFrame,
                        selectedRange = editorState.selectedRange,
                        zoomLevel = editorState.zoomLevel,
                        scrollFraction = editorState.scrollFraction,
                        onSeekFrame = onSeekFrame,
                        onSelectRange = onSelectRange
                    )

                    // Zoom & Scroll bar row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onZoomChange((editorState.zoomLevel / 2f).coerceAtLeast(1f)) },
                                enabled = editorState.zoomLevel > 1f,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("editor_zoom_out")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ZoomOut,
                                    contentDescription = stringResource(R.string.zoom_out),
                                    tint = palette.primaryText
                                )
                            }
                            Text(
                                text = String.format(Locale.US, "%.0fx", editorState.zoomLevel),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFamily
                                ),
                                color = palette.mutedText
                            )
                            IconButton(
                                onClick = { onZoomChange((editorState.zoomLevel * 2f).coerceAtMost(32f)) },
                                enabled = editorState.zoomLevel < 32f,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("editor_zoom_in")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ZoomIn,
                                    contentDescription = stringResource(R.string.zoom_in),
                                    tint = palette.primaryText
                                )
                            }
                        }

                        if (editorState.zoomLevel > 1f) {
                            Slider(
                                value = editorState.scrollFraction,
                                onValueChange = onScrollChange,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 8.dp),
                                colors = SliderDefaults.colors(
                                    thumbColor = SunsetOrange,
                                    activeTrackColor = SunsetOrange,
                                    inactiveTrackColor = palette.divider
                                )
                            )
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }

                        // Undo / Redo buttons
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onUndo,
                                enabled = editorState.editHistory.canUndo,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("editor_undo")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                                    contentDescription = stringResource(R.string.action_undo),
                                    tint = if (editorState.editHistory.canUndo) palette.primaryText else palette.mutedText.copy(alpha = 0.4f)
                                )
                            }
                            IconButton(
                                onClick = onRedo,
                                enabled = editorState.editHistory.canRedo,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("editor_redo")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Redo,
                                    contentDescription = stringResource(R.string.action_redo),
                                    tint = if (editorState.editHistory.canRedo) palette.primaryText else palette.mutedText.copy(alpha = 0.4f)
                                )
                            }
                        }
                    }
                }
            }

            // Playback Timecode & Controls Row (Exact PDF Page 2 Right Clone)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${StorageHelper.formatDurationMs(playbackState.currentMs)} / ${StorageHelper.formatDurationMs(session.index.durationMs)}",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = palette.primaryText
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            onClick = { onSeekBySeconds(-5) },
                            shape = CircleShape,
                            color = palette.surface,
                            border = BorderStroke(1.dp, palette.divider),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("editor_rewind_5s")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Replay5,
                                    contentDescription = stringResource(R.string.rewind_5s),
                                    tint = palette.primaryText
                                )
                            }
                        }

                        Surface(
                            onClick = onTogglePlayOriginal,
                            shape = CircleShape,
                            color = SunsetOrange,
                            modifier = Modifier
                                .size(54.dp)
                                .testTag("editor_play_pause")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (playbackState.isPlaying && playbackState.mode == PlaybackMode.ORIGINAL) {
                                        Icons.Rounded.Pause
                                    } else {
                                        Icons.Rounded.PlayArrow
                                    },
                                    contentDescription = stringResource(
                                        if (playbackState.isPlaying) R.string.pause else R.string.play
                                    ),
                                    tint = PureWhite,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }

                        Surface(
                            onClick = { onSeekBySeconds(5) },
                            shape = CircleShape,
                            color = palette.surface,
                            border = BorderStroke(1.dp, palette.divider),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("editor_forward_5s")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Forward5,
                                    contentDescription = stringResource(R.string.forward_5s),
                                    tint = palette.primaryText
                                )
                            }
                        }
                    }
                }
            }

            // 3 Action Pills: Keep / Cut / Preview Cut (Exact PDF Page 2 Right Clone)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    EditorActionPill(
                        label = stringResource(R.string.action_keep),
                        icon = Icons.Rounded.CheckCircle,
                        iconTint = SunsetOrange,
                        highlighted = editorState.selectedRange != null,
                        onClick = onMarkKeep,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("editor_action_keep")
                    )
                    EditorActionPill(
                        label = stringResource(R.string.action_cut),
                        icon = Icons.Rounded.ContentCut,
                        iconTint = palette.primaryText,
                        highlighted = editorState.selectedRange != null,
                        onClick = onMarkCut,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("editor_action_cut")
                    )
                    EditorActionPill(
                        label = stringResource(R.string.action_preview_cut),
                        icon = if (playbackState.isPlaying && playbackState.mode == PlaybackMode.PREVIEW_CUT) {
                            Icons.Rounded.Pause
                        } else {
                            Icons.Rounded.Replay
                        },
                        iconTint = SunsetOrange,
                        highlighted = playbackState.isPlaying && playbackState.mode == PlaybackMode.PREVIEW_CUT,
                        onClick = onTogglePreviewCut,
                        modifier = Modifier
                            .weight(1.15f)
                            .testTag("editor_action_preview_cut")
                    )
                }
            }

            // Automatic Detection & Sliders Card (Exact PDF Page 2 Right Clone)
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = palette.surface,
                    border = BorderStroke(1.dp, palette.divider),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Header + Auto Detection Switch
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.auto_detection),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = palette.primaryText
                                )
                                Text(
                                    text = stringResource(R.string.segments_found_fmt, plan.finalCuts.size),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.mutedText
                                )
                            }
                            Switch(
                                checked = editorState.config.autoDetectEnabled,
                                onCheckedChange = { enabled ->
                                    onUpdateConfig { it.copy(autoDetectEnabled = enabled) }
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = PureWhite,
                                    checkedTrackColor = SunsetOrange,
                                    uncheckedThumbColor = palette.mutedText,
                                    uncheckedTrackColor = palette.peachTint
                                ),
                                modifier = Modifier.testTag("editor_auto_detect_switch")
                            )
                        }

                        // Auto / Advanced Mode Toggle Pills
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = !editorState.isAdvancedMode,
                                onClick = { onSetAdvancedMode(false) },
                                label = { Text(stringResource(R.string.mode_auto)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SunsetOrange,
                                    selectedLabelColor = DeepBrown
                                ),
                                modifier = Modifier.testTag("editor_mode_auto")
                            )
                            FilterChip(
                                selected = editorState.isAdvancedMode,
                                onClick = { onSetAdvancedMode(true) },
                                label = { Text(stringResource(R.string.mode_advanced)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SunsetOrange,
                                    selectedLabelColor = DeepBrown
                                ),
                                modifier = Modifier.testTag("editor_mode_advanced")
                            )
                        }

                        // Preset Chips Row
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AudioPreset.entries.forEach { preset ->
                                    val selected = editorState.selectedPreset == preset
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onApplyPreset(preset) },
                                        label = { Text(presetDisplayName(preset)) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = palette.peachTint,
                                            selectedLabelColor = palette.primaryText
                                        ),
                                        modifier = Modifier.testTag("preset_${preset.name.lowercase()}")
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.presets_disclaimer),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.mutedText
                            )
                        }

                        // 1. Silence Threshold Slider (-60 dB to -10 dB)
                        LabeledSunsetSlider(
                            label = stringResource(R.string.silence_threshold),
                            valueBadge = "${editorState.config.thresholdDb.roundToInt()} dB",
                            value = editorState.config.thresholdDb,
                            valueRange = -60f..-10f,
                            enabled = editorState.config.autoDetectEnabled,
                            onValueChange = { v ->
                                onUpdateConfig { it.copy(thresholdDb = v.roundToInt().toFloat()) }
                            },
                            testTag = "slider_threshold"
                        )

                        // 2. Minimum Silence Duration Slider (0.2 s to 2.0 s)
                        LabeledSunsetSlider(
                            label = stringResource(R.string.min_silence_duration),
                            valueBadge = String.format(Locale.US, "%.1f s", editorState.config.minSilenceSec),
                            value = editorState.config.minSilenceSec,
                            valueRange = 0.2f..2.0f,
                            enabled = editorState.config.autoDetectEnabled,
                            onValueChange = { v ->
                                val snapped = (v * 10f).roundToInt() / 10f
                                onUpdateConfig { it.copy(minSilenceSec = snapped) }
                            },
                            testTag = "slider_min_silence"
                        )

                        // 3. Audio Padding Slider (0 ms to 500 ms)
                        LabeledSunsetSlider(
                            label = stringResource(R.string.audio_padding),
                            valueBadge = "${editorState.config.paddingMs} ms",
                            value = editorState.config.paddingMs.toFloat(),
                            valueRange = 0f..500f,
                            enabled = editorState.config.autoDetectEnabled,
                            onValueChange = { v ->
                                val snapped = ((v / 10f).roundToInt() * 10).coerceIn(0, 500)
                                onUpdateConfig { it.copy(paddingMs = snapped) }
                            },
                            testTag = "slider_padding"
                        )

                        // Advanced Mode Controls: Hysteresis + Export Format + Detected Segments Auditioning
                        if (editorState.isAdvancedMode) {
                            HorizontalDivider(color = palette.divider)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.hysteresis_label),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = palette.primaryText
                                    )
                                    Text(
                                        text = stringResource(R.string.hysteresis_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.mutedText
                                    )
                                }
                                Switch(
                                    checked = editorState.config.hysteresisEnabled,
                                    onCheckedChange = { h ->
                                        onUpdateConfig { it.copy(hysteresisEnabled = h) }
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = PureWhite,
                                        checkedTrackColor = SunsetOrange
                                    ),
                                    modifier = Modifier.testTag("switch_hysteresis")
                                )
                            }

                            // Export Format Selector (WAV / M4A with hardware support check D09)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = stringResource(R.string.export_format),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.primaryText
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = editorState.exportFormat == ExportFormat.WAV,
                                        onClick = { onSetExportFormat(ExportFormat.WAV) },
                                        label = { Text(stringResource(R.string.format_wav)) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = SunsetOrange,
                                            selectedLabelColor = DeepBrown
                                        ),
                                        modifier = Modifier.testTag("format_wav_chip")
                                    )
                                    FilterChip(
                                        selected = editorState.exportFormat == ExportFormat.M4A,
                                        enabled = editorState.aacSupported,
                                        onClick = { onSetExportFormat(ExportFormat.M4A) },
                                        label = { Text(stringResource(R.string.format_m4a)) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = SunsetOrange,
                                            selectedLabelColor = DeepBrown
                                        ),
                                        modifier = Modifier.testTag("format_m4a_chip")
                                    )
                                }
                                if (!editorState.aacSupported) {
                                    Text(
                                        text = stringResource(R.string.format_m4a_unavailable),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.mutedText
                                    )
                                }
                            }

                            // Detected Silence Segments list (Preview & Keep/Cut override per segment)
                            if (plan.autoCuts.isNotEmpty()) {
                                HorizontalDivider(color = palette.divider)
                                Text(
                                    text = stringResource(R.string.detected_segments_list),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.primaryText
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    plan.autoCuts.take(15).forEach { seg ->
                                        val isCurrentlyCut = plan.finalCuts.any { it.overlaps(seg) }
                                        val startMs = (seg.start * 1000L) / sr.toLong()
                                        val endMs = (seg.end * 1000L) / sr.toLong()
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = palette.peachTint.copy(alpha = 0.45f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "${StorageHelper.formatDurationMs(startMs)} – ${StorageHelper.formatDurationMs(endMs)}",
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        fontFamily = JetBrainsMonoFamily
                                                    ),
                                                    color = palette.primaryText
                                                )
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    IconButton(
                                                        onClick = { onAuditionRange(seg) },
                                                        modifier = Modifier.size(40.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                                            contentDescription = stringResource(R.string.listen_segment),
                                                            tint = SunsetOrange,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                    OutlinedButton(
                                                        onClick = { onToggleAutoSegment(seg, isCurrentlyCut) },
                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                        shape = RoundedCornerShape(50)
                                                    ) {
                                                        Text(
                                                            text = stringResource(
                                                                if (isCurrentlyCut) R.string.toggle_keep_segment
                                                                else R.string.toggle_cut_segment
                                                            ),
                                                            style = MaterialTheme.typography.labelSmall
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Nothing-to-export warning (D06)
                        if (plan.isNothingToExport) {
                            Text(
                                text = stringResource(R.string.nothing_to_export_msg),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        // Full-Width Sunset Orange Pill CTA Button (Exact PDF Page 2 Right Clone!)
                        Button(
                            onClick = onRemoveSilenceExport,
                            enabled = !plan.isNothingToExport,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SunsetOrange,
                                contentColor = PureWhite,
                                disabledContainerColor = palette.divider,
                                disabledContentColor = palette.mutedText
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("editor_remove_silence_cta")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCut,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (silenceMs > 0L) {
                                    stringResource(
                                        R.string.remove_silence_cta,
                                        StorageHelper.formatCompactSavedMs(silenceMs)
                                    )
                                } else {
                                    stringResource(R.string.export_clean_cta)
                                },
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendItem(
    dotColor: Color,
    icon: ImageVector,
    label: String
) {
    val palette = SilentCutThemeTokens.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = dotColor,
            modifier = Modifier.size(13.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = palette.primaryText,
            maxLines = 1
        )
    }
}

@Composable
private fun EditorActionPill(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = SilentCutThemeTokens.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (highlighted) palette.peachTint else palette.surface,
        border = BorderStroke(
            width = if (highlighted) 1.5.dp else 1.dp,
            color = if (highlighted) SunsetOrange else palette.divider
        ),
        modifier = modifier.height(48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = palette.primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LabeledSunsetSlider(
    label: String,
    valueBadge: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    testTag: String
) {
    val palette = SilentCutThemeTokens.colors
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = if (enabled) palette.primaryText else palette.mutedText
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = palette.peachTint
            ) {
                Text(
                    text = valueBadge,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = palette.primaryText,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = SunsetOrange,
                activeTrackColor = SunsetOrange,
                inactiveTrackColor = palette.peachTint
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        )
    }
}

@Composable
private fun EmptyEditorState(
    onImportClick: () -> Unit,
    onRecordClick: () -> Unit
) {
    val palette = SilentCutThemeTokens.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.divider),
            modifier = Modifier.widthIn(max = 420.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = palette.peachTint,
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = SunsetOrange,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.editor_empty_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.primaryText
                )
                Text(
                    text = stringResource(R.string.editor_empty_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.mutedText
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onImportClick,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SunsetOrange,
                        contentColor = PureWhite
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("empty_editor_import")
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.choose_file))
                }
                OutlinedButton(
                    onClick = onRecordClick,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("empty_editor_record")
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.record_new_audio))
                }
            }
        }
    }
}

@Composable
fun presetDisplayName(preset: AudioPreset): String {
    return when (preset) {
        AudioPreset.VOICE_NOTE -> stringResource(R.string.preset_voice_note)
        AudioPreset.LECTURE -> stringResource(R.string.preset_lecture)
        AudioPreset.PODCAST -> stringResource(R.string.preset_podcast)
        AudioPreset.INTERVIEW -> stringResource(R.string.preset_interview)
        AudioPreset.PERSONAL -> stringResource(R.string.preset_personal)
    }
}
