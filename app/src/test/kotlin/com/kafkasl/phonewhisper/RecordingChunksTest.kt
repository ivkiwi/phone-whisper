package com.kafkasl.phonewhisper

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

class RecordingChunksTest {
    @Test fun stereoCallIsMixedToMono() {
        val audio = RecordingChunks(8000) {
            assertArrayEquals(floatArrayOf(-0.5f, 0.25f), it, 0f)
            "Получилось"
        }
        audio.accept(ByteBuffer.wrap(byteArrayOf(0, -128, 0, 0, 0, 32, 0, 32)), 2, false)
        assertEquals("Получилось", audio.finish())
    }

    @Test fun chunksSplitAtSilenceWithoutDroppingOrRepeatingSamples() {
        val pcm = ByteBuffer.allocate(23000 * 4).order(ByteOrder.LITTLE_ENDIAN)
        val expected = FloatArray(23000) { if (it in 16100..16299) 0f else it / 23000f }
        expected.forEach { pcm.putFloat(it) }
        val chunks = mutableListOf<FloatArray>()
        val audio = RecordingChunks(1000) {
            chunks.add(it)
            if (chunks.size == 1) " One " else "two"
        }
        pcm.flip()
        audio.accept(pcm, 1, true)
        assertEquals("One two", audio.finish())
        assertTrue(chunks.first().size in 16100..16299)
        assertArrayEquals(expected, chunks[0] + chunks[1], 0f)
    }

    @Test fun exactlyThirtyMinutesAllowedAndOneExtraFrameRejected() = checkLimit(0)

    @Test fun aacPaddingAtThirtyMinutesIsNotSentToRecognizer() = checkLimit(2048)

    private fun checkLimit(padding: Int) {
        var total = 0
        val audio = RecordingChunks(8000, padding) {
            assertTrue(it.size <= 20 * 8000)
            total += it.size
            ""
        }
        val second = ByteBuffer.allocate(2 * 8000)
        repeat(1800) {
            second.rewind()
            audio.accept(second, 1, false)
        }
        audio.accept(ByteBuffer.allocate(padding * 2), 1, false)
        assertThrows(RecordingError.TooLong::class.java) {
            audio.accept(ByteBuffer.allocate(2), 1, false)
        }
        assertEquals("", audio.finish())
        assertEquals(1800 * 8000, total)
    }
}
