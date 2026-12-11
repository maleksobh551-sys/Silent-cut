package com.example.core.media

import android.content.Context
import android.os.StatFs
import com.example.core.dsp.WavHeader
import java.io.File
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class StorageHelper(private val context: Context) {

    val recordingsDir: File
        get() = File(context.filesDir, "recordings").apply { mkdirs() }

    val exportsDir: File
        get() = File(context.filesDir, "exports").apply { mkdirs() }

    val pcmCacheDir: File
        get() = File(context.cacheDir, "pcm_cache").apply { mkdirs() }

    private val activeCacheKeys = ConcurrentHashMap.newKeySet<String>()

    fun markCacheActive(projectKey: String) {
        activeCacheKeys.add(projectKey)
    }

    fun unmarkCacheActive(projectKey: String) {
        activeCacheKeys.remove(projectKey)
    }

    fun availableCacheBytes(): Long = availableBytesFor(context.cacheDir)

    fun availableFilesBytes(): Long = availableBytesFor(context.filesDir)

    fun availableBytesFor(dir: File): Long {
        return try {
            dir.mkdirs()
            val stat = StatFs(dir.absolutePath)
            stat.availableBytes
        } catch (_: Exception) {
            0L
        }
    }

    fun pcmFileFor(projectKey: String): File = File(pcmCacheDir, "$projectKey.pcm")

    fun indexFileFor(projectKey: String): File = File(pcmCacheDir, "$projectKey.idx")

    fun createRecordingPartFile(): File {
        val stamp = timestampUs()
        return File(recordingsDir, "REC_$stamp.wav.part")
    }

    fun createExportFile(baseName: String, extension: String): File {
        val sanitized = sanitizeFileName(baseName)
        val stamp = timestampUs()
        return File(exportsDir, "${sanitized}_trimmed_$stamp.$extension")
    }

    fun computeCacheSizeBytes(): Long {
        return pcmCacheDir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    /** Cleans abandoned cache files without touching active processing keys (Section 5.8). */
    fun cleanInactiveCache() {
        pcmCacheDir.listFiles()?.forEach { file ->
            val key = file.nameWithoutExtension.removeSuffix(".pcm").removeSuffix(".idx")
            if (!activeCacheKeys.contains(key)) {
                file.delete()
            }
        }
        // Clean incomplete export .part files
        exportsDir.listFiles()?.forEach { file ->
            if (file.name.endsWith(".part")) {
                file.delete()
            }
        }
    }

    /** Finds any abandoned recording .part files left after process death (Section 5.7). */
    fun findRecoverableRecordingParts(): List<File> {
        return recordingsDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".wav.part") && it.length() > WavHeader.HEADER_SIZE }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    /** Repairs WAV header of an abandoned 48kHz mono recording .part and renames to .wav. */
    fun recoverRecordingPart(partFile: File, sampleRate: Int = 48_000, channels: Int = 1): File? {
        if (!partFile.exists() || partFile.length() <= WavHeader.HEADER_SIZE) {
            partFile.delete()
            return null
        }
        return try {
            val rawDataBytes = partFile.length() - WavHeader.HEADER_SIZE
            val frameAlign = channels * 2L
            val alignedDataBytes = (rawDataBytes / frameAlign) * frameAlign
            if (alignedDataBytes <= 0L) {
                partFile.delete()
                return null
            }
            RandomAccessFile(partFile, "rw").use { raf ->
                raf.setLength(WavHeader.HEADER_SIZE + alignedDataBytes)
                raf.seek(0L)
                raf.write(WavHeader.build(sampleRate, channels, alignedDataBytes))
            }
            val finalName = partFile.name.removeSuffix(".part")
            val finalFile = File(partFile.parentFile, finalName)
            if (partFile.renameTo(finalFile)) finalFile else null
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        fun timestampUs(): String {
            val sdf = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
            return sdf.format(Date())
        }

        fun sanitizeFileName(raw: String): String {
            val base = raw.substringBeforeLast('.')
                .replace(Regex("[^A-Za-z0-9_\\- ]"), "_")
                .trim()
                .replace(Regex("\\s+"), "_")
                .take(40)
            return if (base.isBlank()) "SilentCut" else base
        }

        fun formatBytes(bytes: Long): String {
            val b = bytes.coerceAtLeast(0L)
            return when {
                b >= 1_073_741_824L -> String.format(Locale.US, "%.2f GB", b / 1_073_741_824.0)
                b >= 1_048_576L -> String.format(Locale.US, "%.1f MB", b / 1_048_576.0)
                b >= 1_024L -> String.format(Locale.US, "%.0f KB", b / 1_024.0)
                else -> "$b B"
            }
        }

        fun formatDurationMs(durationMs: Long): String {
            val totalSec = (durationMs.coerceAtLeast(0L) / 1000L)
            val hours = totalSec / 3600L
            val minutes = (totalSec % 3600L) / 60L
            val seconds = totalSec % 60L
            return if (hours > 0L) {
                String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format(Locale.US, "%02d:%02d", minutes, seconds)
            }
        }

        fun formatCompactSavedMs(durationMs: Long): String {
            val totalSec = (durationMs.coerceAtLeast(0L) / 1000L)
            val hours = totalSec / 3600L
            val minutes = (totalSec % 3600L) / 60L
            val seconds = totalSec % 60L
            return when {
                hours > 0L -> String.format(Locale.US, "%dh %dm", hours, minutes)
                minutes > 0L -> String.format(Locale.US, "%dm %02ds", minutes, seconds)
                else -> String.format(Locale.US, "%ds", seconds)
            }
        }
    }
}
