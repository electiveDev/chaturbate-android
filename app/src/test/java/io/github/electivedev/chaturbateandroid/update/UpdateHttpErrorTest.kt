package io.github.electivedev.chaturbateandroid.update

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

/**
 * Runs the real [UrlConnectionFetcher] against a loopback server, so the error
 * handling is exercised without touching the network.
 */
class UpdateHttpErrorTest {

    private suspend fun withServer(status: Int, body: String, block: suspend (String) -> Unit) {
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val worker = thread(isDaemon = true, name = "update-http-test") {
            runCatching {
                server.accept().use { socket ->
                    socket.soTimeout = 10_000
                    val reader = socket.getInputStream().bufferedReader()
                    val requestLine = reader.readLine()
                    while (true) {
                        val line = reader.readLine()
                        if (line == null || line.isEmpty()) break
                    }
                    check(requestLine != null && requestLine.startsWith("GET /"))
                    val bytes = body.toByteArray(Charsets.UTF_8)
                    val head = "HTTP/1.1 " + status + " Status\r\n" +
                        "Content-Type: application/json\r\n" +
                        "Content-Length: " + bytes.size + "\r\n" +
                        "Connection: close\r\n\r\n"
                    socket.getOutputStream().apply {
                        write(head.toByteArray(Charsets.UTF_8))
                        write(bytes)
                        flush()
                    }
                }
            }
            runCatching { server.close() }
        }
        try {
            block("http://127.0.0.1:" + server.localPort + "/repos/o/r/releases")
        } finally {
            runCatching { server.close() }
            worker.join(10_000)
        }
    }

    @Test
    fun rateLimitMessageIsKept() = runBlocking {
        val body = "{\"message\":\"API rate limit exceeded for 203.0.113.7.\"}"
        withServer(403, body) { url ->
            val error = runCatching { UrlConnectionFetcher.get(url, emptyMap()) }.exceptionOrNull()
            assertTrue(error is UpdateHttpException)
            val http = error as UpdateHttpException
            assertEquals(403, http.status)
            assertTrue(http.message!!, http.message!!.contains("API rate limit exceeded"))
        }
    }

    @Test
    fun htmlErrorBodyIsNotExposed() = runBlocking {
        withServer(500, "<html><body>proxy error</body></html>") { url ->
            val error = runCatching { UrlConnectionFetcher.get(url, emptyMap()) }.exceptionOrNull()
            val http = error as UpdateHttpException
            assertEquals("HTTP 500", http.message)
            assertFalse(http.message!!.contains("<"))
        }
    }

    @Test
    fun longServerMessageIsTruncated() = runBlocking {
        val message = "x".repeat(400)
        withServer(403, "{\"message\":\"" + message + "\"}") { url ->
            val error = runCatching { UrlConnectionFetcher.get(url, emptyMap()) }.exceptionOrNull()
            val http = error as UpdateHttpException
            val text = http.message!!
            assertTrue(text, text.length <= "HTTP 403: ".length + 203)
            assertFalse(text, text.contains("x".repeat(300)))
        }
    }

    @Test
    fun updateCheckReportsTheStatusAndMessage() = runBlocking {
        withServer(404, "{\"message\":\"Not Found\"}") { url ->
            val error = runCatching { UrlConnectionFetcher.get(url, emptyMap()) }.exceptionOrNull()
            val checker = UpdateChecker("o/r") { _, _ -> throw error!! }
            val failed = checker.check("0.1.0") as UpdateCheckResult.Failed
            assertEquals("HTTP 404: Not Found", failed.reason)
        }
    }
}
