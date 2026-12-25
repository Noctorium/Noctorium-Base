package app.noctorium.lyrics

import app.noctorium.net.Http
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LettersTest {
    @Test
    fun `only lyrics in another script need it`() {
        listOf("夜に駆ける", "Привет", "사랑해", "Καλημέρα", "Oh 愛 oh").forEach { assertTrue(Letters.foreign(it), it) }
        listOf("", "♪ ♪", "Où es-tu, größer señorita?", "1, 2, 3!", "Tiếng Việt").forEach { assertFalse(Letters.foreign(it), it) }
    }

    @Test
    fun `a song is asked about once, and works offline after that`() {
        val folder = Files.createTempDirectory("noctorium-letters")
        val asked = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.createContext("/api/letters") { exchange ->
            asked.incrementAndGet()
            val answer = """{"lines":["privet",null]}""".encodeToByteArray()
            exchange.sendResponseHeaders(200, answer.size.toLong())
            exchange.responseBody.use { it.write(answer) }
        }
        server.start()
        val address = "http://127.0.0.1:${server.address.port}"
        try {
            runBlocking {
                assertEquals(listOf("privet", null), Letters(Http(), folder, address).of(listOf("привет", "hello")))
                // An answer for another number of lines is no answer.
                assertNull(Letters(Http(), folder, address).of(listOf("привет")))
                assertEquals(2, asked.get())
                server.stop(0)
                assertEquals(listOf("privet", null), Letters(Http(), folder, address).of(listOf("привет", "hello")))
                assertNull(Letters(Http(), folder, address).of(listOf("другая")))
            }
        } finally {
            server.stop(0)
            folder.toFile().deleteRecursively()
        }
    }
}
