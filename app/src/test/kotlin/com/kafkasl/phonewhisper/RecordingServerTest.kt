package com.kafkasl.phonewhisper

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RecordingServerTest {
    @get:Rule val cache = TemporaryFolder()

    private fun request(token: String, transcribe: (File) -> String): Pair<Int, String> {
        val server = RecordingServer(0, "test-key", cache.root, transcribe)
        server.start()
        try {
            val url = URL("http://127.0.0.1:${server.listeningPort}/transcribe")
            val connection = url.openConnection() as HttpURLConnection
            connection.doOutput = true
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.outputStream.use { it.write(byteArrayOf(0, 1, -1)) }
            val code = connection.responseCode
            val stream = if (code == 200) connection.inputStream else connection.errorStream
            return code to stream.bufferedReader().use { it.readText() }
        } finally {
            server.stop()
            assertTrue(cache.root.listFiles()!!.isEmpty())
        }
    }

    @Test fun postReturnsUtf8AndDeletesUpload() {
        val result = request("test-key") {
            assertArrayEquals(byteArrayOf(0, 1, -1), it.readBytes())
            "Привет!"
        }
        assertEquals(200 to "Привет!", result)
    }

    @Test fun wrongTokenCannotInvokeTranscription() {
        assertEquals(401, request("wrong") { throw AssertionError("Called without authorization") }.first)
    }

    @Test fun tooLongDeletesUploadAndReturnsAnError() {
        assertEquals(413, request("test-key") { throw RecordingError.TooLong() }.first)
    }
}
