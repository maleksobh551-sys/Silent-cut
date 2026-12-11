package com.example.core.dsp

import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Pure Kotlin streaming RMS/dBFS window analyzer (Section 4.1 & 4.2, D07).
 * Uses Double accumulation to prevent Short*Short Int overflow.
 * For multi-channel audio, stores the highest dBFS across channels so a window
 * is considered silent ONLY when ALL channels fall below threshold.
 */
class WindowAnalyzer(
    val sampleRate: Int,
    val channelCount: Int
) {
    init {
        require(AudioLimits.isLayoutSupported(sampleRate, channelCount)) {
            "Unsupported layout: sampleRate=$sampleRate, channels=$channelCount"
        }
    }

    val windowFrames: Int = max(1, sampleRate / 100)

    private val windowBuffer = ShortArray(windowFrames * channelCount)
    private var framesInCurrentWindow = 0
    private var totalFramesProcessed = 0L

    private var dbList = FloatArray(1024)
    private var minList = ShortArray(1024)
    private var maxList = ShortArray(1024)
    private var windowCount = 0

    fun feed(interleavedPcm: ShortArray, sampleCount: Int = interleavedPcm.size) {
        val frameCount = sampleCount / channelCount
        var frameOffset = 0
        while (frameOffset < frameCount) {
            val remainingInWindow = windowFrames - framesInCurrentWindow
            val toCopy = min(remainingInWindow, frameCount - frameOffset)
            val srcPos = frameOffset * channelCount
            val dstPos = framesInCurrentWindow * channelCount
            interleavedPcm.copyInto(
                destination = windowBuffer,
                destinationOffset = dstPos,
                startIndex = srcPos,
                endIndex = srcPos + toCopy * channelCount
            )
            framesInCurrentWindow += toCopy
            frameOffset += toCopy
            totalFramesProcessed += toCopy

            if (framesInCurrentWindow == windowFrames) {
                flushWindow(windowFrames)
                framesInCurrentWindow = 0
            }
        }
    }

    fun finish(): AnalysisIndex {
        if (framesInCurrentWindow > 0) {
            flushWindow(framesInCurrentWindow)
            framesInCurrentWindow = 0
        }
        return AnalysisIndex(
            sampleRate = sampleRate,
            channelCount = channelCount,
            totalFrames = totalFramesProcessed,
            windowFrames = windowFrames,
            windowDb = dbList.copyOf(windowCount),
            minPeaks = minList.copyOf(windowCount),
            maxPeaks = maxList.copyOf(windowCount)
        )
    }

    private fun flushWindow(nFrames: Int) {
        var maxChannelDb = Float.NEGATIVE_INFINITY
        var peakMin = Short.MAX_VALUE
        var peakMax = Short.MIN_VALUE

        for (c in 0 until channelCount) {
            var sum = 0.0
            for (i in 0 until nFrames) {
                val raw = windowBuffer[i * channelCount + c]
                if (raw < peakMin) peakMin = raw
                if (raw > peakMax) peakMax = raw
                val normalized = raw / 32768.0
                sum += normalized * normalized
            }
            val rms = sqrt(sum / nFrames.toDouble())
            val db = (20.0 * log10(max(rms, 0.000001))).toFloat()
            if (db > maxChannelDb) {
                maxChannelDb = db
            }
        }

        ensureCapacity(windowCount + 1)
        dbList[windowCount] = maxChannelDb
        minList[windowCount] = if (peakMin == Short.MAX_VALUE) 0 else peakMin
        maxList[windowCount] = if (peakMax == Short.MIN_VALUE) 0 else peakMax
        windowCount++
    }

    private fun ensureCapacity(needed: Int) {
        if (needed <= dbList.size) return
        val newCap = max(needed, dbList.size * 2)
        dbList = dbList.copyOf(newCap)
        minList = minList.copyOf(newCap)
        maxList = maxList.copyOf(newCap)
    }

    companion object {
        fun computeWindowDb(
            interleavedPcm: ShortArray,
            frameOffset: Int,
            nFrames: Int,
            channelCount: Int
        ): Float {
            if (nFrames <= 0) return -120f
            var maxChannelDb = Float.NEGATIVE_INFINITY
            for (c in 0 until channelCount) {
                var sum = 0.0
                for (i in 0 until nFrames) {
                    val s = interleavedPcm[(frameOffset + i) * channelCount + c] / 32768.0
                    sum += s * s
                }
                val rms = sqrt(sum / nFrames.toDouble())
                val db = (20.0 * log10(max(rms, 0.000001))).toFloat()
                if (db > maxChannelDb) maxChannelDb = db
            }
            return maxChannelDb
        }

        fun analyzeFull(
            interleavedPcm: ShortArray,
            sampleRate: Int,
            channelCount: Int
        ): AnalysisIndex {
            val analyzer = WindowAnalyzer(sampleRate, channelCount)
            analyzer.feed(interleavedPcm, interleavedPcm.size)
            return analyzer.finish()
        }
    }
}
