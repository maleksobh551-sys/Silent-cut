package com.example.core.media

import com.example.core.dsp.AnalysisIndex
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Manages cached decoded PCM 16-bit Little-Endian data and binary AnalysisIndex in cacheDir (D02).
 * Enables sample-accurate seeking, playback, and export without holding long files in RAM.
 */
data class CachedAudioSession(
    val projectKey: String,
    val pcmFile: File,
    val index: AnalysisIndex
) {
    val frameBytes: Int get() = index.channelCount * 2

    fun readFrames(startFrame: Long, maxFrames: Int, outShorts: ShortArray): Int {
        if (!pcmFile.exists() || startFrame < 0L || startFrame >= index.totalFrames || maxFrames <= 0) {
            return 0
        }
        val availableFrames = (index.totalFrames - startFrame).coerceAtMost(maxFrames.toLong()).toInt()
        val ch = index.channelCount
        val bytesToRead = availableFrames * ch * 2
        val byteBuf = ByteArray(bytesToRead)

        RandomAccessFile(pcmFile, "r").use { raf ->
            raf.seek(startFrame * ch.toLong() * 2L)
            var totalRead = 0
            while (totalRead < bytesToRead) {
                val r = raf.read(byteBuf, totalRead, bytesToRead - totalRead)
                if (r <= 0) break
                totalRead += r
            }
            val framesRead = totalRead / (ch * 2)
            val bb = ByteBuffer.wrap(byteBuf, 0, framesRead * ch * 2).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until framesRead * ch) {
                outShorts[i] = bb.short
            }
            return framesRead
        }
    }
}

object AnalysisIndexSerializer {
    private const val MAGIC = 0x5343_4958 // "SCIX"
    private const val VERSION = 1

    fun write(file: File, index: AnalysisIndex) {
        val part = File(file.parentFile, "${file.name}.part")
        try {
            DataOutputStream(BufferedOutputStream(FileOutputStream(part), 32_768)).use { out ->
                out.writeInt(MAGIC)
                out.writeInt(VERSION)
                out.writeInt(index.sampleRate)
                out.writeInt(index.channelCount)
                out.writeLong(index.totalFrames)
                out.writeInt(index.windowFrames)
                out.writeInt(index.windowCount)
                for (i in 0 until index.windowCount) {
                    out.writeFloat(index.windowDb[i])
                    out.writeShort(index.minPeaks[i].toInt())
                    out.writeShort(index.maxPeaks[i].toInt())
                }
            }
            if (file.exists()) file.delete()
            part.renameTo(file)
        } catch (e: Exception) {
            part.delete()
            throw e
        }
    }

    fun read(file: File): AnalysisIndex? {
        if (!file.exists() || file.length() < 32L) return null
        return try {
            DataInputStream(BufferedInputStream(FileInputStream(file), 32_768)).use { inp ->
                val magic = inp.readInt()
                val version = inp.readInt()
                if (magic != MAGIC || version != VERSION) return null
                val sr = inp.readInt()
                val ch = inp.readInt()
                val totalFrames = inp.readLong()
                val windowFrames = inp.readInt()
                val count = inp.readInt()
                if (count < 0 || count > 2_000_000) return null
                val db = FloatArray(count)
                val minP = ShortArray(count)
                val maxP = ShortArray(count)
                for (i in 0 until count) {
                    db[i] = inp.readFloat()
                    minP[i] = inp.readShort()
                    maxP[i] = inp.readShort()
                }
                AnalysisIndex(
                    sampleRate = sr,
                    channelCount = ch,
                    totalFrames = totalFrames,
                    windowFrames = windowFrames,
                    windowDb = db,
                    minPeaks = minP,
                    maxPeaks = maxP
                )
            }
        } catch (_: Exception) {
            null
        }
    }
}
