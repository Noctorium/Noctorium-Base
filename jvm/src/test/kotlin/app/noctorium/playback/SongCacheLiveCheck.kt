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

    /** The next song saved ahead from its address, then played: from the disk, and sooner than streamed. */
    @Test
    fun `a song loaded ahead plays from the disk at once`() {
        if (!enabled) return
        val mpv = System.getenv("NOCTORIUM_MPV")?.let(Path::of) ?: BackendLocator.mpv() ?: return
        val folder = Files.createTempDirectory("song-cache-ahead")
        val cache = SongCache { folder }
        val resolver = YtDlpService().apply { useNoctoriumEngine(true) }
        val track = Track(ProviderType.YOUTUBE_MUSIC, "PzYrr7K1dvU", "Ahead check", listOf(Artist("n", "Nobody", ProviderType.YOUTUBE_MUSIC)),
            durationMs = 240_000, sourceUrl = "https://music.youtube.com/watch?v=PzYrr7K1dvU")
        val levels = SongLevels { folder.resolve("song-levels.json") }
        val engine = MpvPlaybackEngine(resolver, executable = { mpv }, audioOutput = "null", songCache = cache, songLevels = levels)
        suspend fun toSound(player: MpvPlaybackEngine): Long {
            val pressed = System.nanoTime()
            player.play(track)
            withTimeoutOrNull(10_000) { while (player.state.value.positionMs <= 0) delay(10) }
            return (System.nanoTime() - pressed) / 1_000_000
        }
        try {
            runBlocking {
                val address = resolver.resolveAudio(track.sourceUrl)
                val streamed = MpvPlaybackEngine(resolver, executable = { mpv }, audioOutput = "null")
                try { println("streamed, from play to sound: ${toSound(streamed)} ms") } finally { streamed.close() }
                engine.setSameLoudness(true)
                val loading = System.nanoTime()
                engine.loadAhead(track, address)
                val kept = assertNotNull(cache.file(track), "saved ahead")
                println("loaded ahead in ${(System.nanoTime() - loading) / 1_000_000} ms: ${Files.size(kept)} bytes, ${kept.fileName}")
                // Measured as soon as it is saved, so it starts at its own level.
                val level = assertNotNull(withTimeoutOrNull(15_000) { while (levels.level(track) == null) delay(100); levels.level(track) }, "measured")
                println("measured ${(System.nanoTime() - loading) / 1_000_000} ms after the load began: $level, plays ${SongLevels.gainDb(level)} dB")
                assertTrue(Files.size(kept) > 1_000_000)
                assertEquals(kept.toString(), engine.mediaAddress(track))
                println("from the disk, from play to sound: ${toSound(engine)} ms")
                assertEquals(PlaybackStatus.PLAYING, engine.state.value.status, engine.state.value.errorMessage)
            }
        } finally {
            engine.close()
            resolver.useNoctoriumEngine(false)
            folder.toFile().deleteRecursively()
        }
    }

    /** Repeat-one goes round, streamed with the cache on and again from the kept file. */
    @Test
    fun `repeat-one loops a streamed song and its kept copy`() {
        if (!enabled) return
        val mpv = System.getenv("NOCTORIUM_MPV")?.let(Path::of) ?: BackendLocator.mpv() ?: return
        val song = tone(mpv, 6)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/song.webm") { exchange ->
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
        val folder = Files.createTempDirectory("song-cache-loop")
        val cache = SongCache { folder }
        val resolver = YtDlpService()
        val track = Track(ProviderType.YOUTUBE_MUSIC, "loopcheck1", "Loop check", listOf(Artist("n", "Nobody", ProviderType.YOUTUBE_MUSIC)),
            durationMs = 6_000, sourceUrl = "https://music.youtube.com/watch?v=loopcheck1")
        resolver.rememberAudio(track.sourceUrl, "http://127.0.0.1:${server.address.port}/song.webm")
        val engine = MpvPlaybackEngine(resolver, executable = { mpv }, audioOutput = "null", songCache = cache)
        try {
            runBlocking {
                engine.setLooping(true)
                for (round in listOf("streamed", "kept")) {
                    engine.play(track)
                    val looped = withTimeoutOrNull(20_000) { while (engine.state.value.loops < 2) delay(200); true }
                    println("$round: ${engine.state.value.status} loops=${engine.state.value.loops} at ${engine.state.value.positionMs} kept=${cache.file(track) != null}")
                    assertNotNull(looped, "$round went round twice; ${engine.state.value}")
                    assertEquals(PlaybackStatus.PLAYING, engine.state.value.status, round)
                    engine.stop()
                }
            }
        } finally {
            engine.close()
            server.stop(0)
            folder.toFile().deleteRecursively()
        }
    }

    /** How loud each whole second of a WAV mpv wrote is, from its fmt chunk: 16-bit or float. */
    private fun secondsLoudness(wav: Path): List<Double> {
        // The first 20 seconds at most: mpv writes a file far faster than it would play, and on repeat without end.
        val head = Files.newInputStream(wav).use { it.readNBytes(4_000_000) }
        val b = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN)
        var at = 12
        var channels = 2; var rate = 48_000; var bits = 16; var float = false
        while (at + 8 <= b.limit()) {
            val id = String(ByteArray(4) { b.get(at + it) })
            val size = b.getInt(at + 4)
            if (id == "fmt ") { float = b.getShort(at + 8).toInt() == 3; channels = b.getShort(at + 10).toInt(); rate = b.getInt(at + 12); bits = b.getShort(at + 22).toInt() }
            if (id == "data") { at += 8; break }
            at += 8 + size
        }
        val frame = channels * bits / 8
        val frames = (b.limit() - at) / frame
        return (0 until frames / rate).map { s ->
            var sum = 0.0
            for (f in 0 until rate) {
                val p = at + (s * rate + f) * frame
                val v = if (float) b.getFloat(p).toDouble() else b.getShort(p) / 32768.0
                sum += v * v
            }
            kotlin.math.sqrt(sum / rate)
        }
    }

    /**
     * What the speaker gets, not only where the clock is: mpv writes its sound to a WAV, and every second of it has the tone,
     * on repeat-one past the first time round, and played once to its end with the player finishing.
     */
    @Test
    fun `repeat-one keeps its sound, and a song played to its end finishes`() {
        if (!enabled) return
        val mpv = System.getenv("NOCTORIUM_MPV")?.let(Path::of) ?: BackendLocator.mpv() ?: return
        val song = tone(mpv, 6)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/song.webm") { exchange ->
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
        val folder = Files.createTempDirectory("song-cache-sound")
        val cache = SongCache { folder }
        val resolver = YtDlpService()
        val track = Track(ProviderType.YOUTUBE_MUSIC, "soundcheck1", "Sound check", listOf(Artist("n", "Nobody", ProviderType.YOUTUBE_MUSIC)),
            durationMs = 6_000, sourceUrl = "https://music.youtube.com/watch?v=soundcheck1")
        resolver.rememberAudio(track.sourceUrl, "http://127.0.0.1:${server.address.port}/song.webm")
        // mpv's pcm output writes audiodump.wav where mpv runs, which is here.
        val wav = Path.of("audiodump.wav")
        val engine = MpvPlaybackEngine(resolver, executable = { mpv }, audioOutput = "pcm", songCache = cache)
        try {
            runBlocking {
                for (round in listOf("streamed", "kept")) {
                    Files.deleteIfExists(wav)
                    engine.setLooping(true)
                    engine.play(track)
                    delay(2_000)
                    val loudness = secondsLoudness(wav)
                    println("repeat-one $round: ${loudness.size} s written, quietest second ${loudness.minOrNull()}")
                    assertTrue(loudness.size >= 13, "$round: past the first time round, ${loudness.size} s")
                    engine.stop()
                    // The last second may be cut where it stopped.
                    assertTrue(loudness.dropLast(1).all { it > 0.05 }, "$round: sound in every second: $loudness")
                }
                // At the speed it plays, so the end is the end and not a stream cut short: mpv's file output races ahead.
                val live = MpvPlaybackEngine(resolver, executable = { mpv }, audioOutput = "null", songCache = cache)
                try {
                    live.play(track)
                    val ended = withTimeoutOrNull(15_000) { while (live.state.value.status != PlaybackStatus.IDLE) delay(100); true }
                    println("played once to its end: ${live.state.value.status}")
                    assertNotNull(ended, "a song played to its end finishes, for the queue to move on: ${live.state.value}")
                } finally {
                    live.close()
                }
            }
        } finally {
            engine.close()
            server.stop(0)
            Files.deleteIfExists(wav)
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
