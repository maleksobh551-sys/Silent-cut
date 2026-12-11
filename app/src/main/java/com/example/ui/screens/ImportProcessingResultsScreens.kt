package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.dsp.OperationState
import com.example.core.dsp.ProcessingStage
import com.example.core.media.ExportedAudioResult
import com.example.core.media.StorageHelper
import com.example.ui.ImportDetailsState
import com.example.ui.ResultsUiState
import com.example.ui.components.SilentCutBrandLogo
import com.example.ui.components.audioErrorToText
import com.example.ui.theme.DeepBrown
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SilentCutThemeTokens
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.SunsetOrange
import com.example.ui.theme.WarmAmber
import java.util.Locale

@Composable
fun OnboardingScreen(
    onFinish: () -> Unit
) {
    val palette = SilentCutThemeTokens.colors
    var page by remember { mutableIntStateOf(0) }

    val pages = listOf(
        Triple(Icons.Rounded.ContentCut, R.string.onboarding_title_1, R.string.onboarding_desc_1),
        Triple(Icons.Rounded.GraphicEq, R.string.onboarding_title_2, R.string.onboarding_desc_2),
        Triple(Icons.Rounded.Mic, R.string.onboarding_title_3, R.string.onboarding_desc_3)
    )
    val (icon, titleRes, descRes) = pages[page]

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SilentCutBrandLogo(size = 40.dp, cornerRadius = 12.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.app_brand_caps),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = palette.primaryText
                    )
                }
                TextButton(
                    onClick = onFinish,
                    modifier = Modifier.testTag("onboarding_skip")
                ) {
                    Text(stringResource(R.string.onboarding_skip), color = palette.mutedText)
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.padding(horizontal = 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(116.dp)
                        .clip(RoundedCornerShape(32.dp))
                        .background(Brush.linearGradient(listOf(WarmAmber, SunsetOrange))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = DeepBrown,
                        modifier = Modifier.size(54.dp)
                    )
                }

                Text(
                    text = stringResource(titleRes),
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.primaryText,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(descRes),
                    style = MaterialTheme.typography.bodyLarge,
                    color = palette.mutedText,
                    textAlign = TextAlign.Center
                )

                Surface(
                    shape = RoundedCornerShape(50),
                    color = palette.peachTint
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = SunsetOrange,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.offline_badge),
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.primaryText
                        )
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pages.indices.forEach { idx ->
                        Box(
                            modifier = Modifier
                                .height(8.dp)
                                .width(if (idx == page) 26.dp else 8.dp)
                                .clip(CircleShape)
                                .background(if (idx == page) SunsetOrange else palette.divider)
                        )
                    }
                }

                Button(
                    onClick = {
                        if (page < pages.lastIndex) page++ else onFinish()
                    },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SunsetOrange,
                        contentColor = PureWhite
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("onboarding_primary_cta")
                ) {
                    Text(
                        text = stringResource(
                            if (page < pages.lastIndex) R.string.onboarding_next else R.string.onboarding_start
                        ),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}

@Composable
fun ImportDetailsScreen(
    importState: ImportDetailsState,
    playingUri: String?,
    onBack: () -> Unit,
    onReplaceFile: () -> Unit,
    onTogglePreview: (String) -> Unit,
    onConfirmAnalyze: () -> Unit
) {
    val palette = SilentCutThemeTokens.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("import_details_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = palette.primaryText
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.import_details_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.primaryText
                )
            }

            if (importState.isInspecting) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = SunsetOrange)
                }
            } else if (importState.info != null) {
                val info = importState.info
                val isPlaying = playingUri == info.uriString

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = palette.surface,
                    border = BorderStroke(1.dp, palette.divider),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = palette.peachTint,
                                modifier = Modifier.size(54.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.AudioFile,
                                        contentDescription = null,
                                        tint = SunsetOrange,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = info.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.primaryText
                                )
                                Spacer(Modifier.height(4.dp))
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = palette.peachTint
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = StatusSuccess,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = stringResource(R.string.duration_valid_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.primaryText
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = palette.divider)

                        MetadataRow(stringResource(R.string.file_format), info.formatLabel)
                        MetadataRow(
                            stringResource(R.string.file_duration),
                            StorageHelper.formatDurationMs(info.durationMs)
                        )
                        MetadataRow(
                            stringResource(R.string.file_size),
                            StorageHelper.formatBytes(info.sizeBytes)
                        )
                        MetadataRow(
                            stringResource(R.string.file_sample_rate),
                            "${info.sampleRate} Hz"
                        )
                        MetadataRow(
                            stringResource(R.string.file_channels),
                            stringResource(if (info.channelCount >= 2) R.string.stereo_label else R.string.mono_label)
                        )

                        Text(
                            text = stringResource(R.string.original_untouched_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.mutedText
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onTogglePreview(info.uriString) },
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("import_preview_button")
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = null
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(if (isPlaying) R.string.pause else R.string.preview_original))
                            }

                            OutlinedButton(
                                onClick = onReplaceFile,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("import_replace_button")
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.replace_file))
                            }
                        }

                        Button(
                            onClick = onConfirmAnalyze,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SunsetOrange,
                                contentColor = PureWhite
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("import_open_editor_cta")
                        ) {
                            Icon(Icons.Rounded.ContentCut, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.open_in_editor),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            } else if (importState.error != null) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = palette.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = audioErrorToText(importState.error),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.error
                        )
                        Button(
                            onClick = onReplaceFile,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = SunsetOrange, contentColor = PureWhite)
                        ) {
                            Text(stringResource(R.string.choose_file))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProcessingScreen(
    operationState: OperationState<ExportedAudioResult>,
    onCancel: () -> Unit,
    onDoneBack: () -> Unit
) {
    val palette = SilentCutThemeTokens.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = palette.surface,
            border = BorderStroke(1.dp, palette.divider),
            modifier = Modifier.widthIn(max = 420.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                SilentCutBrandLogo(size = 64.dp, cornerRadius = 18.dp)

                Text(
                    text = stringResource(R.string.processing_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.primaryText
                )

                when (operationState) {
                    is OperationState.Running -> {
                        val stageText = when (operationState.stage) {
                            ProcessingStage.VALIDATING -> stringResource(R.string.stage_validating)
                            ProcessingStage.DECODING -> stringResource(R.string.stage_decoding)
                            ProcessingStage.ANALYZING -> stringResource(R.string.stage_analyzing)
                            ProcessingStage.EXPORTING -> stringResource(R.string.stage_exporting)
                            ProcessingStage.VERIFYING -> stringResource(R.string.stage_verifying)
                        }
                        Text(
                            text = stageText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.mutedText,
                            textAlign = TextAlign.Center
                        )

                        val progress = operationState.progress
                        if (progress != null) {
                            LinearProgressIndicator(
                                progress = { progress },
                                color = SunsetOrange,
                                trackColor = palette.peachTint,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(50))
                            )
                            Text(
                                text = String.format(Locale.US, "%d%%", (progress * 100f).toInt()),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = SunsetOrange
                            )
                        } else {
                            LinearProgressIndicator(
                                color = SunsetOrange,
                                trackColor = palette.peachTint,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(50))
                            )
                        }

                        OutlinedButton(
                            onClick = onCancel,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("processing_cancel_button")
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.cancel_processing))
                        }
                    }

                    is OperationState.Failed -> {
                        Text(
                            text = audioErrorToText(operationState.error),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = onDoneBack,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = SunsetOrange, contentColor = PureWhite)
                        ) {
                            Text(stringResource(R.string.cd_back))
                        }
                    }

                    is OperationState.Cancelled -> {
                        Text(
                            text = stringResource(R.string.processing_cancelled),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.mutedText,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = onDoneBack,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = SunsetOrange, contentColor = PureWhite)
                        ) {
                            Text(stringResource(R.string.cd_back))
                        }
                    }

                    else -> {
                        CircularProgressIndicator(color = SunsetOrange)
                    }
                }
            }
        }
    }
}

@Composable
fun ResultsScreen(
    results: ResultsUiState,
    playingUri: String?,
    onBack: () -> Unit,
    onTogglePlayOutput: (String) -> Unit,
    onSaveToDevice: () -> Unit,
    onShare: () -> Unit,
    onReEdit: () -> Unit
) {
    val palette = SilentCutThemeTokens.colors
    val exported = results.exported ?: return
    val outUriStr = Uri.fromFile(exported.outputFile).toString()
    val isPlaying = playingUri == outUriStr
    val silenceRemovedMs = (results.originalDurationMs - exported.durationMs).coerceAtLeast(0L)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("results_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = palette.primaryText
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.results_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.primaryText
                )
            }

            // Success Hero Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(WarmAmber, SunsetOrange)))
                    .padding(20.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = PureWhite.copy(alpha = 0.9f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = null,
                                tint = StatusSuccess,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.results_verified_badge),
                                style = MaterialTheme.typography.labelMedium,
                                color = DeepBrown
                            )
                        }
                    }

                    Text(
                        text = exported.outputFile.name,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = DeepBrown
                    )

                    Text(
                        text = "${exported.format.name} • ${StorageHelper.formatDurationMs(exported.durationMs)} • ${StorageHelper.formatBytes(exported.fileSizeBytes)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = DeepBrown.copy(alpha = 0.85f)
                    )
                }
            }

            // Metrics Summary Card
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
                    MetadataRow(
                        stringResource(R.string.original_duration),
                        StorageHelper.formatDurationMs(results.originalDurationMs)
                    )
                    MetadataRow(
                        stringResource(R.string.final_duration),
                        StorageHelper.formatDurationMs(exported.durationMs)
                    )
                    MetadataRow(
                        stringResource(R.string.silence_removed_label),
                        StorageHelper.formatCompactSavedMs(silenceRemovedMs)
                    )
                    MetadataRow(
                        stringResource(R.string.segments_removed_label),
                        "${exported.segmentsCut}"
                    )
                    HorizontalDivider(color = palette.divider)
                    MetadataRow(
                        stringResource(R.string.original_size_label),
                        StorageHelper.formatBytes(results.originalSizeBytes)
                    )
                    MetadataRow(
                        stringResource(R.string.final_size_label),
                        StorageHelper.formatBytes(exported.fileSizeBytes)
                    )
                }
            }

            // Play Exported Output Button
            Button(
                onClick = { onTogglePlayOutput(outUriStr) },
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.darkCardBg,
                    contentColor = palette.darkCardText
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("results_play_button")
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = null
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(if (isPlaying) R.string.pause else R.string.play),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
            }

            // Save & Share Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onSaveToDevice,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SunsetOrange,
                        contentColor = PureWhite
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("results_save_button")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.save_copy))
                }

                OutlinedButton(
                    onClick = onShare,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("results_share_button")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.share_audio))
                }
            }

            OutlinedButton(
                onClick = onReEdit,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("results_reedit_button")
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.reprocess_audio))
            }
        }
    }
}

@Composable
private fun MetadataRow(label: String, value: String) {
    val palette = SilentCutThemeTokens.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.mutedText
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold
            ),
            color = palette.primaryText
        )
    }
}
