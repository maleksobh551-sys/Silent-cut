package com.example.core.media

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioRecordingConfiguration
import android.media.MediaRecorder
import android.os.Build
import com.example.core.dsp.AudioError
import com.example.core.dsp.AudioLimits
import com.example.core.dsp.WavHeader
import com.example.core.dsp.WindowAnalyzer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import kotlin.math.min

enum class RecorderStatus {
    IDLE,
    RECORDING,
    PAUSED,
    SAVED
}

data class RecorderSnapshot(
    val status: RecorderStatus = RecorderStatus.IDLE,
    val totalFramesWritten: Long = 0L,
    val sampleRate: Int = 48_000,
    val currentDb: Float = -120f,
    val livePeaks: List<Float> = emptyList(),
    val micSilenced: Boolean = false,
    val limitReached: Boolean = false,
    val savedFile: File? = null,
    val error: AudioError? = null
) {
    val elapsedMs: Long get() = (totalFramesWritten * 1000L) / sampleRate.toLong()
}

/**
 * Offline 48 kHz mono 16-bit WAV AudioRecord engine (Section 5.7, D10).
 * - No NoiseSuppressor / AGC.
 * - Pause stops and releases AudioRecord; Resume appends sequentially to the same .part file.
 * - Exact frame counter stops at 3600 * 48_000 frames (D01).
 * - API 29+ AudioRecordingCallback detects mic silencing by calls/other apps.
 * - Live waveform bars computed strictly from real PCM samples.
 */
class AudioRecorderEngine(
    private val context: Context,
    private val storageHelper: StorageHelper
) {
    companion object {
        const val SAMPLE_RATE = 48_000
        const val CHANNEL_COUNT = 1
        private const val MAX_LIVE_BARS = 80
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(RecorderSnapshot())
    val state: StateFlow<RecorderSnapshot> = _state.asStateFlow()

    private var activePartFile: File? = null
    private var captureJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var recordingCallback: AudioManager.AudioRecordingCallback? = null

    @SuppressLint("MissingPermission")
    fun startNew(): Boolean {
        stopInternalCapture()
        val available = storageHelper.availableFilesBytes()
        val minNeeded = AudioLimits.MIN_FREE_SPACE_BUFFER_BYTES
        if (available < minNeeded) {
            _state.update { it.copy(error = AudioError.NoSpace(minNeeded, available)) }
            return false
        }

        val partFile = storageHelper.createRecordingPartFile()
        try {
            FileOutputStream(partFile).use { fos ->
                fos.write(ByteArray(WavHeader.HEADER_SIZE))
            }
        } catch (_: Exception) {
            _state.update { it.copy(error = AudioError.RecordFailed) }
            return false
        }

        activePartFile = partFile
        _state.value = RecorderSnapshot(
            status = RecorderStatus.RECORDING,
            totalFramesWritten = 0L,
            sampleRate = SAMPLE_RATE,
            livePeaks = emptyList(),
            savedFile = null,
            error = null
        )
        return beginCaptureLoop(partFile, appendMode = true)
    }

    @SuppressLint("MissingPermission")
    fun resume(): Boolean {
        val partFile = activePartFile ?: return false
        if (_state.value.status != RecorderStatus.PAUSED) return false
        if (_state.value.totalFramesWritten >= AudioLimits.maxRecordingFrames(SAMPLE_RATE)) {
            return false
        }
        _state.update { it.copy(status = RecorderStatus.RECORDING, micSilenced = false, error = null) }
        return beginCaptureLoop(partFile, appendMode = true)
    }

    fun pause() {
        if (_state.value.status != RecorderStatus.RECORDING) return
        stopInternalCapture()
        _state.update { it.copy(status = RecorderStatus.PAUSED, currentDb = -120f) }
    }

    fun finishAndSave(): File? {
        stopInternalCapture()
        val partFile = activePartFile ?: return null
        activePartFile = null

        val frames = _state.value.totalFramesWritten
        if (frames <= 0L || !partFile.exists()) {
            partFile.delete()
            _state.value = RecorderSnapshot(status = RecorderStatus.IDLE)
            return null
        }

        val dataBytes = frames * CHANNEL_COUNT.toLong() * 2L
        return try {
            RandomAccessFile(partFile, "rw").use { raf ->
                raf.setLength(WavHeader.HEADER_SIZE + dataBytes)
                raf.seek(0L)
                raf.write(WavHeader.build(SAMPLE_RATE, CHANNEL_COUNT, dataBytes))
            }
            val finalFile = File(partFile.parentFile, partFile.name.removeSuffix(".part"))
            if (partFile.renameTo(finalFile)) {
                _state.update {
                    it.copy(
                        status = RecorderStatus.SAVED,
                        savedFile = finalFile,
                        currentDb = -120f
                    )
                }
                finalFile
            } else {
                _state.update { it.copy(error = AudioError.RecordFailed) }
                null
            }
        } catch (_: Exception) {
            _state.update { it.copy(error = AudioError.RecordFailed) }
            null
        }
    }

    fun discard() {
        stopInternalCapture()
        activePartFile?.delete()
        activePartFile = null
        _state.value = RecorderSnapshot(status = RecorderStatus.IDLE)
    }

    fun resetToIdle() {
        stopInternalCapture()
        activePartFile = null
        _state.value = RecorderSnapshot(status = RecorderStatus.IDLE)
    }

    @SuppressLint("MissingPermission")
    private fun beginCaptureLoop(partFile: File, appendMode: Boolean): Boolean {
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) {
            _state.update { it.copy(status = RecorderStatus.PAUSED, error = AudioError.RecordFailed) }
            return false
        }

        val bufferBytes = (minBuf * 2).coerceAtLeast(SAMPLE_RATE / 10 * 2)
        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferBytes
            )
        } catch (_: SecurityException) {
            _state.update { it.copy(status = RecorderStatus.IDLE, error = AudioError.PermissionDenied) }
            return false
        } catch (_: Exception) {
            _state.update { it.copy(status = RecorderStatus.PAUSED, error = AudioError.RecordFailed) }
            return false
        }

        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            _state.update { it.copy(status = RecorderStatus.PAUSED, error = AudioError.RecordFailed) }
            return false
        }

        audioRecord = record
        registerSilenceCallback(record.audioSessionId)

        captureJob = scope.launch {
            val maxFrames = AudioLimits.maxRecordingFrames(SAMPLE_RATE)
            val shortChunk = ShortArray(2400) // 50ms at 48kHz
            val byteChunk = ByteArray(shortChunk.size * 2)

            try {
                record.startRecording()
                FileOutputStream(partFile, appendMode).use { fos ->
                    while (isActive && _state.value.status == RecorderStatus.RECORDING) {
                        val currentFrames = _state.value.totalFramesWritten
                        val remaining = maxFrames - currentFrames
                        if (remaining <= 0L) {
                            _state.update { it.copy(limitReached = true) }
                            break
                        }

                        val toRead = min(shortChunk.size.toLong(), remaining).toInt()
                        val read = record.read(shortChunk, 0, toRead)
                        if (read < 0) {
                            _state.update { it.copy(error = AudioError.RecordFailed) }
                            break
                        }
                        if (read == 0) continue

                        var b = 0
                        for (i in 0 until read) {
                            val s = shortChunk[i].toInt()
                            byteChunk[b++] = (s and 0xFF).toByte()
                            byteChunk[b++] = ((s ushr 8) and 0xFF).toByte()
                        }
                        fos.write(byteChunk, 0, read * 2)

                        val db = WindowAnalyzer.computeWindowDb(shortChunk, 0, read, CHANNEL_COUNT)
                        val normPeak = ((db + 60f) / 60f).coerceIn(0.05f, 1f)

                        _state.update { snap ->
                            val updatedBars = (snap.livePeaks + normPeak).takeLast(MAX_LIVE_BARS)
                            snap.copy(
                                totalFramesWritten = snap.totalFramesWritten + read.toLong(),
                                currentDb = db,
                                livePeaks = updatedBars
                            )
                        }
                    }
                    fos.flush()
                }
            } catch (_: Exception) {
                _state.update { it.copy(error = AudioError.RecordFailed) }
            } finally {
                unregisterSilenceCallback()
                try {
                    if (record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        record.stop()
                    }
                } catch (_: Exception) {
                }
                try {
                    record.release()
                } catch (_: Exception) {
                }
                if (audioRecord === record) {
                    audioRecord = null
                }
                if (_state.value.limitReached && _state.value.status == RecorderStatus.RECORDING) {
                    finishAndSave()
                } else if (_state.value.error != null && _state.value.status == RecorderStatus.RECORDING) {
                    _state.update { it.copy(status = RecorderStatus.PAUSED) }
                }
            }
        }
        return true
    }

    private fun registerSilenceCallback(audioSessionId: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val cb = object : AudioManager.AudioRecordingCallback() {
            override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>) {
                val mine = configs.firstOrNull { it.clientAudioSessionId == audioSessionId }
                if (mine != null && mine.isClientSilenced && _state.value.status == RecorderStatus.RECORDING) {
                    pause()
                    _state.update {
                        it.copy(
                            micSilenced = true,
                            error = AudioError.MicSilenced
                        )
                    }
                }
            }
        }
        recordingCallback = cb
        am.registerAudioRecordingCallback(cb, null)
    }

    private fun unregisterSilenceCallback() {
        val cb = recordingCallback ?: return
        recordingCallback = null
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        try {
            am.unregisterAudioRecordingCallback(cb)
        } catch (_: Exception) {
        }
    }

    private fun stopInternalCapture() {
        unregisterSilenceCallback()
        captureJob?.cancel()
        captureJob = null
        audioRecord?.let { rec ->
            try {
                if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    rec.stop()
                }
            } catch (_: Exception) {
            }
            try {
                rec.release()
            } catch (_: Exception) {
            }
        }
        audioRecord = null
    }
}
