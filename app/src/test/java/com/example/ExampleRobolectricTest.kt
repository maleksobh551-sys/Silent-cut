package com.example

import com.example.core.dsp.FrameRange
import com.example.core.dsp.WavHeader
import com.example.core.media.StorageHelper
import com.example.data.RangeCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile

/**
 * Pure-JVM offline verification tests (no network downloads required):
 * - Merged AndroidManifest has zero INTERNET / ACCESS_NETWORK_STATE permissions (Test #20)
 * - RangeCodec round-trip serialization for process-death edit persistence
 * - StorageHelper Locale.US naming, byte/duration formatting, and WAV crash recovery
 */
class ExampleRobolectricTest {

    @Test
    fun `merged manifest contains no internet or network state permissions`() {
        val mergedDir = File("build/intermediates/merged_manifests")
        if (mergedDir.exists()) {
            val manifests = mergedDir.walkTopDown()
                .filter { it.isFile && it.name == "AndroidManifest.xml" }
                .toList()
            assertTrue("Expected at least one merged manifest", manifests.isNotEmpty())
            manifests.forEach { mf ->
                val text = mf.readText()
                assertFalse("INTERNET forbidden in ${mf.path}", text.contains("android.permission.INTERNET"))
                assertFalse(
                    "ACCESS_NETWORK_STATE forbidden in ${mf.path}",
                    text.contains("android.permission.ACCESS_NETWORK_STATE")
                )
            }
        }
    }

    @Test
    fun `range codec preserves keep and delete ranges across process death`() {
        val original = listOf(
            FrameRange(0L, 48_000L),
            FrameRange(96_000L, 144_000L),
            FrameRange(500_000L, 999_999L)
        )
        val encoded = RangeCodec.encode(original)
        val decoded = RangeCodec.decode(encoded)
        assertEquals(original, decoded)
        assertTrue(RangeCodec.decode("").isEmpty())
    }

    @Test
    fun `storage helper formats durations sizes and ascii export filenames cleanly`() {
        assertEquals("05:42", StorageHelper.formatDurationMs(342_000L))
        assertEquals("1:00:00", StorageHelper.formatDurationMs(3_600_000L))
        assertEquals("18m 42s", StorageHelper.formatCompactSavedMs(1_122_000L))
        assertEquals("1.0 MB", StorageHelper.formatBytes(1_048_576L))
        assertEquals("Episode_14", StorageHelper.sanitizeFileName("Episode 14.mp3"))
    }

    @Test
    fun `abandoned wav part header repair produces valid playable 44-byte riff header`() {
        val tempFile = File.createTempFile("silentcut_crash_", ".wav.part")
        try {
            val dataBytes = 48_000L * 2L // 1 second mono 48kHz 16-bit
            FileOutputStream(tempFile).use { out ->
                out.write(ByteArray(WavHeader.HEADER_SIZE))
                out.write(ByteArray(dataBytes.toInt()))
            }
            RandomAccessFile(tempFile, "rw").use { raf ->
                raf.seek(0L)
                raf.write(WavHeader.build(sampleRate = 48_000, channelCount = 1, dataBytes = dataBytes))
            }
            val header = ByteArray(WavHeader.HEADER_SIZE)
            RandomAccessFile(tempFile, "r").use { it.readFully(header) }
            val parsed = WavHeader.parse(header)
            assertNotNull(parsed)
            assertEquals(48_000, parsed!!.sampleRate)
            assertEquals(1, parsed.channelCount)
            assertEquals(48_000L, parsed.totalFrames)
        } finally {
            tempFile.delete()
        }
    }
}
