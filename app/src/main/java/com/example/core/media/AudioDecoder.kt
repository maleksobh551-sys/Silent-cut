package com.example.core.media

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.example.core.dsp.AudioError
import com.example.core.dsp.AudioLimits
import com.example.core.dsp.WindowAnalyzer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

sealed class DecodeResult {
    data class Success(val session: CachedAudioSession) : DecodeResult()
    data class Error(val error: AudioError) : DecodeResult()
}

/**
 * Streaming MediaExtractor + MediaCodec decoder to 16-bit Little-Endian PCM cache (Section 5.3, D01, D02).
 * - Never modifies original file.
 * - Uses direct extractor fast-path for uncompressed audio/raw (WAV) so WAV files and recordings
 *   decode reliably on every Android device/emulator without requiring a raw MediaCodec.
 * - For compressed audio (MP3, M4A/AAC, HE-AAC, OGG, FLAC), takes final sampleRate, channelCount,
 *   and PCM encoding from INFO_OUTPUT_FORMAT_CHANGED.
 * - Handles PCM_16BIT and PCM_FLOAT (clamped to Short), split frame remainders, EOS draining, and 10s watchdog.
 */
class AudioDecoder(
    private val context: Context,
    private val storageHelper: StorageHelper
) {
    companion object {
        private const val WATCHDOG_TIMEOUT_MS = 10_000L
        private const val CODEC_TIMEOUT_US = 10_000L
    }

    suspend fun decodeToCache(
        sourceUri: Uri,
        projectKey: String,
        onProgress: (framesDone: Long, estimatedTotalFrames: Long?) -> Unit = { _, _ -> }
    ): DecodeResult = withContext(Dispatchers.IO) {
        val pcmTarget = storageHelper.pcmFileFor(projectKey)
        val idxTarget = storageHelper.indexFileFor(projectKey)

        // Reuse valid cache if present
        if (pcmTarget.exists() && idxTarget.exists()) {
            val cachedIdx = AnalysisIndexSerializer.read(idxTarget)
            if (cachedIdx != null && pcmTarget.length() == cachedIdx.totalFrames * cachedIdx.channelCount * 2L) {
                return@withContext DecodeResult.Success(
                    CachedAudioSession(projectKey, pcmTarget, cachedIdx)
                )
            }
        }

        storageHelper.markCacheActive(projectKey)
        val partPcm = File(pcmTarget.parentFile, "${pcmTarget.name}.part")
        var extractor: MediaExtractor? = null
        var codec: MediaCodec? = null

        try {
            extractor = MediaExtractor()
            if (sourceUri.scheme == "file") {
                val path = sourceUri.path ?: return@withContext DecodeResult.Error(AudioError.AccessLost)
                val f = File(path)
                if (!f.exists()) return@withContext DecodeResult.Error(AudioError.AccessLost)
                extractor.setDataSource(f.absolutePath)
            } else {
                val afd = context.contentResolver.openAssetFileDescriptor(sourceUri, "r")
                    ?: return@withContext DecodeResult.Error(AudioError.AccessLost)
                afd.use {
                    extractor.setDataSource(it.fileDescriptor, it.startOffset, it.length)
                }
            }

            val trackIndex = AudioMetadataReader.findFirstAudioTrack(extractor)
            if (trackIndex < 0) {
                return@withContext DecodeResult.Error(AudioError.CorruptOrEmpty)
            }
            extractor.selectTrack(trackIndex)
            val inputFormat = extractor.getTrackFormat(trackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)
                ?: return@withContext DecodeResult.Error(AudioError.UnsupportedCodec("unknown"))

            val initialSr = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else 44_100
            val initialCh = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else 1
            val durationUs = if (inputFormat.containsKey(MediaFormat.KEY_DURATION)) {
                inputFormat.getLong(MediaFormat.KEY_DURATION)
            } else 0L

            if (durationUs > (AudioLimits.MAX_DURATION_MS + AudioLimits.MAX_DECODED_OVERFLOW_MS) * 1000L) {
                return@withContext DecodeResult.Error(AudioError.TooLong)
            }
            if (!AudioLimits.isLayoutSupported(initialSr, initialCh)) {
                return@withContext DecodeResult.Error(
                    AudioError.UnsupportedLayout("${initialCh}ch / ${initialSr}Hz")
                )
            }

            // Storage pre-check (Section 5.8)
            val estimatedFrames = if (durationUs > 0L) {
                (durationUs * initialSr.toLong()) / 1_000_000L
            } else {
                AudioLimits.MAX_DURATION_SECONDS * initialSr.toLong()
            }
            val requiredBytes = AudioLimits.requiredProcessingBytes(estimatedFrames, initialCh)
            val availableBytes = storageHelper.availableCacheBytes()
            if (availableBytes < requiredBytes) {
                return@withContext DecodeResult.Error(AudioError.NoSpace(requiredBytes, availableBytes))
            }

            // Fast-path for uncompressed audio/raw (WAV): read raw PCM directly from MediaExtractor
            if (mime.equals(MediaFormat.MIMETYPE_AUDIO_RAW, ignoreCase = true)) {
                val rawPcmEncoding = if (inputFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                    inputFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                } else AudioFormat.ENCODING_PCM_16BIT

                if (rawPcmEncoding != AudioFormat.ENCODING_PCM_16BIT &&
                    rawPcmEncoding != AudioFormat.ENCODING_PCM_FLOAT &&
                    rawPcmEncoding != AudioFormat.ENCODING_PCM_8BIT
                ) {
                    return@withContext DecodeResult.Error(
                        AudioError.UnsupportedCodec("Raw PCM encoding $rawPcmEncoding")
                    )
                }

                val rawIndex = decodeRawFromExtractor(
                    extractor = extractor,
                    sampleRate = initialSr,
                    channelCount = initialCh,
                    pcmEncoding = rawPcmEncoding,
                    durationUs = durationUs,
                    partPcm = partPcm,
                    onProgress = onProgress
                ) ?: return@withContext DecodeResult.Error(AudioError.TooLong)

                if (rawIndex.totalFrames <= 0L) {
                    partPcm.delete()
                    return@withContext DecodeResult.Error(AudioError.CorruptOrEmpty)
                }
                if (pcmTarget.exists()) pcmTarget.delete()
                if (!partPcm.renameTo(pcmTarget)) {
                    partPcm.delete()
                    return@withContext DecodeResult.Error(AudioError.CorruptOrEmpty)
                }
                AnalysisIndexSerializer.write(idxTarget, rawIndex)
                return@withContext DecodeResult.Success(CachedAudioSession(projectKey, pcmTarget, rawIndex))
            }

            // Standard MediaCodec path for compressed formats (MP3, M4A/AAC, HE-AAC, OGG, FLAC, etc.)
            codec = try {
                MediaCodec.createDecoderByType(mime)
            } catch (_: Exception) {
                return@withContext DecodeResult.Error(AudioError.UnsupportedCodec(mime))
            }
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            var activeSampleRate = initialSr
            var activeChannels = initialCh
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT
            var analyzer: WindowAnalyzer? = null
            var totalDecodedFrames = 0L
            var leftoverBytes = ByteArray(0)

            var inputEosSent = false
            var outputEosSeen = false
            var lastProgressMs = System.currentTimeMillis()
            val bufferInfo = MediaCodec.BufferInfo()

            BufferedOutputStream(FileOutputStream(partPcm), 65_536).use { pcmOut ->
                val outByteScratch = ByteArray(65_536)

                while (!outputEosSeen) {
                    coroutineContext.ensureActive()

                    if (System.currentTimeMillis() - lastProgressMs > WATCHDOG_TIMEOUT_MS) {
                        return@withContext DecodeResult.Error(AudioError.CorruptOrEmpty)
                    }

                    // Feed input buffer
                    if (!inputEosSent) {
                        val inIdx = codec.dequeueInputBuffer(CODEC_TIMEOUT_US)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)
                            if (inBuf != null) {
                                val sampleSize = extractor.readSampleData(inBuf, 0)
                                if (sampleSize < 0) {
                                    codec.queueInputBuffer(
                                        inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                    )
                                    inputEosSent = true
                                } else {
                                    val pts = extractor.sampleTime.coerceAtLeast(0L)
                                    codec.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                                    extractor.advance()
                                    lastProgressMs = System.currentTimeMillis()
                                }
                            }
                        }
                    }

                    // Drain output buffer
                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, CODEC_TIMEOUT_US)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outFormat = codec.outputFormat
                            activeSampleRate = if (outFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                outFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            } else activeSampleRate
                            activeChannels = if (outFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                outFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            } else activeChannels
                            pcmEncoding = if (outFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                                outFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                            } else AudioFormat.ENCODING_PCM_16BIT

                            if (!AudioLimits.isLayoutSupported(activeSampleRate, activeChannels)) {
                                return@withContext DecodeResult.Error(
                                    AudioError.UnsupportedLayout("${activeChannels}ch / ${activeSampleRate}Hz")
                                )
                            }
                            if (pcmEncoding != AudioFormat.ENCODING_PCM_16BIT &&
                                pcmEncoding != AudioFormat.ENCODING_PCM_FLOAT
                            ) {
                                return@withContext DecodeResult.Error(
                                    AudioError.UnsupportedCodec("PCM encoding $pcmEncoding")
                                )
                            }
                            if (analyzer == null) {
                                analyzer = WindowAnalyzer(activeSampleRate, activeChannels)
                            }
                            lastProgressMs = System.currentTimeMillis()
                        }

                        outIdx >= 0 -> {
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && bufferInfo.size > 0) {
                                val currentAnalyzer = analyzer
                                    ?: WindowAnalyzer(activeSampleRate, activeChannels).also { analyzer = it }

                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)

                                val rawChunk = ByteArray(bufferInfo.size)
                                outBuf.get(rawChunk)

                                val combined = if (leftoverBytes.isNotEmpty()) {
                                    ByteArray(leftoverBytes.size + rawChunk.size).also {
                                        leftoverBytes.copyInto(it, 0)
                                        rawChunk.copyInto(it, leftoverBytes.size)
                                    }
                                } else rawChunk

                                val bytesPerSampleIn = if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) 4 else 2
                                val frameBytesIn = activeChannels * bytesPerSampleIn
                                val completeFrames = combined.size / frameBytesIn
                                val consumedBytes = completeFrames * frameBytesIn
                                val remainder = combined.size - consumedBytes
                                leftoverBytes = if (remainder > 0) {
                                    combined.copyOfRange(consumedBytes, combined.size)
                                } else ByteArray(0)

                                if (completeFrames > 0) {
                                    totalDecodedFrames += completeFrames.toLong()
                                    if (totalDecodedFrames > AudioLimits.maxAllowedDecodedFrames(activeSampleRate)) {
                                        return@withContext DecodeResult.Error(AudioError.TooLong)
                                    }

                                    val shortCount = completeFrames * activeChannels
                                    val pcmShorts = ShortArray(shortCount)
                                    val nativeOrderBuf = ByteBuffer.wrap(combined, 0, consumedBytes)
                                        .order(ByteOrder.nativeOrder())

                                    if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                                        for (i in 0 until shortCount) {
                                            val f = nativeOrderBuf.float.coerceIn(-1.0f, 1.0f)
                                            pcmShorts[i] = (f * 32767.0f).roundToInt()
                                                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                                                .toShort()
                                        }
                                    } else {
                                        for (i in 0 until shortCount) {
                                            pcmShorts[i] = nativeOrderBuf.short
                                        }
                                    }

                                    currentAnalyzer.feed(pcmShorts, shortCount)
                                    writeShortsLittleEndian(pcmShorts, shortCount, pcmOut, outByteScratch)

                                    val estTotal = if (durationUs > 0L) {
                                        (durationUs * activeSampleRate.toLong()) / 1_000_000L
                                    } else null
                                    onProgress(totalDecodedFrames, estTotal)
                                    lastProgressMs = System.currentTimeMillis()
                                }
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputEosSeen = true
                            }
                        }
                    }
                }
            }

            val finalAnalyzer = analyzer
            if (totalDecodedFrames <= 0L || finalAnalyzer == null) {
                partPcm.delete()
                return@withContext DecodeResult.Error(AudioError.CorruptOrEmpty)
            }

            val index = finalAnalyzer.finish()
            if (pcmTarget.exists()) pcmTarget.delete()
            if (!partPcm.renameTo(pcmTarget)) {
                partPcm.delete()
                return@withContext DecodeResult.Error(AudioError.CorruptOrEmpty)
            }
            AnalysisIndexSerializer.write(idxTarget, index)

            DecodeResult.Success(CachedAudioSession(projectKey, pcmTarget, index))
        } catch (ce: CancellationException) {
            partPcm.delete()
            throw ce
        } catch (_: SecurityException) {
            partPcm.delete()
            DecodeResult.Error(AudioError.AccessLost)
        } catch (_: FileNotFoundException) {
            partPcm.delete()
            DecodeResult.Error(AudioError.AccessLost)
        } catch (_: Exception) {
            partPcm.delete()
            DecodeResult.Error(AudioError.CorruptOrEmpty)
        } finally {
            try {
                codec?.stop()
            } catch (_: Exception) {
            }
            try {
                codec?.release()
            } catch (_: Exception) {
            }
            try {
                extractor?.release()
            } catch (_: Exception) {
            }
            storageHelper.unmarkCacheActive(projectKey)
        }
    }

    /** Direct extractor decode for uncompressed WAV/PCM tracks. Returns null if > 60 min limit. */
    private suspend fun decodeRawFromExtractor(
        extractor: MediaExtractor,
        sampleRate: Int,
        channelCount: Int,
        pcmEncoding: Int,
        durationUs: Long,
        partPcm: File,
        onProgress: (Long, Long?) -> Unit
    ): com.example.core.dsp.AnalysisIndex? {
        val analyzer = WindowAnalyzer(sampleRate, channelCount)
        val bytesPerSampleIn = when (pcmEncoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> 4
            AudioFormat.ENCODING_PCM_8BIT -> 1
            else -> 2
        }
        val frameBytesIn = channelCount * bytesPerSampleIn
        val readBuf = ByteBuffer.allocate(65_536)
        val outByteScratch = ByteArray(65_536)
        var leftoverBytes = ByteArray(0)
        var totalDecodedFrames = 0L
        val maxAllowed = AudioLimits.maxAllowedDecodedFrames(sampleRate)
        val estTotal = if (durationUs > 0L) (durationUs * sampleRate.toLong()) / 1_000_000L else null

        BufferedOutputStream(FileOutputStream(partPcm), 65_536).use { pcmOut ->
            while (true) {
                coroutineContext.ensureActive()
                readBuf.clear()
                val sampleSize = extractor.readSampleData(readBuf, 0)
                if (sampleSize < 0) break
                if (sampleSize == 0) {
                    if (!extractor.advance()) break
                    continue
                }

                val rawChunk = ByteArray(sampleSize)
                readBuf.position(0)
                readBuf.get(rawChunk)

                val combined = if (leftoverBytes.isNotEmpty()) {
                    ByteArray(leftoverBytes.size + rawChunk.size).also {
                        leftoverBytes.copyInto(it, 0)
                        rawChunk.copyInto(it, leftoverBytes.size)
                    }
                } else rawChunk

                val completeFrames = combined.size / frameBytesIn
                val consumedBytes = completeFrames * frameBytesIn
                val remainder = combined.size - consumedBytes
                leftoverBytes = if (remainder > 0) {
                    combined.copyOfRange(consumedBytes, combined.size)
                } else ByteArray(0)

                if (completeFrames > 0) {
                    totalDecodedFrames += completeFrames.toLong()
                    if (totalDecodedFrames > maxAllowed) {
                        partPcm.delete()
                        return null
                    }
                    val shortCount = completeFrames * channelCount
                    val pcmShorts = ShortArray(shortCount)
                    val leBuf = ByteBuffer.wrap(combined, 0, consumedBytes).order(ByteOrder.LITTLE_ENDIAN)

                    when (pcmEncoding) {
                        AudioFormat.ENCODING_PCM_FLOAT -> {
                            for (i in 0 until shortCount) {
                                val f = leBuf.float.coerceIn(-1.0f, 1.0f)
                                pcmShorts[i] = (f * 32767.0f).roundToInt()
                                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                                    .toShort()
                            }
                        }
                        AudioFormat.ENCODING_PCM_8BIT -> {
                            for (i in 0 until shortCount) {
                                val unsigned = combined[i].toInt() and 0xFF
                                pcmShorts[i] = ((unsigned - 128) shl 8).toShort()
                            }
                        }
                        else -> {
                            for (i in 0 until shortCount) {
                                pcmShorts[i] = leBuf.short
                            }
                        }
                    }

                    analyzer.feed(pcmShorts, shortCount)
                    writeShortsLittleEndian(pcmShorts, shortCount, pcmOut, outByteScratch)
                    onProgress(totalDecodedFrames, estTotal)
                }
                if (!extractor.advance()) break
            }
        }
        return analyzer.finish()
    }

    private fun writeShortsLittleEndian(
        shorts: ShortArray,
        count: Int,
        out: BufferedOutputStream,
        scratch: ByteArray
    ) {
        var idx = 0
        while (idx < count) {
            val maxShorts = scratch.size / 2
            val chunk = (count - idx).coerceAtMost(maxShorts)
            var b = 0
            for (i in 0 until chunk) {
                val s = shorts[idx + i].toInt()
                scratch[b++] = (s and 0xFF).toByte()
                scratch[b++] = ((s ushr 8) and 0xFF).toByte()
            }
            out.write(scratch, 0, chunk * 2)
            idx += chunk
        }
    }
}
