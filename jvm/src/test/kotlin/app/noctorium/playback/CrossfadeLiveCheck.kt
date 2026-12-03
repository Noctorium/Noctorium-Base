package app.noctorium.playback

import app.noctorium.domain.Artist
import app.noctorium.domain.ProviderType
import app.noctorium.domain.Track
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A crossfade against a real mpv playing to its null output: the old song's player stays while the new one
 * comes up, and is gone once the fade is over. Off unless asked for, because it needs mpv:
 *
 *     ./gradlew :jvm:test --tests "*CrossfadeLiveCheck*" -Dnoctorium.live=true
 */
class CrossfadeLiveCheck {
    private val enabled = System.getProperty("noctorium.live") == "true"

    private fun noise(seconds: Int): Path {
        val frames = 48_000 * seconds
        val data = ByteBuffer.allocate(frames * 4).order(ByteOrder.LITTLE_ENDIAN)
        val random = Random(3)
        repeat(frames * 2) { data.putShort(random.nextInt(-1_000, 1_000).toShort()) }
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + data.capacity()); put("WAVE".toByteArray())
            put("fmt ".toByteArray()); putInt(16); putShort(1); putShort(2); putInt(48_000)
            putInt(48_000 * 4); putShort(4); putShort(16)
            put("data".toByteArray()); putInt(data.capacity())
        }
        return Files.createTempFile("noctorium-fade", ".wav").also { Files.write(it, header.array() + data.array()) }
    }

    private fun players(): Int =
        ProcessHandle.current().children().filter { it.info().command().orElse("").contains("mpv", ignoreCase = true) }.count().toInt()

    private fun track(id: String, file: Path) =
        Track(ProviderType.LOCAL, id, id, listOf(Artist("n", "Nobody", ProviderType.LOCAL)), durationMs = 20_000, sourceUrl = file.toUri().toString())

    @Test
    fun `the song playing fades out under the next and then goes`() {
        if (!enabled) return
        val a = noise(20)
        val b = noise(20)
        val files = mapOf("a" to a, "b" to b)
        val engine = MpvPlaybackEngine(YtDlpService(), downloadedFile = { files[it.id] }, audioOutput = "null")
        try {
            runBlocking {
                engine.setCrossfade(2_000)
                engine.play(track("a", a))
                assertEquals(PlaybackStatus.PLAYING, engine.state.value.status, engine.state.value.errorMessage)
                delay(1_000)
                engine.play(track("b", b))
                assertEquals(PlaybackStatus.PLAYING, engine.state.value.status)
                assertEquals("b", engine.state.value.track?.id)
                assertEquals(2, players(), "both songs while the fade lasts")
                delay(2_500)
                assertEquals(1, players(), "only the new song once it is over")

                // With no crossfade, the song before goes at once.
                engine.setCrossfade(0)
                engine.play(track("a", a))
                assertEquals(1, players())
            }
        } finally {
            engine.close()
            Files.deleteIfExists(a)
            Files.deleteIfExists(b)
        }
    }
}
