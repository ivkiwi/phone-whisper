package com.kafkasl.phonewhisper

import fi.iki.elonen.NanoHTTPD
import fi.iki.elonen.NanoHTTPD.Response.Status
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

internal sealed class RecordingError(message: String) : Exception(message) {
    class TooLong : RecordingError("Recording exceeds 30 minutes")
    class Busy : RecordingError("Phone Whisper is busy")
    class NoModel : RecordingError("Download and select a working local model in Phone Whisper")
    class NoSpeech : RecordingError("No speech detected")
}

/** Accept bytes only. The caller cannot ask us to read a path or fetch a URL. */
internal class RecordingServer(
    port: Int,
    private val token: String,
    private val cacheDir: File,
    private val transcribe: (File) -> String,
) : NanoHTTPD("127.0.0.1", port) {
    private val busy = AtomicBoolean()

    override fun serve(session: IHTTPSession): Response {
        fun reply(status: Status, message: String) =
            newFixedLengthResponse(status, "text/plain; charset=utf-8", message).apply {
                addHeader("Cache-Control", "no-store")
                closeConnection(true)
            }

        if (session.uri != "/transcribe") return reply(Status.NOT_FOUND, "Not found")
        if (session.method != Method.POST) return reply(Status.METHOD_NOT_ALLOWED, "POST required")
        if (session.headers["authorization"] != "Bearer $token") return reply(Status.UNAUTHORIZED, "Invalid token")
        val length = session.headers["content-length"]?.toLongOrNull()
            ?: return reply(Status.LENGTH_REQUIRED, "Content-Length required")
        if (length <= 0) return reply(Status.BAD_REQUEST, "Empty recording")
        if (length > 512L * 1024 * 1024) return reply(Status.PAYLOAD_TOO_LARGE, "File exceeds 512 MiB")
        if (!busy.compareAndSet(false, true)) return reply(Status.CONFLICT, "Phone Whisper is busy")
        try {
            val file = File.createTempFile("recording-", ".audio", cacheDir)
            try {
                file.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var left = length
                    while (left > 0) {
                        val n = session.inputStream.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
                        if (n < 0) return reply(Status.BAD_REQUEST, "Incomplete recording")
                        out.write(buffer, 0, n)
                        left -= n
                    }
                }
                return reply(Status.OK, transcribe(file))
            } finally {
                file.delete()
            }
        } catch (e: RecordingError) {
            val status = when (e) {
                is RecordingError.TooLong -> Status.PAYLOAD_TOO_LARGE
                is RecordingError.NoModel -> Status.SERVICE_UNAVAILABLE
                is RecordingError.Busy -> Status.CONFLICT
                is RecordingError.NoSpeech -> Status.BAD_REQUEST
            }
            return reply(status, e.message!!)
        } catch (_: Exception) {
            return reply(Status.BAD_REQUEST, "Could not read or transcribe recording")
        } finally {
            busy.set(false)
        }
    }
}
