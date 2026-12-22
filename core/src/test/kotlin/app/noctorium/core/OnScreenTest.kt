package app.noctorium.core

import app.noctorium.connect.ConnectDiscovery
import app.noctorium.connect.NetworkPresence
import app.noctorium.playback.PlaybackEngine
import app.noctorium.playback.PlaybackState
import app.noctorium.playback.positionTickMs
import java.net.DatagramSocket
import kotlin.test.Test
import kotlin.test.assertEquals

/** What rests on a phone while Noctorium is off the screen, and comes back with it. */
class OnScreenTest {
    private class Told : PlaybackEngine by AppStateHarness.Engine() {
        @Volatile var followed = true
        override suspend fun setFollowed(on: Boolean) { followed = on }
    }

    @Test
    fun `the player says where it is less often off the screen, unless something acts on it`() {
        val engine = Told()
        AppStateHarness.state(engine = engine).use { state ->
            state.setOnScreen(false)
            AppStateHarness.waitFor("the player to rest") { !engine.followed }
            state.setCrossfade(5)
            AppStateHarness.waitFor("a crossfade to need it") { engine.followed }
            state.setCrossfade(0)
            AppStateHarness.waitFor("the player to rest again") { !engine.followed }
            state.setOnScreen(true)
            AppStateHarness.waitFor("the screen to need it") { engine.followed }
        }
    }

    @Test
    fun `two seconds apart in the middle of a song, and never past its end`() {
        fun at(position: Long) = PlaybackState(positionMs = position, durationMs = 200_000)
        assertEquals(250, positionTickMs(true, 250, at(10_000)))
        assertEquals(2_000, positionTickMs(false, 250, at(10_000)))
        assertEquals(1_000, positionTickMs(false, 250, at(198_000)))
        assertEquals(250, positionTickMs(false, 250, at(199_900)))
        assertEquals(2_000, positionTickMs(false, 250, PlaybackState(positionMs = 5_000)))
    }

    @Test
    fun `Connect lets the radio rest while quiet, and listens again after`() {
        var held = 0
        val presence = object : NetworkPresence {
            override fun acquire() { held++ }
            override fun release() { held-- }
        }
        val port = DatagramSocket(0).use { it.localPort }
        // Nothing to announce, so nothing is sent.
        val discovery = ConnectDiscovery(presence, ports = listOf(port))
        discovery.quiet = true
        discovery.start({ null }, { null })
        assertEquals(0, held)
        discovery.quiet = false
        assertEquals(1, held)
        discovery.quiet = true
        discovery.quiet = true
        assertEquals(0, held)
        discovery.quiet = false
        discovery.stop()
        assertEquals(0, held)
    }
}