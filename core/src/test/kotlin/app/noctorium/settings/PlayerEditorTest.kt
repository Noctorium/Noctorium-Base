package app.noctorium.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The editor's player bar and Now playing: off and like today's until changed, every part once, and kept in a look. */
class PlayerEditorTest {
    @Test
    fun `off by default, every element once, and a newer build's element put away at the end`() {
        val bar = NoctoriumPreferences().customPlayerBar
        assertFalse(bar.on)
        assertFalse(NoctoriumPreferences().customNowPlaying.on)
        assertEquals(BarElement.entries.toSet(), bar.items.map { it.element }.toSet())
        val short = CustomPlayerBar(items = listOf(BarItem(BarElement.PLAY, BarZone.CENTRE), BarItem(BarElement.PLAY, BarZone.END)), height = 500).normalised()
        assertEquals(BarElement.entries.size, short.items.size)
        assertEquals(BarZone.CENTRE, short.items.first().zone)
        assertTrue(short.items.drop(1).none { it.shown })
        assertEquals(CustomPlayerBar.HIGHEST, short.height)
    }

    @Test
    fun `moving stays inside the zone, and at the ends it stays put`() {
        val bar = CustomPlayerBar()
        assertEquals(listOf(BarElement.TITLE, BarElement.COVER), bar.moved(BarElement.COVER, 1).items.filter { it.zone == BarZone.START }.map { it.element })
        assertEquals(bar, bar.moved(BarElement.COVER, -1))
        assertEquals(listOf(BarElement.PLAY, BarElement.NEXT), bar.inZone(BarZone.CENTRE).map { it.element })
        val np = CustomNowPlaying().moved(NowPlayingBlock.TOOLS, -10)
        assertEquals(NowPlayingBlock.TOOLS, np.blocks.first().block)
        assertEquals(NowPlayingBlock.entries.size, np.normalised().blocks.size)
    }

    @Test
    fun `a whole look carries both, and wearing it brings them back`() {
        val built = NoctoriumPreferences(customPlayerBar = CustomPlayerBar(on = true, height = 80), customNowPlaying = CustomNowPlaying(on = true).moved(NowPlayingBlock.LYRICS, -5))
        val look = WholeLook.read(WholeLook.write(built.asLook("Mine")))!!
        val worn = NoctoriumPreferences().wearing(look)
        assertEquals(80, worn.customPlayerBar.height)
        assertTrue(worn.customNowPlaying.on)
        assertEquals(NowPlayingBlock.LYRICS, worn.customNowPlaying.blocks.first().block)
    }
}