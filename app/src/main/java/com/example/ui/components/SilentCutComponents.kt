package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.dsp.AnalysisIndex
import com.example.core.dsp.AudioError
import com.example.core.dsp.CutPlan
import com.example.core.dsp.CutPlanner
import com.example.core.dsp.FrameRange
import com.example.core.media.StorageHelper
import com.example.ui.theme.BurntOrange
import com.example.ui.theme.DeepBrown
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SilentCutThemeTokens
import com.example.ui.theme.SunsetOrange
import com.example.ui.theme.WarmAmber
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Exact Deep Brown + Sunset Orange 7-bar waveform emblem from the Silent Cut PDF design. */
@Composable
fun SilentCutBrandLogo(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    cornerRadius: Dp = 13.dp
) {
    val logoDesc = stringResource(R.string.cd_app_logo)
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(DeepBrown)
            .semantics { contentDescription = logoDesc },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(size * 0.18f)) {
            val heights = floatArrayOf(0.32f, 0.62f, 0.85f, 1.0f, 0.78f, 0.56f, 0.30f)
            val barCount = heights.size
            val gap = this.size.width * 0.065f
            val barWidth = (this.size.width - gap * (barCount - 1)) / barCount
            val centerY = this.size.height / 2f

            for (i in 0 until barCount) {
                val h = this.size.height * heights[i]
                val x = i * (barWidth + gap)
                val color = if (i % 2 == 0) WarmAmber else SunsetOrange
                drawRoundRect(
                    color = color,
                    topLeft = Offset(x, centerY - h / 2f),
                    size = Size(barWidth, h),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
            }
        }
    }
}

enum class MainNavTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    HOME("home", R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    EDITOR("editor", R.string.nav_editor, Icons.Rounded.Tune, Icons.Outlined.Tune, "nav_editor"),
    RECORD("record", R.string.nav_record, Icons.Rounded.Mic, Icons.Outlined.Mic, "nav_record"),
    LIBRARY("library", R.string.nav_library, Icons.Rounded.Folder, Icons.Outlined.Folder, "nav_library"),
    SETTINGS("settings", R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
}

/** Exact floating pill bottom navigation bar from PDF Page 2 with proper navigationBarsPadding. */
@Composable
fun FloatingBottomNavBar(
    currentTab: MainNavTab,
    onSelectTab: (MainNavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = SilentCutThemeTokens.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 10.dp,
                    shape = RoundedCornerShape(28.dp),
                    ambientColor = DeepBrown.copy(alpha = 0.14f),
                    spotColor = DeepBrown.copy(alpha = 0.14f)
                ),
            shape = RoundedCornerShape(28.dp),
            color = palette.navDockBg,
            border = BorderStroke(1.dp, palette.divider)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MainNavTab.entries.forEach { tab ->
                    val selected = tab == currentTab
                    val label = stringResource(tab.labelRes)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(if (selected) SunsetOrange else Color.Transparent)
                            .clickable { onSelectTab(tab) }
                            .testTag(tab.testTag),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = label,
                                tint = if (selected) DeepBrown else palette.mutedText,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 10.sp
                                ),
                                color = if (selected) DeepBrown else palette.mutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Interactive Audio Waveform Canvas (Section 7, D16: Always LTR even in Arabic RTL UI).
 * Draws ONLY the visible window range for smooth 60fps performance even on 60-min tracks.
 * Shows cut silence bands with hatching + CUT label + >|< icon (never color alone).
 */
@Composable
fun InteractiveWaveformCanvas(
    index: AnalysisIndex,
    cutPlan: CutPlan,
    currentFrame: Long,
    selectedRange: FrameRange?,
    zoomLevel: Float,
    scrollFraction: Float,
    onSeekFrame: (Long) -> Unit,
    onSelectRange: (FrameRange?) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = SilentCutThemeTokens.colors
    val cutTagText = stringResource(R.string.cut_tag)
    val canvasDesc = stringResource(R.string.cd_waveform_canvas)

    val totalFrames = index.totalFrames.coerceAtLeast(1L)
    val visibleFrames = (totalFrames.toDouble() / zoomLevel.coerceIn(1f, 32f)).toLong().coerceAtLeast(1L)
    val maxFirstFrame = (totalFrames - visibleFrames).coerceAtLeast(0L)
    val firstVisibleFrame = (maxFirstFrame.toDouble() * scrollFraction.coerceIn(0f, 1f)).toLong()
    val lastVisibleFrame = (firstVisibleFrame + visibleFrames).coerceAtMost(totalFrames)

    // D16: Waveform and Timeline remain strictly LTR regardless of Arabic UI locale
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(modifier = modifier.fillMaxWidth()) {
            // Timecode ruler
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val ticks = 5
                for (i in 0 until ticks) {
                    val f = firstVisibleFrame + (visibleFrames * i) / (ticks - 1)
                    val ms = if (index.sampleRate > 0) (f * 1000L) / index.sampleRate else 0L
                    Text(
                        text = StorageHelper.formatDurationMs(ms),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp
                        ),
                        color = palette.mutedText
                    )
                }
            }

            // Inner waveform canvas frame
            var dragAnchorX by remember { mutableFloatStateOf(0f) }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.peachTint.copy(alpha = if (palette.isDark) 0.55f else 0.45f))
                    .border(1.dp, palette.divider, RoundedCornerShape(18.dp))
                    .semantics { contentDescription = canvasDesc }
                    .testTag("waveform_canvas")
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(firstVisibleFrame, visibleFrames, totalFrames) {
                            detectTapGestures { offset ->
                                val fpp = visibleFrames.toDouble() / size.width.coerceAtLeast(1).toDouble()
                                val tappedFrame = CutPlanner.pixelToFrame(
                                    x = offset.x,
                                    firstVisibleFrame = firstVisibleFrame,
                                    framesPerPixel = fpp,
                                    totalFrames = totalFrames
                                )
                                onSeekFrame(tappedFrame)
                            }
                        }
                        .pointerInput(firstVisibleFrame, visibleFrames, totalFrames) {
                            detectHorizontalDragGestures(
                                onDragStart = { startOffset ->
                                    dragAnchorX = startOffset.x
                                },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    val fpp = visibleFrames.toDouble() / size.width.coerceAtLeast(1).toDouble()
                                    val x1 = min(dragAnchorX, change.position.x).coerceIn(0f, size.width.toFloat())
                                    val x2 = max(dragAnchorX, change.position.x).coerceIn(0f, size.width.toFloat())
                                    val f1 = CutPlanner.pixelToFrame(x1, firstVisibleFrame, fpp, totalFrames)
                                    val f2 = CutPlanner.pixelToFrame(x2, firstVisibleFrame, fpp, totalFrames)
                                    if (f2 > f1 + index.windowFrames) {
                                        onSelectRange(FrameRange(f1, f2))
                                    }
                                }
                            )
                        }
                ) {
                    val w = size.width
                    val h = size.height
                    if (w <= 0f || h <= 0f) return@Canvas

                    val fpp = visibleFrames.toDouble() / w.toDouble()

                    // 1. Draw Cut Silence bands with subtle hatch lines (accessible pattern + color)
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    for (cut in cutPlan.finalCuts) {
                        if (cut.end <= firstVisibleFrame || cut.start >= lastVisibleFrame) continue
                        val xStart = CutPlanner.frameToPixel(cut.start, firstVisibleFrame, fpp).coerceIn(0f, w)
                        val xEnd = CutPlanner.frameToPixel(cut.end, firstVisibleFrame, fpp).coerceIn(0f, w)
                        val rectW = (xEnd - xStart).coerceAtLeast(1f)
                        drawRect(
                            color = palette.waveformCutBg,
                            topLeft = Offset(xStart, 0f),
                            size = Size(rectW, h)
                        )
                        // Subtle border edges
                        drawLine(
                            color = palette.waveformCutLabel.copy(alpha = 0.45f),
                            start = Offset(xStart, 0f),
                            end = Offset(xStart, h),
                            strokeWidth = 1.5f,
                            pathEffect = dashEffect
                        )
                        drawLine(
                            color = palette.waveformCutLabel.copy(alpha = 0.45f),
                            start = Offset(xEnd, 0f),
                            end = Offset(xEnd, h),
                            strokeWidth = 1.5f,
                            pathEffect = dashEffect
                        )
                        // Draw diagonal hatch lines inside cut band for accessibility
                        var hx = xStart - h
                        while (hx < xEnd) {
                            val sx = max(xStart, hx)
                            val sy = max(0f, xStart - hx)
                            val ex = min(xEnd, hx + h)
                            val ey = min(h, ex - hx)
                            if (ex > sx) {
                                drawLine(
                                    color = palette.waveformCutLabel.copy(alpha = 0.14f),
                                    start = Offset(sx, sy),
                                    end = Offset(ex, ey),
                                    strokeWidth = 1f
                                )
                            }
                            hx += 16f
                        }
                    }

                    // 2. Draw Selected Range overlay (Warm Amber tint matching PDF Page 2)
                    selectedRange?.let { sel ->
                        if (sel.end > firstVisibleFrame && sel.start < lastVisibleFrame) {
                            val sx = CutPlanner.frameToPixel(sel.start, firstVisibleFrame, fpp).coerceIn(0f, w)
                            val ex = CutPlanner.frameToPixel(sel.end, firstVisibleFrame, fpp).coerceIn(0f, w)
                            drawRect(
                                color = WarmAmber.copy(alpha = 0.28f),
                                topLeft = Offset(sx, 0f),
                                size = Size((ex - sx).coerceAtLeast(2f), h)
                            )
                            drawLine(
                                color = SunsetOrange,
                                start = Offset(sx, 0f),
                                end = Offset(sx, h),
                                strokeWidth = 3f
                            )
                            drawLine(
                                color = SunsetOrange,
                                start = Offset(ex, 0f),
                                end = Offset(ex, h),
                                strokeWidth = 3f
                            )
                        }
                    }

                    // 3. Draw real PCM waveform bars from AnalysisIndex (ONLY visible windows!)
                    val barSpacing = 5.5f
                    val barWidth = 3.2f
                    val barCount = (w / barSpacing).toInt().coerceIn(24, 160)
                    val wf = index.windowFrames.toLong().coerceAtLeast(1L)
                    val centerY = h / 2f
                    val maxHalfBar = h * 0.40f

                    for (b in 0 until barCount) {
                        val bx = b * barSpacing + barSpacing / 2f
                        val frameStart = CutPlanner.pixelToFrame(bx - barSpacing / 2f, firstVisibleFrame, fpp, totalFrames)
                        val frameEnd = CutPlanner.pixelToFrame(bx + barSpacing / 2f, firstVisibleFrame, fpp, totalFrames)
                        val wStart = (frameStart / wf).toInt().coerceIn(0, (index.windowCount - 1).coerceAtLeast(0))
                        val wEnd = (frameEnd / wf).toInt().coerceIn(wStart, (index.windowCount - 1).coerceAtLeast(0))

                        var peakAmp = 0
                        for (wi in wStart..wEnd) {
                            val a = max(abs(index.minPeaks[wi].toInt()), abs(index.maxPeaks[wi].toInt()))
                            if (a > peakAmp) peakAmp = a
                        }

                        val midFrame = (frameStart + frameEnd) / 2L
                        val isCut = cutPlan.finalCuts.any { it.containsFrame(midFrame) }
                        val isSelected = selectedRange?.containsFrame(midFrame) == true

                        val norm = (peakAmp / 32768f).coerceIn(0.03f, 1f)
                        val halfH = max(3f, norm * maxHalfBar)

                        val barColor = when {
                            isCut -> palette.waveformCutLabel.copy(alpha = 0.40f)
                            isSelected -> BurntOrange
                            else -> if (b % 3 == 0) BurntOrange else SunsetOrange
                        }

                        drawLine(
                            color = barColor,
                            start = Offset(bx, centerY - halfH),
                            end = Offset(bx, centerY + halfH),
                            strokeWidth = barWidth,
                            cap = StrokeCap.Round
                        )
                    }

                    // 4. Draw Playhead
                    if (currentFrame in firstVisibleFrame..lastVisibleFrame) {
                        val px = CutPlanner.frameToPixel(currentFrame, firstVisibleFrame, fpp).coerceIn(0f, w)
                        drawLine(
                            color = if (palette.isDark) WarmAmber else DeepBrown,
                            start = Offset(px, 0f),
                            end = Offset(px, h),
                            strokeWidth = 3f
                        )
                        drawCircle(
                            color = SunsetOrange,
                            radius = 6f,
                            center = Offset(px, 8f)
                        )
                    }
                }

                // Overlay "CUT >|<" badges centered inside wide visible cut bands (matching PDF Page 2!)
                Box(modifier = Modifier.fillMaxSize()) {
                    val visibleWideCuts = cutPlan.finalCuts.filter { cut ->
                        val s = max(cut.start, firstVisibleFrame)
                        val e = min(cut.end, lastVisibleFrame)
                        val frac = (e - s).toFloat() / visibleFrames.toFloat()
                        frac >= 0.09f
                    }.take(4)

                    visibleWideCuts.forEach { cut ->
                        val s = max(cut.start, firstVisibleFrame)
                        val e = min(cut.end, lastVisibleFrame)
                        val centerFrac = ((s + e) / 2.0 - firstVisibleFrame) / visibleFrames.toDouble()
                        if (!centerFrac.isFinite()) return@forEach
                        val weightBefore = centerFrac.toFloat().coerceIn(0.05f, 0.90f)
                        val weightAfter = (1f - weightBefore).coerceAtLeast(0.05f)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 4.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Spacer(modifier = Modifier.weight(weightBefore))
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(palette.surface.copy(alpha = 0.78f))
                                        .padding(horizontal = 6.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = cutTagText,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 9.sp
                                        ),
                                        color = palette.primaryText
                                    )
                                    Text(
                                        text = ">|<",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp
                                        ),
                                        color = palette.mutedText
                                    )
                                }
                                Spacer(modifier = Modifier.weight(weightAfter))
                            }
                        }
                    }

                    // Scissors indicator at top of selected range (matching PDF Page 2!)
                    if (selectedRange != null) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 6.dp),
                            shape = CircleShape,
                            color = SunsetOrange
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCut,
                                contentDescription = stringResource(R.string.legend_selected),
                                tint = DeepBrown,
                                modifier = Modifier
                                    .padding(4.dp)
                                    .size(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun audioErrorToText(error: AudioError): String {
    return when (error) {
        AudioError.TooLong -> stringResource(R.string.err_too_long)
        is AudioError.UnsupportedCodec -> stringResource(R.string.err_unsupported_codec, error.detail)
        is AudioError.UnsupportedLayout -> stringResource(R.string.err_unsupported_layout, error.detail)
        AudioError.CorruptOrEmpty -> stringResource(R.string.err_corrupt_or_empty)
        AudioError.AccessLost -> stringResource(R.string.err_access_lost)
        is AudioError.NoSpace -> stringResource(
            R.string.err_no_space,
            StorageHelper.formatBytes(error.requiredBytes),
            StorageHelper.formatBytes(error.availableBytes)
        )
        AudioError.PermissionDenied -> stringResource(R.string.err_permission_denied)
        AudioError.MicSilenced -> stringResource(R.string.err_mic_silenced)
        AudioError.RecordFailed -> stringResource(R.string.err_record_failed)
        AudioError.EncoderUnavailable -> stringResource(R.string.err_encoder_unavailable)
        AudioError.VerifyFailed -> stringResource(R.string.err_verify_failed)
        AudioError.NothingToExport -> stringResource(R.string.err_nothing_to_export)
    }
}
