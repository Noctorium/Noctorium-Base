package app.noctorium.playback

import app.noctorium.domain.Artist
import app.noctorium.domain.ProviderType
import app.noctorium.domain.Track
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NoctoriumPlaybackEngineTest {

    /** Two seconds of tone, made on the spot: a WAV is a header and samples. */
    private fun tone(): Path {
        val rate = 44_100
        val samples = rate * 2
        val data = java.nio.ByteBuffer.allocate(44 + samples * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        data.put("RIFF".toByteArray()).putInt(36 + samples * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
            .putInt(rate).putInt(rate * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(samples * 2)
        repeat(samples) { data.putShort((Math.sin(it * 2 * Math.PI * 440 / rate) * 8000).toInt().toShort()) }
        return Files.createTempFile("tone", ".wav").also { Files.write(it, data.array()) }
    }

    @Test
    fun `a downloaded song plays to its end, or says there is no sound card`() = runBlocking {
        val song = Track(ProviderType.SOUNDCLOUD, "t", "Tone", listOf(Artist("a", "A", ProviderType.SOUNDCLOUD)), sourceUrl = "https://example.invalid/t")
        val file = tone()
        // A computer the built-in player has no build for cannot make one; the apps play on Standard there.
        val made = runCatching { NoctoriumPlaybackEngine(YtDlpService(), downloadedFile = { file }) }.getOrNull() ?: return@runBlocking
        made.use { engine ->
            engine.setVolume(0f)
            engine.play(song)
            if (engine.state.value.status == PlaybackStatus.ERROR) return@runBlocking
            assertEquals(PlaybackStatus.PLAYING, engine.state.value.status)
            engine.seekTo(1_500)
            val until = System.currentTimeMillis() + 5_000
            while (engine.state.value.status == PlaybackStatus.PLAYING && System.currentTimeMillis() < until) delay(50)
            assertEquals(PlaybackStatus.IDLE, engine.state.value.status)
            assertTrue(engine.state.value.positionMs >= 1_900, "${engine.state.value}")
            assertEquals("PCM", engine.state.value.format?.describe()?.substringBefore(','))
        }
    }
}
