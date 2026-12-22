package app.noctorium.playback

import app.noctorium.domain.Artist
import app.noctorium.domain.ProviderType
import app.noctorium.domain.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Songs clicked one after another, faster than mpv starts: the last click wins and only one mpv is left playing.
 *
 * Each click cancels the play before it, as AppState's startPlay does. A cancel that landed while mpv was being
 * spawned used to lose the new process -- the play was cancelled, nothing held it, nothing stopped it -- and
 * two songs played at once. Needs mpv; without it there is nothing to observe and the test stands aside.
 */
class RapidPlayTest {
    private fun track(n: Int) = Track(
        provider = ProviderType.LOCAL,
        id = "rapid-$n",
        title = "Rapid $n",
        artists = listOf(Artist("a", "Nobody", ProviderType.LOCAL)),
        sourceUrl = "https://example.test/rapid-$n",
    )

    private fun mpvsOfThisProcess() = ProcessHandle.current().descendants()
        .filter { it.isAlive && it.info().command().orElse("").contains("mpv", ignoreCase = true) }
        .toList()

    @Test
    fun `the last of many quick plays is the only one playing`() = runBlocking {
        BackendLocator.mpv() ?: return@runBlocking
        val audio = silenceWav() ?: return@runBlocking
        val engine = MpvPlaybackEngine(resolver = YtDlpService(), downloadedFile = { audio }, audioOutput = "null")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            // Warm up, so the clicks land while mpv itself is being started rather than while its options are asked.
            engine.play(track(0))
            var job: Job? = null
            val clicks = 40
            for (n in 1..clicks) {
                job?.cancel()
                job = scope.launch { engine.play(track(n)) }
                // Spread across the start: before the spawn, during it, and after mpv is up.
                delay((n * 7L) % 60)
            }
            job!!.join()
            delay(500)

            assertEquals(PlaybackStatus.PLAYING, engine.state.value.status)
            assertEquals("rapid-$clicks", engine.state.value.track?.id)
            val players = mpvsOfThisProcess()
            assertEquals(1, players.size, "mpv still running: ${players.map { it.pid() }}")
        } finally {
            engine.close()
            mpvsOfThisProcess().forEach { it.destroyForcibly() }
            scope.coroutineContext[Job]?.cancel()
            audio.toFile().delete()
        }
    }

    /** mpv dying is answered by starting its song again, which used to happen over a song chosen in the meantime. */
    @Test
    fun `a song whose player died does not come back over the one chosen since`() = runBlocking {
        BackendLocator.mpv() ?: return@runBlocking
        val audio = silenceWav() ?: return@runBlocking
        val engine = MpvPlaybackEngine(resolver = YtDlpService(), downloadedFile = { audio }, audioOutput = "null")
        try {
            for (n in 1..6) {
                engine.play(track(100 + n))
                mpvsOfThisProcess().forEach { it.destroyForcibly() }
                // Around the quarter of a second the engine takes to notice.
                delay(150L + n * 30)
                engine.play(track(200 + n))
                delay(900)
                assertEquals("rapid-${200 + n}", engine.state.value.track?.id)
                assertEquals(PlaybackStatus.PLAYING, engine.state.value.status)
                assertEquals(1, mpvsOfThisProcess().size)
            }
        } finally {
            engine.close()
            mpvsOfThisProcess().forEach { it.destroyForcibly() }
            audio.toFile().delete()
        }
    }
}
