package app.noctorium.playback

import app.noctorium.domain.Artist
import app.noctorium.domain.ProviderType
import app.noctorium.domain.Track
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assumptions.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Noctorium's own player on a real YouTube song, through yt-dlp: off unless -Dnoctorium.live=true. Heard at volume 0. */
class NoctoriumPlayerLiveCheck {

    @Test
    fun `a YouTube song plays, seeks and says its format`() = runBlocking {
        assumeTrue(System.getProperty("noctorium.live") == "true", "live test: -Dnoctorium.live=true")
        val song = Track(
            provider = ProviderType.YOUTUBE_MUSIC,
            id = "yiBjpuatSC8",
            title = "probe",
            artists = listOf(Artist(id = "probe", name = "probe", provider = ProviderType.YOUTUBE_MUSIC)),
            sourceUrl = "https://music.youtube.com/watch?v=yiBjpuatSC8",
            durationMs = 138_000,
        )
        NoctoriumPlaybackEngine(YtDlpService()).use { engine ->
            engine.setVolume(0f)
            val started = System.currentTimeMillis()
            engine.play(song)
            println("started in ${System.currentTimeMillis() - started} ms: ${engine.state.value}")
            assertEquals(PlaybackStatus.PLAYING, engine.state.value.status, engine.state.value.errorMessage)
            delay(2_000)
            val first = engine.state.value.positionMs
            assertTrue(first in 1_000..3_500, "position after two seconds: $first")
            engine.seekTo(90_000)
            delay(2_000)
            val after = engine.state.value
            println("after the seek: $after")
            assertTrue(after.positionMs in 90_500..93_500, "position after seeking to 1:30: ${after.positionMs}")
            assertEquals(PlaybackStatus.PLAYING, after.status)
            assertTrue(after.format?.describe().orEmpty().isNotEmpty(), "format: ${after.format}")
        }
    }
}
