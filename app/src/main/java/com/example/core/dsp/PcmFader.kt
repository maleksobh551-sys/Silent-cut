package com.example.core.dsp

import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Linear non-overlapping 5ms fade-in/fade-out at cut splice points (D05).
 * Because there is zero overlap, exported duration equals the exact sum of kept segment frames.
 */
object PcmFader {

    fun fadeFramesFor(sampleRate: Int, fadeMs: Int = AudioLimits.FADE_DURATION_MS): Int =
        ((sampleRate.toLong() * fadeMs.toLong()) / 1000L).toInt().coerceAtLeast(0)

    /**
     * Applies in-place linear fade-in/fade-out to a chunk belonging to a kept segment.
     *
     * @param chunk interleaved 16-bit PCM buffer
     * @param chunkFrameCount number of frames valid in [chunk]
     * @param channelCount 1 (mono) or 2 (stereo)
     * @param offsetInSegment frame offset of this chunk from the start of the kept segment
     * @param segmentTotalFrames total length of this kept segment in frames
     * @param fadeIn true if segment starts after a cut (segment.start > 0)
     * @param fadeOut true if segment ends before a cut (segment.end < totalAudioFrames)
     * @param fadeFrames nominal fade length in frames (e.g. 5ms at 48kHz = 240 frames)
     */
    fun applyChunkFades(
        chunk: ShortArray,
        chunkFrameCount: Int,
        channelCount: Int,
        offsetInSegment: Long,
        segmentTotalFrames: Long,
        fadeIn: Boolean,
        fadeOut: Boolean,
        fadeFrames: Int
    ) {
        if (fadeFrames <= 0 || segmentTotalFrames <= 0L || chunkFrameCount <= 0) return
        val maxSideFade = min(fadeFrames.toLong(), segmentTotalFrames / 2L).toInt()
        if (maxSideFade <= 0) return

        for (i in 0 until chunkFrameCount) {
            val posInSeg = offsetInSegment + i.toLong()
            var gain = 1.0

            if (fadeIn && posInSeg < maxSideFade) {
                gain = min(gain, posInSeg.toDouble() / maxSideFade.toDouble())
            }
            if (fadeOut) {
                val distFromEnd = (segmentTotalFrames - 1L) - posInSeg
                if (distFromEnd < maxSideFade) {
                    gain = min(gain, distFromEnd.toDouble() / maxSideFade.toDouble())
                }
            }

            if (gain < 1.0) {
                val baseIdx = i * channelCount
                for (c in 0 until channelCount) {
                    val scaled = (chunk[baseIdx + c].toDouble() * gain).roundToInt()
                    chunk[baseIdx + c] = scaled.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
            }
        }
    }
}
