package com.kafkasl.phonewhisper

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Feed sherpa bounded mono chunks at the original rate. Its input layer resamples to 16 kHz. */
internal class RecordingChunks(
    val rate: Int,
    private val paddingFrames: Int = 0,
    private val transcribe: (FloatArray) -> String,
) {
    private val samples = FloatArray(rate * 20)
    private var size = 0
    private var frames = 0L
    private val text = StringBuilder()
    val seconds get() = (frames / rate).toInt()

    fun accept(pcm: ByteBuffer, channels: Int, floatPcm: Boolean) {
        pcm.order(ByteOrder.LITTLE_ENDIAN)
        val count = pcm.remaining() / (channels * if (floatPcm) 4 else 2)
        val limit = MAX_SECONDS * rate.toLong()
        if (frames + count > limit + paddingFrames) throw RecordingError.TooLong()
        repeat(minOf(count, (limit - frames).toInt().coerceAtLeast(0))) {
            if (size == samples.size) emit(quietCut())
            var sum = 0f
            repeat(channels) { sum += if (floatPcm) pcm.float else pcm.short / 32768f }
            samples[size++] = sum / channels
        }
        frames += count
    }

    /** Prefer a pause near the end. Retain all samples after the cut for the next chunk. */
    private fun quietCut(): Int {
        val window = rate / 20
        var best = 0
        var minEnergy = Float.MAX_VALUE
        for (start in rate * 15 until size - window step window) {
            var energy = 0f
            for (i in start until start + window) energy += samples[i] * samples[i]
            if (energy <= minEnergy) {
                best = start + window / 2
                minEnergy = energy
            }
        }
        return best
    }

    private fun emit(n: Int) {
        val phrase = transcribe(samples.copyOf(n)).trim()
        if (phrase.isNotEmpty()) {
            if (text.isNotEmpty()) text.append(' ')
            text.append(phrase)
        }
        samples.copyInto(samples, 0, n, size)
        size -= n
    }

    fun finish(): String {
        if (size > 0) emit(size)
        return text.toString()
    }

    companion object {
        const val MAX_SECONDS = 30 * 60
    }
}
