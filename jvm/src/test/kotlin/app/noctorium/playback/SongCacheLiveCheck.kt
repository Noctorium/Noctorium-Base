package app.noctorium.playback

import app.noctorium.domain.Artist
import app.noctorium.domain.ProviderType
import app.noctorium.domain.Track
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * A song streamed through a real mpv is kept once mpv has all of it, and plays again from the disk with the server
 * gone. Off unless asked for, because it needs mpv (on PATH, or NOCTORIUM_MPV):
 *
 *     ./gradlew :jvm:test --tests "*SongCacheLiveCheck*" -Dnoctorium.live=true
 */
class SongCacheLiveCheck {
    private val enabled = System.getProperty("noctorium.live") == "true"

    /** Opus in WebM, as YouTube sends it, made by mpv: a WAV has no timestamps for mpv to write its cache out by. */
    private fun tone(mpv: Path, seconds: Int): ByteArray {
        val file = Files.createTempFile("noctorium-tone", ".webm")
        ProcessBuilder(mpv.toString(), "--no-config", "--no-video", "av://lavfi:sine=frequency=440:duration=$seconds", "--o=$file", "--of=webm", "--oac=libopus")
            .redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectErrorStream(true).start().waitFor()
        return Files.readAllBytes(file).also { Files.deleteIfExists(file) }
    }

    /** A real YouTube song, its address found by the Noctorium engine: kept just the same, and played from the disk. */
    @Test
    fun `a song the Noctorium engine found is kept too`() {
        if (!enabled) return
        val mpv = System.getenv("NOCTORIUM_MPV")?.let(Path::of) ?: BackendLocator.mpv() ?: return
        val folder = Files.createTempDirectory("song-cache-engine")
        val cache = SongCache { folder }
        val resolver = YtDlpService().apply { useNoctoriumEngine(true) }
        val track = Track(ProviderType.YOUTUBE_MUSIC, "PzYrr7K1dvU", "Engine cache check", listOf(Artist("n", "Nobody", ProviderType.YOUTUBE_MUSIC)),
            durationMs = 240_000, sourceUrl = "https://music.youtube.com/watch?v=PzYrr7K1dvU")
        val engine = MpvPlaybackEngine(resolver, executable = { mpv }, audioOutput = "null", songCache = cache)
        try {
            runBlocking {
                val started = System.nanoTime()
                engine.play(track)
                assertEquals(PlaybackStatus.PLAYING, engine.state.value.status, engine.state.value.errorMessage)
                val kept = withTimeoutOrNull(60_000) { while (cache.file(track) == null) delay(250); cache.file(track) }
                assertNotNull(kept, "kept within a minute")
                println("engine song kept after ${(System.nanoTime() - started) / 1_000_000} ms: ${Files.size(kept)} bytes")
                assertTrue(Files.size(kept) > 1_000_000, "a whole four-minute song, ${Files.size(kept)} bytes")
                engine.stop()
                assertEquals(kept.toString(), engine.mediaAddress(track))
                engine.play(track)
                delay(1_500)
                assertEquals(PlaybackStatus.PLAYING, engine.state.value.status, engine.state.value.errorMessage)
            }
        } finally {
            engine.close()
            resolver.useNoctoriumEngine(false)
            folder.toFile().deleteRecursively()
        }
    }

    @Test
    fun `a streamed song is kept and plays again with the server gone`() {
        if (!enabled) return
        val mpv = System.getenv("NOCTORIUM_MPV")?.let(Path::of) ?: BackendLocator.mpv() ?: return
        val song = tone(mpv, 30)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/song.webm") { exchange ->
                // Ranges, as YouTube serves them: mpv's cache can be written out only for a stream it can seek in.
                val from = exchange.requestHeaders.getFirst("Range")?.substringAfter("bytes=")?.substringBefore('-')?.toIntOrNull()
                exchange.responseHeaders.add("Content-Type", "audio/webm")
                exchange.responseHeaders.add("Accept-Ranges", "bytes")
                if (from != null) exchange.responseHeaders.add("Content-Range", "bytes $from-${song.size - 1}/${song.size}")
                val start = from ?: 0
                exchange.sendResponseHeaders(if (from != null) 206 else 200, (song.size - start).toLong())
                runCatching { exchange.responseBody.use { it.write(song, start, song.size - start) } }
            }
            start()
        }
        val folder = Files.createTempDirectory("song-cache-live")
        val cache = SongCache { folder }
        val resolver = YtDlpService()
        val track = Track(ProviderType.YOUTUBE_MUSIC, "cachecheck1", "Cache check", listOf(Artist("n", "Nobody", ProviderType.YOUTUBE_MUSIC)),
            durationMs = 30_000, sourceUrl = "https://music.youtube.com/watch?v=cachecheck1")
        resolver.rememberAudio(track.sourceUrl, "http://127.0.0.1:${server.address.port}/song.webm")
        val engine = MpvPlaybackEngine(resolver, executable = { mpv }, audioOutput = "null", songCache = cache)
        try {
            runBlocking {
                engine.play(track)
                assertEquals(PlaybackStatus.PLAYING, engine.state.value.status, engine.state.value.errorMessage)
                val kept = withTimeoutOrNull(15_000) { while (cache.file(track) == null) delay(250); cache.file(track) }
                assertNotNull(kept, "kept within 15 s of starting; the folder holds " + Files.list(folder).use { s -> s.map { "${it.fileName}=${Files.size(it)}" }.toList() })
                assertTrue(Files.size(kept) > song.size / 2, "the whole song, ${Files.size(kept)} bytes of ${song.size}")
                engine.stop()

                server.stop(0)
                assertEquals(kept.toString(), engine.mediaAddress(track))
                engine.play(track)
                delay(1_500)
                assertEquals(PlaybackStatus.PLAYING, engine.state.value.status, engine.state.value.errorMessage)
                assertTrue(engine.state.value.positionMs > 500, "playing from the disk")
            }
        } finally {
            engine.close()
            server.stop(0)
            folder.toFile().deleteRecursively()
        }
    }
}
