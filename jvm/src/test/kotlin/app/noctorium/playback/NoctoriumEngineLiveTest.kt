package app.noctorium.playback

import app.noctorium.domain.ProviderType
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * The Noctorium engine in the backend, against YouTube, with no yt-dlp to fall back on: what answers is the engine.
 * Off by default: -Dnoctorium.installTools=true, which needs mpv as well.
 */
class NoctoriumEngineLiveTest {
    private val enabled = System.getProperty("noctorium.installTools") == "true"

    @Test
    fun `chosen, it searches and plays, and put back it does not`() {
        if (!enabled) return
        runBlocking {
            val backend = YtDlpService(executable = { null })
            assertFailsWith<BackendException> { backend.search(ProviderType.YOUTUBE_MUSIC, "daft punk around the world") }
            backend.useNoctoriumEngine(true)
            val found = backend.search(ProviderType.YOUTUBE_MUSIC, "daft punk around the world")
            println(found.take(3).joinToString { "${it.title} by ${it.artistLine} ${it.sourceUrl}" })
            assertTrue(found.size in 3..8 && found.first().title.contains("Around the World"), "$found")
            val engine = MpvPlaybackEngine(backend, audioOutput = "null")
            try {
                engine.play(found.first())
                assertEquals(PlaybackStatus.PLAYING, engine.state.value.status, engine.state.value.errorMessage)
                delay(4_000)
                assertEquals(PlaybackStatus.PLAYING, engine.state.value.status, engine.state.value.errorMessage)
            } finally {
                engine.stop()
                engine.close()
            }
            backend.useNoctoriumEngine(false)
            assertFailsWith<BackendException> { backend.resolveAudio(found.first().sourceUrl) }
        }
    }
}