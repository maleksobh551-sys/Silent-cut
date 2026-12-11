package com.example.core.media

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns
import com.example.core.dsp.AudioError
import com.example.core.dsp.AudioLimits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException

data class AudioFileInfo(
    val uriString: String,
    val displayName: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val sampleRate: Int,
    val channelCount: Int,
    val mimeType: String,
    val formatLabel: String
)

sealed class MetadataResult {
    data class Success(val info: AudioFileInfo) : MetadataResult()
    data class Error(val error: AudioError) : MetadataResult()
}

object AudioMetadataReader {

    suspend fun inspectUri(context: Context, uri: Uri): MetadataResult = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        try {
            val (name, size) = queryDisplayNameAndSize(context, uri)
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                extractor.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            } ?: return@withContext MetadataResult.Error(AudioError.AccessLost)

            val trackIndex = findFirstAudioTrack(extractor)
            if (trackIndex < 0) {
                return@withContext MetadataResult.Error(AudioError.CorruptOrEmpty)
            }
            val format = extractor.getTrackFormat(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: "audio/unknown"
            val sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else 44_100
            val channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else 1
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION)
            } else 0L
            val durationMs = durationUs / 1000L

            if (durationMs > AudioLimits.MAX_DURATION_MS + AudioLimits.MAX_DECODED_OVERFLOW_MS) {
                return@withContext MetadataResult.Error(AudioError.TooLong)
            }
            if (!AudioLimits.isLayoutSupported(sampleRate, channels)) {
                return@withContext MetadataResult.Error(
                    AudioError.UnsupportedLayout("${channels}ch / ${sampleRate}Hz")
                )
            }

            MetadataResult.Success(
                AudioFileInfo(
                    uriString = uri.toString(),
                    displayName = name,
                    sizeBytes = size,
                    durationMs = durationMs,
                    sampleRate = sampleRate,
                    channelCount = channels,
                    mimeType = mime,
                    formatLabel = formatLabelFromMimeAndName(mime, name)
                )
            )
        } catch (_: SecurityException) {
            MetadataResult.Error(AudioError.AccessLost)
        } catch (_: FileNotFoundException) {
            MetadataResult.Error(AudioError.AccessLost)
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            if (msg.contains("permission", ignoreCase = true) || msg.contains("network", ignoreCase = true)) {
                MetadataResult.Error(AudioError.AccessLost)
            } else {
                MetadataResult.Error(AudioError.CorruptOrEmpty)
            }
        } finally {
            try {
                extractor.release()
            } catch (_: Exception) {
            }
        }
    }

    suspend fun inspectFile(file: File): MetadataResult = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() <= 0L) {
            return@withContext MetadataResult.Error(AudioError.CorruptOrEmpty)
        }
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            val trackIndex = findFirstAudioTrack(extractor)
            if (trackIndex < 0) return@withContext MetadataResult.Error(AudioError.CorruptOrEmpty)
            val format = extractor.getTrackFormat(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: "audio/wav"
            val sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else 48_000
            val channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else 1
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION)
            } else 0L
            val durationMs = durationUs / 1000L

            if (durationMs > AudioLimits.MAX_DURATION_MS + AudioLimits.MAX_DECODED_OVERFLOW_MS) {
                return@withContext MetadataResult.Error(AudioError.TooLong)
            }
            if (!AudioLimits.isLayoutSupported(sampleRate, channels)) {
                return@withContext MetadataResult.Error(
                    AudioError.UnsupportedLayout("${channels}ch / ${sampleRate}Hz")
                )
            }

            MetadataResult.Success(
                AudioFileInfo(
                    uriString = Uri.fromFile(file).toString(),
                    displayName = file.name,
                    sizeBytes = file.length(),
                    durationMs = durationMs,
                    sampleRate = sampleRate,
                    channelCount = channels,
                    mimeType = mime,
                    formatLabel = formatLabelFromMimeAndName(mime, file.name)
                )
            )
        } catch (_: Exception) {
            MetadataResult.Error(AudioError.CorruptOrEmpty)
        } finally {
            try {
                extractor.release()
            } catch (_: Exception) {
            }
        }
    }

    fun findFirstAudioTrack(extractor: MediaExtractor): Int {
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) return i
        }
        return -1
    }

    private fun queryDisplayNameAndSize(context: Context, uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "Audio Track"
        var size = 0L
        try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) {
                        cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { name = it }
                    }
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx)
                    }
                }
            }
        } catch (_: Exception) {
        }
        return name to size
    }

    fun formatLabelFromMimeAndName(mime: String, name: String): String {
        val ext = name.substringAfterLast('.', "").uppercase()
        return when {
            mime.contains("mpeg") || ext == "MP3" -> "MP3"
            mime.contains("raw") || ext == "WAV" -> "WAV"
            mime.contains("mp4a") || ext == "M4A" -> "M4A"
            mime.contains("aac") || ext == "AAC" -> "AAC"
            mime.contains("vorbis") || mime.contains("opus") || ext == "OGG" -> "OGG"
            mime.contains("flac") || ext == "FLAC" -> "FLAC"
            ext.isNotBlank() -> ext.take(5)
            else -> "AUDIO"
        }
    }
}
