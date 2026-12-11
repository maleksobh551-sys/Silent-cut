package com.example.core.dsp

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Pure Kotlin 44-byte Little-Endian RIFF/WAVE PCM 16-bit header utility (Section 5.4, D08).
 */
object WavHeader {
    const val HEADER_SIZE: Int = 44
    const val BITS_PER_SAMPLE: Int = 16
    const val BYTES_PER_SAMPLE: Int = 2
    const val MAX_RIFF_DATA_BYTES: Long = 0xFFFF_FFFFL - 36L

    data class ParsedWavHeader(
        val sampleRate: Int,
        val channelCount: Int,
        val bitsPerSample: Int,
        val dataBytes: Long,
        val riffChunkSize: Long
    ) {
        val totalFrames: Long
            get() {
                val frameBytes = channelCount.toLong() * (bitsPerSample / 8).toLong()
                return if (frameBytes > 0L) dataBytes / frameBytes else 0L
            }
    }

    fun build(
        sampleRate: Int,
        channelCount: Int,
        dataBytes: Long
    ): ByteArray {
        require(AudioLimits.isLayoutSupported(sampleRate, channelCount)) {
            "Unsupported WAV layout: sampleRate=$sampleRate, channels=$channelCount"
        }
        require(dataBytes in 0L..MAX_RIFF_DATA_BYTES) {
            "WAV data size out of 32-bit RIFF bounds: $dataBytes"
        }

        val byteRate = sampleRate * channelCount * BYTES_PER_SAMPLE
        val blockAlign = (channelCount * BYTES_PER_SAMPLE).toShort()
        val riffSize = (36L + dataBytes).toInt()

        val buffer = ByteBuffer.allocate(HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN)
        // RIFF chunk descriptor
        buffer.put('R'.code.toByte())
        buffer.put('I'.code.toByte())
        buffer.put('F'.code.toByte())
        buffer.put('F'.code.toByte())
        buffer.putInt(riffSize)
        buffer.put('W'.code.toByte())
        buffer.put('A'.code.toByte())
        buffer.put('V'.code.toByte())
        buffer.put('E'.code.toByte())

        // fmt sub-chunk
        buffer.put('f'.code.toByte())
        buffer.put('m'.code.toByte())
        buffer.put('t'.code.toByte())
        buffer.put(' '.code.toByte())
        buffer.putInt(16) // PCM fmt chunk size
        buffer.putShort(1) // PCM format tag
        buffer.putShort(channelCount.toShort())
        buffer.putInt(sampleRate)
        buffer.putInt(byteRate)
        buffer.putShort(blockAlign)
        buffer.putShort(BITS_PER_SAMPLE.toShort())

        // data sub-chunk
        buffer.put('d'.code.toByte())
        buffer.put('a'.code.toByte())
        buffer.put('t'.code.toByte())
        buffer.put('a'.code.toByte())
        buffer.putInt(dataBytes.toInt())

        return buffer.array()
    }

    fun parse(headerBytes: ByteArray): ParsedWavHeader? {
        if (headerBytes.size < HEADER_SIZE) return null
        val buf = ByteBuffer.wrap(headerBytes, 0, HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN)

        val riff = String(headerBytes, 0, 4, Charsets.US_ASCII)
        val riffSize = buf.getInt(4).toLong() and 0xFFFF_FFFFL
        val wave = String(headerBytes, 8, 4, Charsets.US_ASCII)
        val fmt = String(headerBytes, 12, 4, Charsets.US_ASCII)
        val fmtSize = buf.getInt(16)
        val audioFormat = buf.getShort(20).toInt()
        val channels = buf.getShort(22).toInt()
        val sampleRate = buf.getInt(24)
        val bitsPerSample = buf.getShort(34).toInt()
        val dataTag = String(headerBytes, 36, 4, Charsets.US_ASCII)
        val dataBytes = buf.getInt(40).toLong() and 0xFFFF_FFFFL

        if (riff != "RIFF" || wave != "WAVE" || fmt != "fmt " || dataTag != "data") return null
        if (fmtSize != 16 || audioFormat != 1) return null
        if (riffSize != 36L + dataBytes) return null

        return ParsedWavHeader(
            sampleRate = sampleRate,
            channelCount = channels,
            bitsPerSample = bitsPerSample,
            dataBytes = dataBytes,
            riffChunkSize = riffSize
        )
    }
}
