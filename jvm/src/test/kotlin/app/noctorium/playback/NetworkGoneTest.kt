package app.noctorium.playback

import app.noctorium.domain.ProviderType
import app.noctorium.domain.Track
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The network gone part-way into a song, with the real mpv: what was loaded plays, the clock stops with it, and the
 * song is asked for again from there. Off by default, as it needs mpv: -Dnoctorium.installTools=true.
 */
class NetworkGoneTest {
    private val enabled = System.getProperty("noctorium.installTools") == "true"

    @Test
    fun `what was loaded plays to its end and the song carries on when the network is back`() {
        if (!enabled) return
        // A minute of 8 kHz sound, 16 kB a second, of which the first connection gets about eight seconds.
        val sound = 960_000
        val wav = ByteBuffer.allocate(44 + sound).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()).putInt(36 + sound).put("WAVEfmt ".toByteArray()).putInt(16)
            putShort(1).putShort(1).putInt(8_000).putInt(16_000).putShort(2).putShort(16)
            put("data".toByteArray()).putInt(sound)
        }.array()
        val back = java.util.concurrent.atomic.AtomicBoolean(false)
        ServerSocket(0, 50, InetAddress.getLoopbackAddress()).use { server ->
            thread(isDaemon = true) {
                while (!server.isClosed) {
                    val socket = runCatching { server.accept() }.getOrNull() ?: break
                    thread(isDaemon = true) {
                        runCatching {
                            val lines = socket.getInputStream().bufferedReader()
                            val from = generateSequence { lines.readLine()?.takeIf { it.isNotEmpty() } }.toList()
                                .firstNotNullOfOrNull { Regex("(?i)range: bytes=(\\d+)-.*").matchEntire(it)?.groupValues?.get(1)?.toInt() } ?: 0
                            val out = socket.getOutputStream()
                            out.write(
                                ("HTTP/1.1 206 Partial Content\r\nAccept-Ranges: bytes\r\nContent-Type: audio/wav\r\n" +
                                    "Content-Range: bytes $from-${wav.size - 1}/${wav.size}\r\nContent-Length: ${wav.size - from}\r\n\r\n").toByteArray(),
                            )
                            // Silent, not closed, as a network that has gone is.
                            if (back.get()) out.write(wav, from, wav.size - from) else out.write(wav, from, (128_000 - from).coerceAtLeast(0))
                            out.flush()
                            Thread.sleep(120_000)
                        }
                    }
                }
            }
            val engine = MpvPlaybackEngine(YtDlpService(), audioOutput = "null")
            try {
                runBlocking {
                    val track = Track(
                        provider = ProviderType.RADIO, id = "gone", title = "gone", artists = emptyList(),
                        sourceUrl = "http://127.0.0.1:${server.localPort}/a.wav",
                    )
                    engine.play(track)
                    assertEquals(PlaybackStatus.PLAYING, engine.state.value.status, engine.state.value.errorMessage)
                    delay(15_000)
                    val held = engine.state.value
                    assertEquals(PlaybackStatus.PLAYING, held.status, "gave up on it: ${held.errorMessage}")
                    assertTrue(held.positionMs in 6_000..9_000, "played what it had, and no further: ${held.positionMs}")
                    back.set(true)
                    withTimeout(40_000) { engine.state.first { it.status == PlaybackStatus.PLAYING && it.positionMs > 10_000 } }
                }
            } finally {
                runBlocking { engine.stop() }
                engine.close()
            }
        }
    }
}
