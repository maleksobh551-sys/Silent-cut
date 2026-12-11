package com.example.core.dsp

import kotlin.math.ceil
import kotlin.math.min

/**
 * Pure Kotlin silence detector implementing Section 4.3, D03, D04, D06, D07, and D14.
 * Guarantee (D03): No frame belonging to a window with db >= thresholdDb is ever auto-cut.
 */
object SilenceDetector {

    fun detectCuts(
        index: AnalysisIndex,
        rawConfig: AnalysisConfig
    ): List<FrameRange> {
        val config = rawConfig.coerced()
        if (!config.autoDetectEnabled || index.totalFrames <= 0L || index.windowCount == 0) {
            return emptyList()
        }

        val threshold = config.thresholdDb
        val enterThreshold = if (config.hysteresisEnabled) {
            threshold - AudioLimits.HYSTERESIS_DB
        } else {
            threshold
        }

        val minSilenceFrames = ceil(config.minSilenceSec.toDouble() * index.sampleRate.toDouble()).toLong()
        val padFrames = (config.paddingMs.toLong() * index.sampleRate.toLong()) / 1000L
        val total = index.totalFrames
        val wf = index.windowFrames.toLong()

        val cuts = ArrayList<FrameRange>()
        var inSilentRun = false
        var runStartFrame = 0L

        for (w in 0 until index.windowCount) {
            val db = index.windowDb[w]
            val windowStart = w.toLong() * wf

            val isSilent = if (config.hysteresisEnabled) {
                if (inSilentRun) {
                    db < threshold
                } else {
                    db < enterThreshold
                }
            } else {
                db < threshold
            }

            if (isSilent) {
                if (!inSilentRun) {
                    inSilentRun = true
                    runStartFrame = windowStart
                }
            } else {
                if (inSilentRun) {
                    val runEndFrame = min(windowStart, total)
                    appendCutIfQualified(
                        cuts = cuts,
                        runStart = runStartFrame,
                        runEnd = runEndFrame,
                        totalFrames = total,
                        minSilenceFrames = minSilenceFrames,
                        padFrames = padFrames
                    )
                    inSilentRun = false
                }
            }
        }

        if (inSilentRun) {
            appendCutIfQualified(
                cuts = cuts,
                runStart = runStartFrame,
                runEnd = total,
                totalFrames = total,
                minSilenceFrames = minSilenceFrames,
                padFrames = padFrames
            )
        }

        return cuts
    }

    private fun appendCutIfQualified(
        cuts: MutableList<FrameRange>,
        runStart: Long,
        runEnd: Long,
        totalFrames: Long,
        minSilenceFrames: Long,
        padFrames: Long
    ) {
        val runFrames = runEnd - runStart
        if (runFrames < minSilenceFrames) return

        val cutStart = if (runStart == 0L) 0L else runStart + padFrames
        val cutEnd = if (runEnd == totalFrames) totalFrames else runEnd - padFrames
        if (cutEnd > cutStart) {
            cuts.add(FrameRange(cutStart, cutEnd))
        }
    }
}
