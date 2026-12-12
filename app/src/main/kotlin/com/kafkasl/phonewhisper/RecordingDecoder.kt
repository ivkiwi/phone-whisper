package com.kafkasl.phonewhisper

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteBuffer
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Decode the first audio track, including uncompressed WAV, without opening the microphone. */
internal suspend fun decodeRecording(
    context: Context, uri: Uri, model: LocalTranscriber, progress: (Int) -> Unit,
): String {
    val extractor = MediaExtractor()
    try {
        extractor.setDataSource(context, uri, null)
        val track = (0 until extractor.trackCount).firstOrNull {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: error("No audio track")
        extractor.selectTrack(track)
        val format = extractor.getTrackFormat(track)
        val mime = format.getString(MediaFormat.KEY_MIME)!!
        // Android can report AAC priming and the final padded packet as extra audio.
        val padding = if (mime == MediaFormat.MIMETYPE_AUDIO_AAC) 2 * 1024 else 0
        val duration = format.getLong(MediaFormat.KEY_DURATION, 0L)
        val paddingUs = padding * 1_000_000L / format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        if (duration > RecordingChunks.MAX_SECONDS * 1_000_000L + paddingUs) throw RecordingError.TooLong()

        var chunks: RecordingChunks? = null
        var reported = 0
        val job = currentCoroutineContext()
        fun consume(buffer: ByteBuffer, output: MediaFormat) {
            val rate = output.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val channels = output.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            require(rate in 8000..192000 && channels in 1..8)
            val encoding = output.getInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
            require(encoding == AudioFormat.ENCODING_PCM_16BIT || encoding == AudioFormat.ENCODING_PCM_FLOAT)
            val audio = chunks ?: RecordingChunks(rate, padding) { samples ->
                job.ensureActive()
                model.transcribe(samples, rate)
            }.also { chunks = it }
            require(rate == audio.rate)
            audio.accept(buffer, channels, encoding == AudioFormat.ENCODING_PCM_FLOAT)
            if (audio.seconds != reported) {
                reported = audio.seconds
                progress(reported)
            }
        }

        if (mime == MediaFormat.MIMETYPE_AUDIO_RAW) {
            val buffer = ByteBuffer.allocateDirect(64 * 1024)
            while (true) {
                job.ensureActive()
                buffer.clear()
                val count = extractor.readSampleData(buffer, 0)
                if (count < 0) break
                buffer.position(0).limit(count)
                consume(buffer, format)
                extractor.advance()
            }
        } else {
            val codec = MediaCodec.createDecoderByType(mime)
            try {
                codec.configure(format, null, null, 0)
                codec.start()
                val info = MediaCodec.BufferInfo()
                var eof = false
                var output = format
                while (true) {
                    job.ensureActive()
                    if (!eof) {
                        val input = codec.dequeueInputBuffer(10_000)
                        if (input >= 0) {
                            val n = extractor.readSampleData(codec.getInputBuffer(input)!!, 0)
                            if (n < 0) {
                                codec.queueInputBuffer(input, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                eof = true
                            } else {
                                codec.queueInputBuffer(input, 0, n, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                    val index = codec.dequeueOutputBuffer(info, if (eof) 10_000 else 0)
                    if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) output = codec.outputFormat
                    if (index >= 0) {
                        if (info.size > 0) consume(codec.getOutputBuffer(index)!!, output)
                        codec.releaseOutputBuffer(index, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                    }
                }
            } finally {
                codec.release()
            }
        }
        return chunks?.finish().orEmpty()
    } finally {
        extractor.release()
    }
}
