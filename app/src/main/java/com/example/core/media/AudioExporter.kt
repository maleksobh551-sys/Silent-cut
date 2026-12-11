package com.example.core.media

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import com.example.core.dsp.AudioError
import com.example.core.dsp.AudioLimits
import com.example.core.dsp.CutPlan
import com.example.core.dsp.ExportFormat
import com.example.core.dsp.PcmFader
import com.example.core.dsp.WavHeader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.min

data class ExportedAudioResult(
    val outputFile: File,
    val format: ExportFormat,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val keptFrames: Long,
    val removedFrames: Long,
    val segmentsCut: Int
)

sealed class ExportOutcome {
    data class Success(val result: ExportedAudioResult) : ExportOutcome()
    data class Error(val error: AudioError) : ExportOutcome()
}

/**
 * Exports kept PCM segments to WAV (Section 5.4) or M4A/AAC-LC (Section 5.5) with
 * 5ms non-overlapping fades (D05) and mandatory post-export verification (Section 5.6).
 */
class AudioExporter(private val storageHelper: StorageHelper) {

    companion object {
        private const val CHUNK_FRAMES = 4096
        private const val CODEC_TIMEOUT_US = 10_000L
        private const val VERIFY_M4A_TOLERANCE_MS = 100L

        /** Checks via MediaCodecList whether AAC-LC encoder supports this sampleRate & channelCount (D09, 5.5). */
        fun isAacSupported(sampleRate: Int, channelCount: Int): Boolean {
            if (!AudioLimits.isLayoutSupported(sampleRate, channelCount)) return false
            return try {
                val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
                list.codecInfos.any { info ->
                    if (!info.isEncoder) return@any false
                    if (!info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_AUDIO_AAC, ignoreCase = true) }) {
                        return@any false
                    }
                    val caps = info.getCapabilitiesForType(MediaFormat.MIMETYPE_AUDIO_AAC)
                    val audioCaps = caps.audioCapabilities ?: return@any false
                    audioCaps.isSampleRateSupported(sampleRate) &&
                        channelCount <= audioCaps.maxInputChannelCount
                }
            } catch (_: Exception) {
                false
            }
        }
    }

    suspend fun export(
        session: CachedAudioSession,
        plan: CutPlan,
        baseDisplayName: String,
        format: ExportFormat,
        onProgress: (framesDone: Long, framesTotal: Long) -> Unit = { _, _ -> },
        onVerifying: () -> Unit = {}
    ): ExportOutcome = withContext(Dispatchers.IO) {
        if (plan.isNothingToExport) {
            return@withContext ExportOutcome.Error(AudioError.NothingToExport)
        }

        val sr = session.index.sampleRate
        val ch = session.index.channelCount
        if (!AudioLimits.isLayoutSupported(sr, ch)) {
            return@withContext ExportOutcome.Error(AudioError.UnsupportedLayout("${ch}ch / ${sr}Hz"))
        }

        if (format == ExportFormat.M4A && !isAacSupported(sr, ch)) {
            return@withContext ExportOutcome.Error(AudioError.EncoderUnavailable)
        }

        val estimatedOutBytes = plan.keptFrames * ch.toLong() * 2L + WavHeader.HEADER_SIZE
        val required = estimatedOutBytes + AudioLimits.MIN_FREE_SPACE_BUFFER_BYTES
        val available = storageHelper.availableFilesBytes()
        if (available < required) {
            return@withContext ExportOutcome.Error(AudioError.NoSpace(required, available))
        }

        val targetFile = storageHelper.createExportFile(baseDisplayName, format.extension)
        val partFile = File(targetFile.parentFile, "${targetFile.name}.part")

        storageHelper.markCacheActive(session.projectKey)
        try {
            when (format) {
                ExportFormat.WAV -> writeWav(session, plan, partFile, onProgress)
                ExportFormat.M4A -> writeM4a(session, plan, partFile, onProgress)
            }

            if (targetFile.exists()) targetFile.delete()
            if (!partFile.renameTo(targetFile)) {
                partFile.delete()
                return@withContext ExportOutcome.Error(AudioError.VerifyFailed)
            }

            // Section 5.6: Mandatory post-export verification before reporting success
            onVerifying()
            val verified = verifyExportedFile(
                file = targetFile,
                format = format,
                expectedSampleRate = sr,
                expectedChannels = ch,
                expectedFrames = plan.keptFrames
            )
            if (!verified) {
                targetFile.delete()
                return@withContext ExportOutcome.Error(AudioError.VerifyFailed)
            }

            val finalDurationMs = (plan.keptFrames * 1000L) / sr.toLong()
            ExportOutcome.Success(
                ExportedAudioResult(
                    outputFile = targetFile,
                    format = format,
                    durationMs = finalDurationMs,
                    fileSizeBytes = targetFile.length(),
                    keptFrames = plan.keptFrames,
                    removedFrames = plan.removedFrames,
                    segmentsCut = plan.finalCuts.size
                )
            )
        } catch (ce: CancellationException) {
            partFile.delete()
            targetFile.delete()
            throw ce
        } catch (_: Exception) {
            partFile.delete()
            targetFile.delete()
            ExportOutcome.Error(
                if (format == ExportFormat.M4A) AudioError.EncoderUnavailable else AudioError.VerifyFailed
            )
        } finally {
            storageHelper.unmarkCacheActive(session.projectKey)
        }
    }

    private suspend fun writeWav(
        session: CachedAudioSession,
        plan: CutPlan,
        partFile: File,
        onProgress: (Long, Long) -> Unit
    ) {
        val sr = session.index.sampleRate
        val ch = session.index.channelCount
        val totalAudioFrames = session.index.totalFrames
        val fadeFrames = PcmFader.fadeFramesFor(sr)
        val dataBytes = plan.keptFrames * ch.toLong() * 2L
        require(dataBytes <= WavHeader.MAX_RIFF_DATA_BYTES)

        val shortBuf = ShortArray(CHUNK_FRAMES * ch)
        val byteBuf = ByteArray(CHUNK_FRAMES * ch * 2)
        var framesWritten = 0L

        BufferedOutputStream(FileOutputStream(partFile), 65_536).use { out ->
            // Placeholder 44-byte header
            out.write(ByteArray(WavHeader.HEADER_SIZE))

            for (seg in plan.keptRanges) {
                val fadeIn = seg.start > 0L
                val fadeOut = seg.end < totalAudioFrames
                var offset = 0L
                while (offset < seg.length) {
                    coroutineContext.ensureActive()
                    val toRead = min(CHUNK_FRAMES.toLong(), seg.length - offset).toInt()
                    val read = session.readFrames(seg.start + offset, toRead, shortBuf)
                    if (read <= 0) break

                    PcmFader.applyChunkFades(
                        chunk = shortBuf,
                        chunkFrameCount = read,
                        channelCount = ch,
                        offsetInSegment = offset,
                        segmentTotalFrames = seg.length,
                        fadeIn = fadeIn,
                        fadeOut = fadeOut,
                        fadeFrames = fadeFrames
                    )

                    var b = 0
                    val sampleCount = read * ch
                    for (i in 0 until sampleCount) {
                        val s = shortBuf[i].toInt()
                        byteBuf[b++] = (s and 0xFF).toByte()
                        byteBuf[b++] = ((s ushr 8) and 0xFF).toByte()
                    }
                    out.write(byteBuf, 0, sampleCount * 2)
                    offset += read.toLong()
                    framesWritten += read.toLong()
                    onProgress(framesWritten, plan.keptFrames)
                }
            }
            out.flush()
        }

        // Write exact final RIFF/WAVE header
        val exactDataBytes = framesWritten * ch.toLong() * 2L
        RandomAccessFile(partFile, "rw").use { raf ->
            raf.seek(0L)
            raf.write(WavHeader.build(sr, ch, exactDataBytes))
        }
    }

    private suspend fun writeM4a(
        session: CachedAudioSession,
        plan: CutPlan,
        partFile: File,
        onProgress: (Long, Long) -> Unit
    ) {
        val sr = session.index.sampleRate
        val ch = session.index.channelCount
        val totalAudioFrames = session.index.totalFrames
        val fadeFrames = PcmFader.fadeFramesFor(sr)
        val bitrate = if (ch >= 2) 128_000 else 96_000

        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sr, ch).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, CHUNK_FRAMES * ch * 2)
        }

        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var muxerTrackIdx = -1

        try {
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()

            muxer = MediaMuxer(partFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val bufferInfo = MediaCodec.BufferInfo()
            val shortBuf = ShortArray(CHUNK_FRAMES * ch)

            var totalFramesSubmitted = 0L
            var segIdx = 0
            var offsetInSeg = 0L
            var inputEosSent = false
            var outputEosSeen = false

            while (!outputEosSeen) {
                coroutineContext.ensureActive()

                if (!inputEosSent) {
                    val inIdx = encoder.dequeueInputBuffer(CODEC_TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = encoder.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            inBuf.clear()
                            while (segIdx < plan.keptRanges.size && offsetInSeg >= plan.keptRanges[segIdx].length) {
                                segIdx++
                                offsetInSeg = 0L
                            }
                            if (segIdx >= plan.keptRanges.size) {
                                val eosPts = (totalFramesSubmitted * 1_000_000L) / sr.toLong()
                                encoder.queueInputBuffer(
                                    inIdx, 0, 0, eosPts, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputEosSent = true
                            } else {
                                val seg = plan.keptRanges[segIdx]
                                val maxFramesByBuf = inBuf.remaining() / (ch * 2)
                                val toRead = min(
                                    min(CHUNK_FRAMES.toLong(), maxFramesByBuf.toLong()),
                                    seg.length - offsetInSeg
                                ).toInt()
                                val read = session.readFrames(seg.start + offsetInSeg, toRead, shortBuf)
                                if (read > 0) {
                                    PcmFader.applyChunkFades(
                                        chunk = shortBuf,
                                        chunkFrameCount = read,
                                        channelCount = ch,
                                        offsetInSegment = offsetInSeg,
                                        segmentTotalFrames = seg.length,
                                        fadeIn = seg.start > 0L,
                                        fadeOut = seg.end < totalAudioFrames,
                                        fadeFrames = fadeFrames
                                    )
                                    val sampleCount = read * ch
                                    for (i in 0 until sampleCount) {
                                        val s = shortBuf[i].toInt()
                                        inBuf.put((s and 0xFF).toByte())
                                        inBuf.put(((s ushr 8) and 0xFF).toByte())
                                    }
                                    val pts = (totalFramesSubmitted * 1_000_000L) / sr.toLong()
                                    encoder.queueInputBuffer(inIdx, 0, sampleCount * 2, pts, 0)
                                    offsetInSeg += read.toLong()
                                    totalFramesSubmitted += read.toLong()
                                    onProgress(totalFramesSubmitted, plan.keptFrames)
                                } else {
                                    segIdx++
                                    offsetInSeg = 0L
                                    encoder.queueInputBuffer(inIdx, 0, 0, 0L, 0)
                                }
                            }
                        }
                    }
                }

                // Drain encoded AAC packets
                var draining = true
                while (draining) {
                    val outIdx = encoder.dequeueOutputBuffer(bufferInfo, CODEC_TIMEOUT_US)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> draining = false
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                muxerTrackIdx = muxer.addTrack(encoder.outputFormat)
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            val outBuf = encoder.getOutputBuffer(outIdx)
                            val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                            if (!isConfig && bufferInfo.size > 0 && outBuf != null && muxerStarted) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                muxer.writeSampleData(muxerTrackIdx, outBuf, bufferInfo)
                            }
                            encoder.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputEosSeen = true
                                draining = false
                            }
                        }
                    }
                }
            }
        } finally {
            try {
                encoder?.stop()
            } catch (_: Exception) {
            }
            try {
                encoder?.release()
            } catch (_: Exception) {
            }
            if (muxerStarted) {
                try {
                    muxer?.stop()
                } catch (_: Exception) {
                }
            }
            try {
                muxer?.release()
            } catch (_: Exception) {
            }
        }
    }

    /** Section 5.6: Re-open output with MediaExtractor and verify header, track, rate, channels, duration. */
    private fun verifyExportedFile(
        file: File,
        format: ExportFormat,
        expectedSampleRate: Int,
        expectedChannels: Int,
        expectedFrames: Long
    ): Boolean {
        if (!file.exists() || file.length() <= 0L) return false

        if (format == ExportFormat.WAV) {
            if (file.length() < WavHeader.HEADER_SIZE) return false
            val headerBytes = ByteArray(WavHeader.HEADER_SIZE)
            RandomAccessFile(file, "r").use { raf ->
                if (raf.read(headerBytes) != WavHeader.HEADER_SIZE) return false
            }
            val parsed = WavHeader.parse(headerBytes) ?: return false
            if (parsed.sampleRate != expectedSampleRate || parsed.channelCount != expectedChannels) return false
            if (parsed.totalFrames != expectedFrames) return false
            if (file.length() != WavHeader.HEADER_SIZE + parsed.dataBytes) return false
        }

        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            val trackIdx = AudioMetadataReader.findFirstAudioTrack(extractor)
            if (trackIdx < 0) return false
            val mf = extractor.getTrackFormat(trackIdx)
            val sr = if (mf.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                mf.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else -1
            val ch = if (mf.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                mf.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else -1
            val durationMs = if (mf.containsKey(MediaFormat.KEY_DURATION)) {
                mf.getLong(MediaFormat.KEY_DURATION) / 1000L
            } else -1L

            if (sr != expectedSampleRate || ch != expectedChannels) return false
            val expectedDurationMs = (expectedFrames * 1000L) / expectedSampleRate.toLong()
            val toleranceMs = if (format == ExportFormat.WAV) 20L else VERIFY_M4A_TOLERANCE_MS
            durationMs >= 0L && abs(durationMs - expectedDurationMs) <= toleranceMs
        } catch (_: Exception) {
            false
        } finally {
            try {
                extractor.release()
            } catch (_: Exception) {
            }
        }
    }
}
