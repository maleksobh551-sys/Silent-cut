package com.example.core.dsp

import kotlin.math.max
import kotlin.math.min

/** Half-open frame interval [start, end) where positions are Long frame counts. */
data class FrameRange(
    val start: Long,
    val end: Long
) : Comparable<FrameRange> {
    init {
        require(start >= 0L) { "start must be >= 0, was $start" }
        require(end >= start) { "end ($end) must be >= start ($start)" }
    }

    val length: Long get() = end - start
    val isEmpty: Boolean get() = end <= start

    fun overlaps(other: FrameRange): Boolean = start < other.end && other.start < end

    fun overlapsOrTouches(other: FrameRange): Boolean = start <= other.end && other.start <= end

    fun containsFrame(frame: Long): Boolean = frame in start until end

    fun intersection(other: FrameRange): FrameRange? {
        val s = max(start, other.start)
        val e = min(end, other.end)
        return if (e > s) FrameRange(s, e) else null
    }

    override fun compareTo(other: FrameRange): Int {
        val cmp = start.compareTo(other.start)
        return if (cmp != 0) cmp else end.compareTo(other.end)
    }
}

enum class ExportFormat(val extension: String, val mimeType: String) {
    WAV("wav", "audio/wav"),
    M4A("m4a", "audio/mp4")
}

enum class AudioPreset(
    val thresholdDb: Float,
    val minSilenceSec: Float,
    val paddingMs: Int
) {
    VOICE_NOTE(-40f, 0.5f, 100),
    LECTURE(-45f, 1.0f, 200),
    PODCAST(-40f, 0.6f, 150),
    INTERVIEW(-45f, 0.8f, 200),
    PERSONAL(-40f, 0.5f, 100)
}

data class AnalysisConfig(
    val thresholdDb: Float = -40f,
    val minSilenceSec: Float = 0.5f,
    val paddingMs: Int = 100,
    val hysteresisEnabled: Boolean = false,
    val autoDetectEnabled: Boolean = true
) {
    fun coerced(): AnalysisConfig = copy(
        thresholdDb = thresholdDb.coerceIn(-60f, -10f),
        minSilenceSec = minSilenceSec.coerceIn(0.2f, 2.0f),
        paddingMs = paddingMs.coerceIn(0, 500)
    )
}

data class AnalysisIndex(
    val sampleRate: Int,
    val channelCount: Int,
    val totalFrames: Long,
    val windowFrames: Int,
    val windowDb: FloatArray,
    val minPeaks: ShortArray,
    val maxPeaks: ShortArray
) {
    val windowCount: Int get() = windowDb.size
    val durationMs: Long
        get() = if (sampleRate > 0) (totalFrames * 1000L) / sampleRate else 0L

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AnalysisIndex) return false
        return sampleRate == other.sampleRate &&
            channelCount == other.channelCount &&
            totalFrames == other.totalFrames &&
            windowFrames == other.windowFrames &&
            windowDb.contentEquals(other.windowDb) &&
            minPeaks.contentEquals(other.minPeaks) &&
            maxPeaks.contentEquals(other.maxPeaks)
    }

    override fun hashCode(): Int {
        var result = sampleRate
        result = 31 * result + channelCount
        result = 31 * result + totalFrames.hashCode()
        result = 31 * result + windowFrames
        result = 31 * result + windowDb.contentHashCode()
        result = 31 * result + minPeaks.contentHashCode()
        result = 31 * result + maxPeaks.contentHashCode()
        return result
    }
}

object AudioLimits {
    const val MAX_DURATION_SECONDS: Long = 3600L
    const val MAX_DURATION_MS: Long = MAX_DURATION_SECONDS * 1000L
    const val MAX_DECODED_OVERFLOW_MS: Long = 100L
    const val MAX_SAMPLE_RATE: Int = 96_000
    const val MIN_SAMPLE_RATE: Int = 8_000
    const val MAX_CHANNELS: Int = 2
    const val MIN_FREE_SPACE_BUFFER_BYTES: Long = 100L * 1024L * 1024L // 100 MB
    const val FADE_DURATION_MS: Int = 5
    const val HYSTERESIS_DB: Float = 3.0f

    fun maxRecordingFrames(sampleRate: Int): Long = MAX_DURATION_SECONDS * sampleRate.toLong()

    /** D01: Reject decoded streams exceeding 3600 * sampleRate + 100ms. */
    fun maxAllowedDecodedFrames(sampleRate: Int): Long =
        MAX_DURATION_SECONDS * sampleRate.toLong() + (sampleRate.toLong() * MAX_DECODED_OVERFLOW_MS / 1000L)

    fun isLayoutSupported(sampleRate: Int, channelCount: Int): Boolean =
        channelCount in 1..MAX_CHANNELS && sampleRate in MIN_SAMPLE_RATE..MAX_SAMPLE_RATE

    /** D08 / 5.8: Required space = PCM cache + worst-case output (WAV) + 100MB safety margin. */
    fun requiredProcessingBytes(totalFrames: Long, channelCount: Int): Long {
        val pcmBytes = totalFrames * channelCount.toLong() * 2L
        val wavOutputBytes = pcmBytes + WavHeader.HEADER_SIZE
        return pcmBytes + wavOutputBytes + MIN_FREE_SPACE_BUFFER_BYTES
    }
}
