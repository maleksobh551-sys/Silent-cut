package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.media.StorageHelper
import com.example.data.AudioProjectEntity
import com.example.data.ProjectSourceType
import com.example.ui.components.SilentCutBrandLogo
import com.example.ui.theme.DeepBrown
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SilentCutThemeTokens
import com.example.ui.theme.SunsetOrange
import com.example.ui.theme.WarmAmber
import java.io.File
import java.util.Calendar

@Composable
fun HomeScreen(
    recentProjects: List<AudioProjectEntity>,
    totalSilenceRemovedMs: Long,
    totalTracksCleaned: Int,
    recycleBinCount: Int,
    recoverableRecording: File?,
    onImportClick: () -> Unit,
    onRecordClick: () -> Unit,
    onOpenProject: (AudioProjectEntity) -> Unit,
    onViewAllLibrary: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenBatch: () -> Unit,
    onOpenRecycleBin: () -> Unit,
    onOpenSettings: () -> Unit,
    onRecoverRecording: () -> Unit,
    onDiscardRecovery: () -> Unit
) {
    val palette = SilentCutThemeTokens.colors
    val greetingRes = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> R.string.greeting_morning
            in 12..17 -> R.string.greeting_afternoon
            else -> R.string.greeting_evening
        }
    }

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
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Brand Bar (Matches PDF Page 2 Left)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SilentCutBrandLogo(size = 46.dp, cornerRadius = 14.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.app_brand_caps),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.6.sp
                                ),
                                color = palette.primaryText
                            )
                            Text(
                                text = stringResource(greetingRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.mutedText
                            )
                        }
                    }

                    Surface(
                        onClick = onOpenSettings,
                        shape = CircleShape,
                        color = palette.surface,
                        border = BorderStroke(1.dp, palette.divider),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("home_settings_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = stringResource(R.string.cd_open_settings),
                                tint = palette.primaryText,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            // Hero Headline & Subtitle (Matches PDF Page 2 Left)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.tagline),
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 28.sp,
                            lineHeight = 34.sp
                        ),
                        color = palette.primaryText
                    )
                    Text(
                        text = stringResource(R.string.tagline_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.mutedText
                    )
                }
            }

            // Crash-Recovered Recording Banner (shown only if real .part exists)
            if (recoverableRecording != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = palette.surface,
                        border = BorderStroke(1.5.dp, SunsetOrange)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Restore,
                                    contentDescription = null,
                                    tint = SunsetOrange
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.recover_recording_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.primaryText
                                )
                            }
                            Text(
                                text = stringResource(R.string.recover_recording_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.mutedText
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = onRecoverRecording,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = SunsetOrange,
                                        contentColor = DeepBrown
                                    ),
                                    modifier = Modifier.testTag("recover_recording_button")
                                ) {
                                    Text(stringResource(R.string.recover_action))
                                }
                                OutlinedButton(
                                    onClick = onDiscardRecovery,
                                    modifier = Modifier.testTag("discard_recovery_button")
                                ) {
                                    Text(stringResource(R.string.discard_action))
                                }
                            }
                        }
                    }
                }
            }

            // Hero Sunset Orange Gradient Card: Import Audio File (Exact PDF Page 2 Clone)
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            brush = Brush.linearGradient(
                                colors = listOf(WarmAmber, SunsetOrange)
                            )
                        )
                        .clickable { onImportClick() }
                        .padding(18.dp)
                        .testTag("home_import_card")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.quick_workflow),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = DeepBrown.copy(alpha = 0.85f)
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = stringResource(R.string.import_audio_file),
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = DeepBrown
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = stringResource(R.string.import_formats_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DeepBrown.copy(alpha = 0.8f)
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = PureWhite,
                                modifier = Modifier.size(46.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        tint = DeepBrown,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }

                        // Inner white waveform preview pill ("Auto-trim ready")
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = PureWhite.copy(alpha = 0.92f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                DecorativeWaveformStrip(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(22.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = stringResource(R.string.auto_trim_ready),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = DeepBrown
                                )
                            }
                        }

                        // Bottom action bar inside gradient card
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Bolt,
                                    contentDescription = null,
                                    tint = DeepBrown,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.instant_silence_scan),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = DeepBrown
                                )
                            }

                            Button(
                                onClick = onImportClick,
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = DeepBrown,
                                    contentColor = PureWhite
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                modifier = Modifier.testTag("choose_file_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FolderOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.choose_file),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }

            // Dark Deep Brown Card: Record New Audio (Exact PDF Page 2 Clone)
            item {
                Surface(
                    onClick = onRecordClick,
                    shape = RoundedCornerShape(22.dp),
                    color = palette.darkCardBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_record_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.record_new_audio),
                                style = MaterialTheme.typography.titleLarge,
                                color = palette.darkCardText
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = stringResource(R.string.record_specs_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.darkCardSubtext
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Surface(
                            shape = CircleShape,
                            color = WarmAmber,
                            modifier = Modifier.size(50.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Mic,
                                    contentDescription = stringResource(R.string.record_new_audio),
                                    tint = DeepBrown,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 2-Column Stats Row: Silence Saved + Tracks Cleaned (Exact PDF Page 2 Clone)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatCard(
                        title = stringResource(R.string.silence_saved),
                        value = StorageHelper.formatCompactSavedMs(totalSilenceRemovedMs),
                        icon = Icons.Rounded.ContentCut,
                        iconTint = SunsetOrange,
                        onClick = onOpenHistory,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stat_silence_saved")
                    )
                    StatCard(
                        title = stringResource(R.string.tracks_cleaned),
                        value = stringResource(R.string.files_count_fmt, totalTracksCleaned),
                        icon = Icons.Rounded.AutoAwesome,
                        iconTint = WarmAmber,
                        onClick = onOpenHistory,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stat_tracks_cleaned")
                    )
                }
            }

            // Quick Tool Shortcuts: Batch Processing, History, Recycle Bin
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickActionPill(
                        label = stringResource(R.string.batch_processing),
                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                        onClick = onOpenBatch,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_batch_button")
                    )
                    QuickActionPill(
                        label = stringResource(R.string.history_stats),
                        icon = Icons.Rounded.History,
                        onClick = onOpenHistory,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_history_button")
                    )
                    QuickActionPill(
                        label = if (recycleBinCount > 0) {
                            "${stringResource(R.string.recycle_bin)} ($recycleBinCount)"
                        } else {
                            stringResource(R.string.recycle_bin)
                        },
                        icon = Icons.Rounded.DeleteOutline,
                        onClick = onOpenRecycleBin,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_bin_button")
                    )
                }
            }

            // Recent Projects Header (Matches PDF Page 2 Left)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.recent_projects),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = palette.primaryText
                    )
                    Text(
                        text = stringResource(R.string.view_all),
                        style = MaterialTheme.typography.labelLarge,
                        color = SunsetOrange,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onViewAllLibrary() }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .testTag("home_view_all_button")
                    )
                }
            }

            // Recent Projects List or Real Empty State
            if (recentProjects.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = palette.surface,
                        border = BorderStroke(1.dp, palette.divider),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = palette.peachTint,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.LibraryMusic,
                                        contentDescription = null,
                                        tint = palette.primaryText
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.no_recent_projects),
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.primaryText
                            )
                            Text(
                                text = stringResource(R.string.no_recent_projects_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.mutedText
                            )
                        }
                    }
                }
            } else {
                items(recentProjects.take(5), key = { it.id }) { project ->
                    RecentProjectCard(
                        project = project,
                        onClick = { onOpenProject(project) }
                    )
                }
            }
        }
    }
}

@Composable
private fun StatCard(
    title: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = SilentCutThemeTokens.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, palette.divider),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.ExtraBold
                ),
                color = palette.primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = SilentCutThemeTokens.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = palette.peachTint,
        border = BorderStroke(1.dp, palette.divider),
        modifier = modifier.height(48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.primaryText,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = palette.primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RecentProjectCard(
    project: AudioProjectEntity,
    onClick: () -> Unit
) {
    val palette = SilentCutThemeTokens.colors
    val icon = when (project.parsedSourceType) {
        ProjectSourceType.RECORDING -> Icons.Rounded.Mic
        else -> Icons.Rounded.GraphicEq
    }
    val durStr = StorageHelper.formatDurationMs(project.durationMs)
    val subtitle = if (project.trimmedPreviewMs > 0L) {
        "$durStr • ${stringResource(R.string.trimmed_approx_fmt, StorageHelper.formatCompactSavedMs(project.trimmedPreviewMs))}"
    } else {
        "$durStr • ${project.formatLabel}"
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, palette.divider),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("project_card_${project.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = palette.peachTint,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = palette.primaryText,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = project.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = palette.mutedText
            )
        }
    }
}

@Composable
private fun DecorativeWaveformStrip(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val pattern = floatArrayOf(
            0.25f, 0.55f, 0.90f, 0.65f, 0.30f, 0.12f,
            0.20f, 0.70f, 1.0f, 0.72f, 0.35f, 0.10f,
            0.40f, 0.85f, 0.95f, 0.60f, 0.25f
        )
        val count = pattern.size
        val step = size.width / count.toFloat()
        val cy = size.height / 2f
        for (i in 0 until count) {
            val half = (size.height * 0.45f) * pattern[i]
            val x = i * step + step / 2f
            drawLine(
                color = DeepBrown,
                start = Offset(x, cy - half),
                end = Offset(x, cy + half),
                strokeWidth = 3f,
                cap = StrokeCap.Round
            )
        }
    }
}
