package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.dsp.AudioPreset
import com.example.core.dsp.ExportFormat
import com.example.core.media.StorageHelper
import com.example.data.AudioProjectEntity
import com.example.data.HistoryStatus
import com.example.data.ProcessingHistoryEntity
import com.example.data.ProjectSourceType
import com.example.ui.BatchItemStatus
import com.example.ui.BatchUiState
import com.example.ui.components.audioErrorToText
import com.example.ui.theme.DeepBrown
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SilentCutThemeTokens
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.SunsetOrange
import java.io.File
import java.text.DateFormat
import java.util.Date

private enum class LibraryFilter { ALL, RECORDINGS, PROCESSED, IMPORTED }
private enum class LibrarySort { NEWEST, NAME, DURATION }

@Composable
fun LibraryScreen(
    projects: List<AudioProjectEntity>,
    recycleBinCount: Int,
    playingUri: String?,
    onOpenInEditor: (AudioProjectEntity) -> Unit,
    onTogglePlay: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onShare: (File, String) -> Unit,
    onMoveToBin: (String) -> Unit,
    onOpenRecycleBin: () -> Unit,
    onOpenBatch: () -> Unit
) {
    val palette = SilentCutThemeTokens.colors
    var searchQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(LibraryFilter.ALL) }
    var sort by remember { mutableStateOf(LibrarySort.NEWEST) }
    var renamingProject by remember { mutableStateOf<AudioProjectEntity?>(null) }
    var renameText by remember { mutableStateOf("") }

    val filtered = remember(projects, searchQuery, filter, sort) {
        val base = projects.filter { proj ->
            val matchFilter = when (filter) {
                LibraryFilter.ALL -> true
                LibraryFilter.RECORDINGS -> proj.parsedSourceType == ProjectSourceType.RECORDING
                LibraryFilter.PROCESSED -> proj.parsedSourceType == ProjectSourceType.PROCESSED
                LibraryFilter.IMPORTED -> proj.parsedSourceType == ProjectSourceType.IMPORTED
            }
            val matchQuery = searchQuery.isBlank() ||
                proj.displayName.contains(searchQuery, ignoreCase = true) ||
                proj.formatLabel.contains(searchQuery, ignoreCase = true)
            matchFilter && matchQuery
        }
        when (sort) {
            LibrarySort.NEWEST -> base.sortedByDescending { it.updatedAt }
            LibrarySort.NAME -> base.sortedBy { it.displayName.lowercase() }
            LibrarySort.DURATION -> base.sortedByDescending { it.durationMs }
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
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.library_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = palette.primaryText
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            onClick = onOpenBatch,
                            shape = RoundedCornerShape(14.dp),
                            color = palette.peachTint,
                            modifier = Modifier
                                .height(42.dp)
                                .testTag("library_batch_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, tint = palette.primaryText, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.batch_processing), style = MaterialTheme.typography.labelSmall, color = palette.primaryText)
                            }
                        }
                        Surface(
                            onClick = onOpenRecycleBin,
                            shape = RoundedCornerShape(14.dp),
                            color = palette.surface,
                            border = BorderStroke(1.dp, palette.divider),
                            modifier = Modifier
                                .height(42.dp)
                                .testTag("library_bin_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.recycle_bin), tint = palette.primaryText, modifier = Modifier.size(18.dp))
                                if (recycleBinCount > 0) {
                                    Spacer(Modifier.width(4.dp))
                                    Text("$recycleBinCount", style = MaterialTheme.typography.labelSmall, color = SunsetOrange, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.search_library)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("library_search_field")
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        LibraryFilter.ALL to R.string.filter_all,
                        LibraryFilter.RECORDINGS to R.string.filter_recordings,
                        LibraryFilter.PROCESSED to R.string.filter_processed,
                        LibraryFilter.IMPORTED to R.string.filter_imported
                    ).forEach { (f, res) ->
                        FilterChip(
                            selected = filter == f,
                            onClick = { filter = f },
                            label = { Text(stringResource(res)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SunsetOrange,
                                selectedLabelColor = DeepBrown
                            )
                        )
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        LibrarySort.NEWEST to R.string.sort_newest,
                        LibrarySort.NAME to R.string.sort_name,
                        LibrarySort.DURATION to R.string.sort_duration
                    ).forEach { (s, res) ->
                        FilterChip(
                            selected = sort == s,
                            onClick = { sort = s },
                            label = { Text(stringResource(res)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = palette.peachTint,
                                selectedLabelColor = palette.primaryText
                            )
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = palette.surface,
                        border = BorderStroke(1.dp, palette.divider),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.library_empty),
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.primaryText
                            )
                            Text(
                                text = stringResource(R.string.library_empty_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.mutedText
                            )
                        }
                    }
                }
            } else {
                items(filtered, key = { it.id }) { proj ->
                    val isPlaying = playingUri == proj.sourceUri
                    val fileForShare = remember(proj.sourceUri, proj.isAppOwnedFile) {
                        if (proj.isAppOwnedFile) {
                            val u = Uri.parse(proj.sourceUri)
                            if (u.scheme == "file" && u.path != null) File(u.path!!) else null
                        } else null
                    }

                    Surface(
                        onClick = { onOpenInEditor(proj) },
                        shape = RoundedCornerShape(20.dp),
                        color = palette.surface,
                        border = BorderStroke(1.dp, palette.divider),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = CircleShape,
                                    color = palette.peachTint,
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (proj.parsedSourceType == ProjectSourceType.RECORDING) {
                                                Icons.Rounded.Mic
                                            } else Icons.Rounded.GraphicEq,
                                            contentDescription = null,
                                            tint = palette.primaryText
                                        )
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = proj.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = palette.primaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${proj.formatLabel} • ${StorageHelper.formatDurationMs(proj.durationMs)} • ${StorageHelper.formatBytes(proj.fileSizeBytes)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.mutedText
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                IconButton(
                                    onClick = { onTogglePlay(proj.sourceUri) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = stringResource(if (isPlaying) R.string.pause else R.string.play),
                                        tint = SunsetOrange
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        renamingProject = proj
                                        renameText = proj.displayName
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DriveFileRenameOutline,
                                        contentDescription = stringResource(R.string.rename),
                                        tint = palette.primaryText
                                    )
                                }
                                if (fileForShare != null && fileForShare.exists()) {
                                    IconButton(
                                        onClick = { onShare(fileForShare, proj.mimeType) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Share,
                                            contentDescription = stringResource(R.string.share_audio),
                                            tint = palette.primaryText
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onMoveToBin(proj.id) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(R.string.move_to_bin),
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    renamingProject?.let { target ->
        AlertDialog(
            onDismissRequest = { renamingProject = null },
            title = { Text(stringResource(R.string.rename_title)) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRename(target.id, renameText)
                        renamingProject = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SunsetOrange, contentColor = PureWhite)
                ) {
                    Text(stringResource(R.string.confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingProject = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
fun RecycleBinScreen(
    binnedProjects: List<AudioProjectEntity>,
    onBack: () -> Unit,
    onRestore: (String) -> Unit,
    onDeletePermanently: (AudioProjectEntity) -> Unit,
    onEmptyBin: () -> Unit
) {
    val palette = SilentCutThemeTokens.colors
    var confirmDeleteTarget by remember { mutableStateOf<AudioProjectEntity?>(null) }
    var confirmEmptyAll by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = palette.primaryText
                            )
                        }
                        Text(
                            text = stringResource(R.string.recycle_bin_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.primaryText
                        )
                    }
                    if (binnedProjects.isNotEmpty()) {
                        TextButton(
                            onClick = { confirmEmptyAll = true },
                            modifier = Modifier.testTag("empty_bin_button")
                        ) {
                            Text(stringResource(R.string.empty_bin), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = palette.peachTint,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.recycle_bin_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.primaryText,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            if (binnedProjects.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = palette.surface,
                        border = BorderStroke(1.dp, palette.divider),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.recycle_bin_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.mutedText
                            )
                        }
                    }
                }
            } else {
                items(binnedProjects, key = { it.id }) { proj ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = palette.surface,
                        border = BorderStroke(1.dp, palette.divider),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = proj.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.primaryText
                            )
                            Text(
                                text = "${proj.formatLabel} • ${StorageHelper.formatDurationMs(proj.durationMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.mutedText
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { onRestore(proj.id) },
                                    shape = RoundedCornerShape(50),
                                    colors = ButtonDefaults.buttonColors(containerColor = SunsetOrange, contentColor = PureWhite),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.RestoreFromTrash, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.restore))
                                }
                                OutlinedButton(
                                    onClick = { confirmDeleteTarget = proj },
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.delete_permanently))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    confirmDeleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmDeleteTarget = null },
            title = { Text(stringResource(R.string.delete_confirm_title)) },
            text = { Text(stringResource(R.string.delete_confirm_desc)) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePermanently(target)
                        confirmDeleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.delete_permanently))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteTarget = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (confirmEmptyAll) {
        AlertDialog(
            onDismissRequest = { confirmEmptyAll = false },
            title = { Text(stringResource(R.string.delete_confirm_title)) },
            text = { Text(stringResource(R.string.delete_confirm_desc)) },
            confirmButton = {
                Button(
                    onClick = {
                        onEmptyBin()
                        confirmEmptyAll = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.empty_bin))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmEmptyAll = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
fun HistoryStatsScreen(
    history: List<ProcessingHistoryEntity>,
    totalSilenceRemovedMs: Long,
    totalTracksCleaned: Int,
    totalOriginalDurationMs: Long,
    onBack: () -> Unit
) {
    val palette = SilentCutThemeTokens.colors
    val dateFmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = palette.primaryText
                        )
                    }
                    Text(
                        text = stringResource(R.string.history_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.primaryText
                    )
                }
            }

            // Real Aggregate Stats
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HistoryStatTile(
                        label = stringResource(R.string.total_silence_removed),
                        value = StorageHelper.formatCompactSavedMs(totalSilenceRemovedMs),
                        modifier = Modifier.weight(1f)
                    )
                    HistoryStatTile(
                        label = stringResource(R.string.total_files_processed),
                        value = "$totalTracksCleaned",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                HistoryStatTile(
                    label = stringResource(R.string.total_time_analyzed),
                    value = StorageHelper.formatDurationMs(totalOriginalDurationMs),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (history.isEmpty()) {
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
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.History, contentDescription = null, tint = palette.mutedText)
                            Text(
                                text = stringResource(R.string.no_history),
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.mutedText
                            )
                        }
                    }
                }
            } else {
                items(history, key = { it.id }) { entry ->
                    val statusLabel = when (entry.parsedStatus) {
                        HistoryStatus.SUCCESS -> stringResource(R.string.status_success)
                        HistoryStatus.FAILED -> stringResource(R.string.status_failed)
                        HistoryStatus.CANCELLED -> stringResource(R.string.status_cancelled)
                    }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = palette.surface,
                        border = BorderStroke(1.dp, palette.divider),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = entry.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (entry.parsedStatus == HistoryStatus.SUCCESS) {
                                        palette.peachTint
                                    } else {
                                        MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                                    }
                                ) {
                                    Text(
                                        text = statusLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (entry.parsedStatus == HistoryStatus.SUCCESS) {
                                            palette.primaryText
                                        } else MaterialTheme.colorScheme.error,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${StorageHelper.formatDurationMs(entry.originalDurationMs)} → ${StorageHelper.formatDurationMs(entry.finalDurationMs)} • -${StorageHelper.formatCompactSavedMs(entry.silenceRemovedMs)} • ${entry.outputFormat}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                                color = SunsetOrange
                            )
                            Text(
                                text = dateFmt.format(Date(entry.timestamp)),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.mutedText
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val palette = SilentCutThemeTokens.colors
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, palette.divider),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = palette.mutedText)
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = palette.primaryText
            )
        }
    }
}

@Composable
fun BatchScreen(
    batchState: BatchUiState,
    onBack: () -> Unit,
    onAddFiles: () -> Unit,
    onRemoveItem: (Uri) -> Unit,
    onSelectPreset: (AudioPreset) -> Unit,
    onSelectFormat: (ExportFormat) -> Unit,
    onStartBatch: () -> Unit,
    onCancelBatch: () -> Unit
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = palette.primaryText
                        )
                    }
                    Text(
                        text = stringResource(R.string.batch_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.primaryText
                    )
                }
            }

            item {
                Text(
                    text = stringResource(R.string.batch_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.mutedText
                )
            }

            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = palette.surface,
                    border = BorderStroke(1.dp, palette.divider),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.presets_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.primaryText
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AudioPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = batchState.preset == preset,
                                    enabled = !batchState.isRunning,
                                    onClick = { onSelectPreset(preset) },
                                    label = { Text(presetDisplayName(preset)) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = SunsetOrange,
                                        selectedLabelColor = DeepBrown
                                    )
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = batchState.exportFormat == ExportFormat.WAV,
                                enabled = !batchState.isRunning,
                                onClick = { onSelectFormat(ExportFormat.WAV) },
                                label = { Text(stringResource(R.string.format_wav)) }
                            )
                            FilterChip(
                                selected = batchState.exportFormat == ExportFormat.M4A,
                                enabled = !batchState.isRunning,
                                onClick = { onSelectFormat(ExportFormat.M4A) },
                                label = { Text(stringResource(R.string.format_m4a)) }
                            )
                        }

                        OutlinedButton(
                            onClick = onAddFiles,
                            enabled = !batchState.isRunning,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("batch_add_files_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.add_files))
                        }
                    }
                }
            }

            if (batchState.items.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = palette.surface,
                        border = BorderStroke(1.dp, palette.divider),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.batch_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.mutedText,
                            modifier = Modifier.padding(24.dp)
                        )
                    }
                }
            } else {
                items(batchState.items, key = { it.uri.toString() }) { item ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = palette.surface,
                        border = BorderStroke(1.dp, palette.divider),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val statusMsg = when (item.status) {
                                    BatchItemStatus.PENDING -> stringResource(R.string.batch_status_pending)
                                    BatchItemStatus.RUNNING -> stringResource(R.string.batch_status_running)
                                    BatchItemStatus.DONE -> "${stringResource(R.string.batch_status_done)} • -${StorageHelper.formatCompactSavedMs(item.silenceSavedMs)}"
                                    BatchItemStatus.FAILED -> item.error?.let { audioErrorToText(it) }
                                        ?: stringResource(R.string.batch_status_failed)
                                }
                                Text(
                                    text = statusMsg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (item.status == BatchItemStatus.FAILED) {
                                        MaterialTheme.colorScheme.error
                                    } else palette.mutedText
                                )
                            }

                            when (item.status) {
                                BatchItemStatus.RUNNING -> CircularProgressIndicator(
                                    color = SunsetOrange,
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.5.dp
                                )
                                BatchItemStatus.DONE -> Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = StatusSuccess
                                )
                                BatchItemStatus.FAILED -> Icon(
                                    Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                                BatchItemStatus.PENDING -> if (!batchState.isRunning) {
                                    IconButton(onClick = { onRemoveItem(item.uri) }) {
                                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close))
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    if (batchState.isRunning) {
                        OutlinedButton(
                            onClick = onCancelBatch,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("batch_cancel_button")
                        ) {
                            Text(stringResource(R.string.cancel_processing))
                        }
                    } else {
                        Button(
                            onClick = onStartBatch,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = SunsetOrange, contentColor = PureWhite),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("batch_start_button")
                        ) {
                            Icon(Icons.Rounded.ContentCut, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.start_batch, batchState.items.size))
                        }
                    }
                }
            }
        }
    }
}
