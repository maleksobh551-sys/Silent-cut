package com.example.core.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Exhaustive JVM verification for P1 (:core:dsp):
 * - Golden Vectors G1–G7 (Section 4.4)
 * - T+1dB kept, T-1dB cut boundary test
 * - D13 manual overrides + Undo/Redo
 * - D14 hysteresis safety guarantee
 * - D05 non-overlapping 5ms linear fader
 * - D08 / 5.4 WAV 44-byte header validation
 * - P6 pixel<->frame exact conversion at min & max zoom
 * - Property test across random waveforms: no frame >= T auto-cut, kept + cuts == total, no overlap
 */
class DspEngineTest {

    private val sr = 48_000
    private val defaultConfig = AnalysisConfig(
        thresholdDb = -40f,
        minSilenceSec = 0.5f,
        paddingMs = 100,
        hysteresisEnabled = false,
        autoDetectEnabled = true
    )

    private fun toneFrames(seconds: Double, amplitude: Double = 0.5): ShortArray {
        val n = (seconds * sr).roundToInt()
        return ShortArray(n) { i ->
            val v = sin(2.0 * PI * 1000.0 * i / sr) * amplitude * 32767.0
            v.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    private fun silenceFrames(seconds: Double): ShortArray =
        ShortArray((seconds * sr).roundToInt())

    private fun concat(vararg parts: ShortArray): ShortArray {
        val total = parts.sumOf { it.size }
        val out = ShortArray(total)
        var offset = 0
        for (p in parts) {
            p.copyInto(out, offset)
            offset += p.size
        }
        return out
    }

    @Test
    fun `G1 middle silence 1s tone 2s silence 1s tone`() {
        val pcm = concat(toneFrames(1.0), silenceFrames(2.0), toneFrames(1.0))
        val index = WindowAnalyzer.analyzeFull(pcm, sr, 1)
        val cuts = SilenceDetector.detectCuts(index, defaultConfig)
        val plan = CutPlanner.buildPlan(index.totalFrames, cuts, EditModel())

        assertEquals(listOf(FrameRange(52_800L, 139_200L)), cuts)
        assertEquals(105_600L, plan.keptFrames)
    }

    @Test
    fun `G2 leading silence 2s silence 1s tone`() {
        val pcm = concat(silenceFrames(2.0), toneFrames(1.0))
        val index = WindowAnalyzer.analyzeFull(pcm, sr, 1)
        val cuts = SilenceDetector.detectCuts(index, defaultConfig)
        val plan = CutPlanner.buildPlan(index.totalFrames, cuts, EditModel())

        assertEquals(listOf(FrameRange(0L, 91_200L)), cuts)
        assertEquals(52_800L, plan.keptFrames)
    }

    @Test
    fun `G3 trailing silence 1s tone 2s silence`() {
        val pcm = concat(toneFrames(1.0), silenceFrames(2.0))
        val index = WindowAnalyzer.analyzeFull(pcm, sr, 1)
        val cuts = SilenceDetector.detectCuts(index, defaultConfig)
        val plan = CutPlanner.buildPlan(index.totalFrames, cuts, EditModel())

        assertEquals(listOf(FrameRange(52_800L, 144_000L)), cuts)
        assertEquals(52_800L, plan.keptFrames)
    }

    @Test
    fun `G4 short silence 0_4s kept untouched`() {
        val pcm = concat(toneFrames(1.0), silenceFrames(0.4), toneFrames(1.0))
        val index = WindowAnalyzer.analyzeFull(pcm, sr, 1)
        val cuts = SilenceDetector.detectCuts(index, defaultConfig)
        val plan = CutPlanner.buildPlan(index.totalFrames, cuts, EditModel())

        assertTrue(cuts.isEmpty())
        assertEquals(115_200L, plan.keptFrames)
    }

    @Test
    fun `G5 exact boundary 0_5s silence cut with padding`() {
        val pcm = concat(toneFrames(1.0), silenceFrames(0.5), toneFrames(1.0))
        val index = WindowAnalyzer.analyzeFull(pcm, sr, 1)
        val cuts = SilenceDetector.detectCuts(index, defaultConfig)
        val plan = CutPlanner.buildPlan(index.totalFrames, cuts, EditModel())

        assertEquals(listOf(FrameRange(52_800L, 67_200L)), cuts)
        assertEquals(105_600L, plan.keptFrames)
    }

    @Test
    fun `G6 all silence rejects export with NothingToExport`() {
        val pcm = silenceFrames(3.0)
        val index = WindowAnalyzer.analyzeFull(pcm, sr, 1)
        val cuts = SilenceDetector.detectCuts(index, defaultConfig)
        val plan = CutPlanner.buildPlan(index.totalFrames, cuts, EditModel())

        assertEquals(listOf(FrameRange(0L, 144_000L)), cuts)
        assertTrue(plan.isNothingToExport)
        assertEquals(0L, plan.keptFrames)
    }

    @Test
    fun `G7 stereo left tone right silence keeps entire track`() {
        val nFrames = 2 * sr
        val stereo = ShortArray(nFrames * 2)
        val leftTone = toneFrames(2.0, amplitude = 0.5)
        for (i in 0 until nFrames) {
            stereo[i * 2] = leftTone[i]
            stereo[i * 2 + 1] = 0
        }
        val index = WindowAnalyzer.analyzeFull(stereo, sr, 2)
        val cuts = SilenceDetector.detectCuts(index, defaultConfig)
        val plan = CutPlanner.buildPlan(index.totalFrames, cuts, EditModel())

        assertTrue(cuts.isEmpty())
        assertEquals(nFrames.toLong(), plan.keptFrames)
    }

    @Test
    fun `tone at T+1dB is kept and tone at T-1dB is cut`() {
        // Sine wave RMS = peak / sqrt(2), so for target RMS dBFS we use peak = 10^(db/20) * sqrt(2)
        val peakPlus1 = 10.0.pow((-39.0) / 20.0) * kotlin.math.sqrt(2.0)
        val peakMinus1 = 10.0.pow((-41.0) / 20.0) * kotlin.math.sqrt(2.0)

        val keptTone = toneFrames(1.5, amplitude = peakPlus1)
        val cutTone = toneFrames(1.5, amplitude = peakMinus1)

        val keptIdx = WindowAnalyzer.analyzeFull(keptTone, sr, 1)
        assertTrue(SilenceDetector.detectCuts(keptIdx, defaultConfig).isEmpty())

        val cutIdx = WindowAnalyzer.analyzeFull(cutTone, sr, 1)
        assertEquals(listOf(FrameRange(0L, cutIdx.totalFrames)), SilenceDetector.detectCuts(cutIdx, defaultConfig))
    }

    @Test
    fun `D13 manual keep and delete overrides clip opposites and support undo redo`() {
        val total = 200_000L
        val autoCuts = listOf(FrameRange(20_000L, 100_000L))
        var history = EditHistory()

        // Keep middle portion of auto cut
        history = history.apply(history.current.addKeep(FrameRange(40_000L, 60_000L), total))
        val plan1 = CutPlanner.buildPlan(total, autoCuts, history.current)
        assertEquals(
            listOf(FrameRange(20_000L, 40_000L), FrameRange(60_000L, 100_000L)),
            plan1.finalCuts
        )

        // Manual delete overlapping part of keep -> newest wins
        history = history.apply(history.current.addDelete(FrameRange(50_000L, 150_000L), total))
        val plan2 = CutPlanner.buildPlan(total, autoCuts, history.current)
        assertEquals(
            listOf(FrameRange(20_000L, 40_000L), FrameRange(50_000L, 150_000L)),
            plan2.finalCuts
        )
        assertEquals(total, plan2.keptFrames + plan2.removedFrames)

        // Undo restores plan1
        history = history.undo()
        assertEquals(plan1.finalCuts, CutPlanner.buildPlan(total, autoCuts, history.current).finalCuts)

        // Redo restores plan2
        history = history.redo()
        assertEquals(plan2.finalCuts, CutPlanner.buildPlan(total, autoCuts, history.current).finalCuts)
    }

    @Test
    fun `D05 non-overlapping 5ms fader ramps edges cleanly without altering frame count`() {
        val fadeFrames = PcmFader.fadeFramesFor(sr, 5)
        assertEquals(240, fadeFrames)
        val segFrames = 2000
        val pcm = ShortArray(segFrames) { 20_000 }
        PcmFader.applyChunkFades(
            chunk = pcm,
            chunkFrameCount = segFrames,
            channelCount = 1,
            offsetInSegment = 0L,
            segmentTotalFrames = segFrames.toLong(),
            fadeIn = true,
            fadeOut = true,
            fadeFrames = fadeFrames
        )
        assertEquals(0.toShort(), pcm.first())
        assertEquals(0.toShort(), pcm.last())
        assertEquals(20_000.toShort(), pcm[1000])
    }

    @Test
    fun `WavHeader builds and parses 44-byte Little-Endian RIFF header`() {
        val dataBytes = 48_000L * 2L * 2L // 1s stereo 48kHz
        val header = WavHeader.build(sampleRate = 48_000, channelCount = 2, dataBytes = dataBytes)
        assertEquals(44, header.size)
        val parsed = WavHeader.parse(header)
        assertNotNull(parsed)
        assertEquals(48_000, parsed!!.sampleRate)
        assertEquals(2, parsed.channelCount)
        assertEquals(16, parsed.bitsPerSample)
        assertEquals(dataBytes, parsed.dataBytes)
        assertEquals(48_000L, parsed.totalFrames)
        assertEquals(36L + dataBytes, parsed.riffChunkSize)
    }

    @Test
    fun `AudioLimits enforces 60 minute limit and storage space calculation`() {
        val exactHour = 3600L * 48_000L
        assertTrue(exactHour <= AudioLimits.maxAllowedDecodedFrames(48_000))
        val overHour = 3601L * 48_000L
        assertFalse(overHour <= AudioLimits.maxAllowedDecodedFrames(48_000))

        // Storage check for 1 hour 48kHz stereo: ~691MB PCM + ~691MB WAV + 100MB buffer
        val required = AudioLimits.requiredProcessingBytes(exactHour, 2)
        val simulatedAvailable = 500L * 1024L * 1024L // 500MB
        assertTrue(required > simulatedAvailable)
    }

    @Test
    fun `pixel to frame and frame to pixel round-trip at extreme zooms`() {
        val total = 3600L * 48_000L
        val zooms = listOf(1.0, 10.0, 500.0, 25_000.0)
        for (fpp in zooms) {
            val firstVisible = 100_000L
            val targetFrame = firstVisible + (250.0 * fpp).toLong()
            val px = CutPlanner.frameToPixel(targetFrame, firstVisible, fpp)
            val back = CutPlanner.pixelToFrame(px, firstVisible, fpp, total)
            assertEquals(targetFrame, back)
        }
    }

    @Test
    fun `property test randomized windows never auto-cut frames at or above threshold and partition total cleanly`() {
        val rng = Random(20261210)
        val wf = sr / 100
        repeat(50) { trial ->
            val numWindows = rng.nextInt(50, 800)
            val dbArr = FloatArray(numWindows) {
                if (rng.nextFloat() < 0.45f) rng.nextFloat() * -55f - 20f else rng.nextFloat() * -25f - 5f
            }
            val totalFrames = numWindows.toLong() * wf.toLong()
            val index = AnalysisIndex(
                sampleRate = sr,
                channelCount = 1,
                totalFrames = totalFrames,
                windowFrames = wf,
                windowDb = dbArr,
                minPeaks = ShortArray(numWindows),
                maxPeaks = ShortArray(numWindows)
            )
            val threshold = rng.nextInt(-55, -15).toFloat()
            val config = AnalysisConfig(
                thresholdDb = threshold,
                minSilenceSec = rng.nextDouble(0.2, 1.5).toFloat(),
                paddingMs = rng.nextInt(0, 400),
                hysteresisEnabled = (trial % 2 == 0)
            )
            val cuts = SilenceDetector.detectCuts(index, config)
            val plan = CutPlanner.buildPlan(totalFrames, cuts, EditModel())

            // Invariant 1: kept + removed == totalFrames
            assertEquals(totalFrames, plan.keptFrames + plan.removedFrames)

            // Invariant 2: no overlaps inside finalCuts or keptRanges
            for (i in 1 until plan.finalCuts.size) {
                assertTrue(plan.finalCuts[i - 1].end <= plan.finalCuts[i].start)
            }
            for (i in 1 until plan.keptRanges.size) {
                assertTrue(plan.keptRanges[i - 1].end <= plan.keptRanges[i].start)
            }

            // Invariant 3 (D03): NO window with db >= threshold is overlapped by any auto-cut
            for (w in 0 until numWindows) {
                if (dbArr[w] >= threshold) {
                    val wRange = FrameRange(w.toLong() * wf, (w + 1).toLong() * wf)
                    for (cut in cuts) {
                        assertFalse(
                            "Trial $trial cut loud window $w (db=${dbArr[w]}, T=$threshold)",
                            wRange.overlaps(cut)
                        )
                    }
                }
            }
        }
    }
}
