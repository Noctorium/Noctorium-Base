package app.noctorium.playback

import app.noctorium.core.AppStateHarness
import app.noctorium.core.AppStateHarness.song
import app.noctorium.domain.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChosenPlaybackEngineTest {

    private val standard = AppStateHarness.Engine()
    private val ours = AppStateHarness.Engine()
    private var built = 0

    private fun chosen(build: () -> PlaybackEngine = { built++; ours }) = ChosenPlaybackEngine(standard, build)

    @Test
    fun `standard plays until ours is chosen, and ours is not even built till then`() = runTest {
        val engine = chosen()
        engine.play(song("1"))
        assertEquals(listOf("play 1"), standard.calls)
        assertEquals(0, built)
        assertFalse(engine.oursActive.value)
    }

    @Test
    fun `a change of choice waits for the next song, and the other player stops`() = runTest {
        val engine = chosen()
        engine.play(song("1"))
        engine.useOurs = true
        engine.pause()
        assertEquals(listOf("play 1", "pause"), standard.calls)
        engine.play(song("2"))
        assertEquals("stop", standard.calls.last())
        assertEquals(listOf("play 2"), ours.calls)
        assertTrue(engine.oursActive.value)
    }

    @Test
    fun `the state is whichever is playing`() = runTest {
        val engine = chosen()
        engine.useOurs = true
        engine.play(song("1"))
        yield()
        ours.mutable.update { it.copy(positionMs = 1234) }
        // The state follows on another thread: wait in real time (runTest's delay takes none).
        withContext(Dispatchers.Default) { withTimeout(5_000) { engine.state.first { it.positionMs == 1234L } } }
    }

    @Test
    fun `a song ours cannot play plays on standard, with the reason`() = runTest {
        val failing = object : PlaybackEngine by ours {
            override suspend fun play(track: Track) =
                ours.mutable.update { it.copy(status = PlaybackStatus.ERROR, errorMessage = "HLS is not supported yet") }
        }
        val engine = chosen { failing }
        engine.useOurs = true
        engine.play(song("1"))
        assertEquals(listOf("stop", "play 1"), standard.calls)
        assertFalse(engine.oursActive.value)
        assertTrue(engine.fallback.value!!.contains("HLS"))
    }

    @Test
    fun `ours that cannot load leaves standard playing, said once`() = runTest {
        val engine = chosen { error("no library for this processor") }
        engine.useOurs = true
        engine.play(song("1"))
        engine.play(song("2"))
        assertEquals(listOf("play 1", "play 2"), standard.calls)
        assertNotNull(engine.fallback.value)
        engine.useOurs = false
        engine.play(song("3"))
        assertNull(engine.fallback.value)
    }

    @Test
    fun `settings chosen before ours existed reach it when it is built`() = runTest {
        val engine = chosen()
        engine.setLooping(true)
        engine.setVolume(.3f)
        engine.useOurs = true
        engine.play(song("1"))
        assertTrue(ours.looping)
        assertEquals(.3f, ours.state.value.volume)
    }
}
