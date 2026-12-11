package com.example.core.media

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import com.example.core.dsp.FrameRange
import com.example.core.dsp.PcmFader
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
import kotlin.math.min

enum class PlaybackMode {
    ORIGINAL,
    PREVIEW_CUT,
    SEGMENT_ONLY
}

data class PlaybackState(
    val isPlaying: Boolean = false,
    val currentFrame: Long = 0L,
    val totalFrames: Long = 0L,
    val sampleRate: Int = 48_000,
    val mode: PlaybackMode = PlaybackMode.ORIGINAL
) {
    val currentMs: Long get() = if (sampleRate > 0) (currentFrame * 1000L) / sampleRate else 0L
    val totalMs: Long get() = if (sampleRate > 0) (totalFrames * 1000L) / sampleRate else 0L
}

/**
 * Sample-accurate AudioTrack player over PcmCache (Section 5.9, D12).
 * Supports original playback, Preview Cut (skips all cut ranges with 5ms fades),
 * and single silence-segment auditioning.
 */
class PcmAudioPlayer(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private var playJob: Job? = null
    private var audioTrack: AudioTrack? = null
    private var focusRequest: AudioFocusRequest? = null
    private var noisyReceiverRegistered = false

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                pause()
            }
        }
    }

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change == AudioManager.AUDIOFOCUS_LOSS ||
            change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
        ) {
            pause()
        }
    }

    fun loadSession(session: CachedAudioSession) {
        pause()
        _state.value = PlaybackState(
            isPlaying = false,
            currentFrame = 0L,
            totalFrames = session.index.totalFrames,
            sampleRate = session.index.sampleRate,
            mode = PlaybackMode.ORIGINAL
        )
    }

    fun seekTo(frame: Long) {
        val total = _state.value.totalFrames
        _state.update { it.copy(currentFrame = frame.coerceIn(0L, total)) }
    }

    fun playOriginal(session: CachedAudioSession, startFrame: Long = _state.value.currentFrame) {
        val clampedStart = if (startFrame >= session.index.totalFrames) 0L else startFrame.coerceAtLeast(0L)
        playRanges(
            session = session,
            ranges = listOf(FrameRange(clampedStart, session.index.totalFrames)),
            mode = PlaybackMode.ORIGINAL,
            applySpliceFades = false
        )
    }

    fun playPreviewCut(
        session: CachedAudioSession,
        keptRanges: List<FrameRange>,
        startFrame: Long = _state.value.currentFrame
    ) {
        if (keptRanges.isEmpty()) return
        val effectiveStart = if (startFrame >= keptRanges.last().end) 0L else startFrame.coerceAtLeast(0L)
        val sliced = keptRanges.mapNotNull { seg ->
            when {
                seg.end <= effectiveStart -> null
                seg.start < effectiveStart -> FrameRange(effectiveStart, seg.end)
                else -> seg
            }
        }
        val toPlay = sliced.ifEmpty { keptRanges }
        playRanges(
            session = session,
            ranges = toPlay,
            mode = PlaybackMode.PREVIEW_CUT,
            applySpliceFades = true
        )
    }

    fun playSegment(session: CachedAudioSession, range: FrameRange) {
        if (range.isEmpty) return
        playRanges(
            session = session,
            ranges = listOf(range),
            mode = PlaybackMode.SEGMENT_ONLY,
            applySpliceFades = false
        )
    }

    private fun playRanges(
        session: CachedAudioSession,
        ranges: List<FrameRange>,
        mode: PlaybackMode,
        applySpliceFades: Boolean
    ) {
        pause()
        if (ranges.isEmpty()) return
        if (!requestAudioFocus()) return
        registerNoisyReceiver()

        val sr = session.index.sampleRate
        val ch = session.index.channelCount
        val channelMask = if (ch >= 2) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO
        val minBuf = AudioTrack.getMinBufferSize(sr, channelMask, AudioFormat.ENCODING_PCM_16BIT)
            .coerceAtLeast(4096)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sr)
                    .setChannelMask(channelMask)
                    .build()
            )
            .setBufferSizeInBytes(minBuf * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        audioTrack = track
        _state.update {
            it.copy(
                isPlaying = true,
                currentFrame = ranges.first().start,
                totalFrames = session.index.totalFrames,
                sampleRate = sr,
                mode = mode
            )
        }

        playJob = scope.launch {
            val chunkFrames = 2048
            val shortBuf = ShortArray(chunkFrames * ch)
            val fadeFrames = PcmFader.fadeFramesFor(sr)
            try {
                track.play()
                for (seg in ranges) {
                    var offset = 0L
                    while (isActive && offset < seg.length) {
                        val toRead = min(chunkFrames.toLong(), seg.length - offset).toInt()
                        val read = session.readFrames(seg.start + offset, toRead, shortBuf)
                        if (read <= 0) break

                        if (applySpliceFades) {
                            PcmFader.applyChunkFades(
                                chunk = shortBuf,
                                chunkFrameCount = read,
                                channelCount = ch,
                                offsetInSegment = offset,
                                segmentTotalFrames = seg.length,
                                fadeIn = seg.start > 0L,
                                fadeOut = seg.end < session.index.totalFrames,
                                fadeFrames = fadeFrames
                            )
                        }

                        val written = track.write(shortBuf, 0, read * ch)
                        if (written < 0) break
                        offset += read.toLong()
                        _state.update { it.copy(currentFrame = seg.start + offset) }
                    }
                    if (!isActive) break
                }
            } catch (_: Exception) {
            } finally {
                releaseTrack()
                abandonAudioFocus()
                unregisterNoisyReceiver()
                _state.update { it.copy(isPlaying = false) }
            }
        }
    }

    fun pause() {
        playJob?.cancel()
        playJob = null
        releaseTrack()
        abandonAudioFocus()
        unregisterNoisyReceiver()
        _state.update { it.copy(isPlaying = false) }
    }

    private fun releaseTrack() {
        audioTrack?.let { t ->
            try {
                if (t.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    t.pause()
                    t.flush()
                    t.stop()
                }
            } catch (_: Exception) {
            }
            try {
                t.release()
            } catch (_: Exception) {
            }
        }
        audioTrack = null
    }

    private fun requestAudioFocus(): Boolean {
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setOnAudioFocusChangeListener(focusChangeListener)
            .build()
        focusRequest = req
        return audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonAudioFocus() {
        focusRequest?.let { req ->
            try {
                audioManager.abandonAudioFocusRequest(req)
            } catch (_: Exception) {
            }
        }
        focusRequest = null
    }

    private fun registerNoisyReceiver() {
        if (noisyReceiverRegistered) return
        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(noisyReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(noisyReceiver, filter)
        }
        noisyReceiverRegistered = true
    }

    private fun unregisterNoisyReceiver() {
        if (!noisyReceiverRegistered) return
        try {
            context.unregisterReceiver(noisyReceiver)
        } catch (_: Exception) {
        }
        noisyReceiverRegistered = false
    }
}

/** Lightweight MediaPlayer wrapper for quick playback in Library, Results, and Import Details. */
class SimpleUriPlayer(private val context: Context) {
    private var mediaPlayer: MediaPlayer? = null
    private val _playingUri = MutableStateFlow<String?>(null)
    val playingUri: StateFlow<String?> = _playingUri.asStateFlow()

    fun togglePlay(uriString: String) {
        if (_playingUri.value == uriString && mediaPlayer?.isPlaying == true) {
            stop()
            return
        }
        stop()
        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                val uri = Uri.parse(uriString)
                if (uri.scheme == "file" && uri.path != null) {
                    setDataSource(uri.path)
                } else {
                    setDataSource(context, uri)
                }
                setOnCompletionListener {
                    stop()
                }
                setOnErrorListener { _, _, _ ->
                    stop()
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = mp
            _playingUri.value = uriString
        } catch (_: Exception) {
            stop()
        }
    }

    fun stop() {
        mediaPlayer?.let { mp ->
            try {
                if (mp.isPlaying) mp.stop()
            } catch (_: Exception) {
            }
            try {
                mp.release()
            } catch (_: Exception) {
            }
        }
        mediaPlayer = null
        _playingUri.value = null
    }
}
