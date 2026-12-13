package app.noctorium.settings

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The editor's player bar and Now playing: off and like today's until changed, every part once, and kept in a look. */
class PlayerEditorTest {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    @Test
    fun `off by default, every element once, and a newer build's element put away at the end`() {
        val bar = NoctoriumPreferences().customPlayerBar
        assertFalse(bar.on)
        assertFalse(NoctoriumPreferences().customNowPlaying.on)
        // Already whole, so a look that carries the default comes back equal to it.
        assertEquals(bar, bar.normalised())
        assertEquals(CustomNowPlaying(), CustomNowPlaying().normalised())
        val short = CustomPlayerBar(items = listOf(BarItem(BarElement.PLAY, BarZone.CENTRE), BarItem(BarElement.PLAY, BarZone.END)), height = 500).normalised()
        assertEquals(BarElement.entries.filterNot { it.repeatable }.toSet(), short.items.map { it.element }.toSet())
        assertEquals(BarZone.CENTRE, short.items.first().zone)
        assertTrue(short.items.drop(1).none { it.shown })
        assertEquals(CustomPlayerBar.HIGHEST, short.height)
    }

    @Test
    fun `what 0_58_0 saved still reads as the same bar and layout`() {
        val old = """{"on":true,"items":[{"element":"COVER","zone":"START"},{"element":"TITLE","zone":"START"},
            {"element":"PLAY","zone":"CENTRE","size":"LARGE"},{"element":"LIKE","zone":"END","shown":false}],"height":80,"progress":"BOTTOM"}"""
        val bar = json.decodeFromString(CustomPlayerBar.serializer(), old).normalised()
        assertEquals(listOf(BarElement.COVER, BarElement.TITLE), bar.inZone(BarZone.START).map { it.element })
        assertEquals(PartSize.LARGE, bar.inZone(BarZone.CENTRE).single().size)
        assertEquals(80, bar.height)
        assertEquals(BarBackground.THEME, bar.background)
        assertFalse(bar.floating)
        assertNull(bar.padding)
        val np = json.decodeFromString(CustomNowPlaying.serializer(), """{"on":true,"blocks":[{"block":"TITLE"},{"block":"COVER","size":"SMALL"}]}""").normalised()
        assertEquals(listOf(NowPlayingBlock.TITLE, NowPlayingBlock.COVER), np.shownBlocks.map { it.block })
        assertEquals(NowPlayingBackground.AS_SET, np.background)
    }

    @Test
    fun `moving within a zone, to another, into the tray and back`() {
        val bar = CustomPlayerBar().normalised()
        val cover = bar.items.indexOfFirst { it.element == BarElement.COVER }
        assertEquals(listOf(BarElement.TITLE, BarElement.COVER), bar.moveTo(cover, BarZone.START, 9).inZone(BarZone.START).map { it.element })
        val moved = bar.moveTo(cover, BarZone.END, 0)
        assertEquals(listOf(BarElement.COVER, BarElement.LIKE), moved.inZone(BarZone.END).map { it.element })
        assertEquals(listOf(BarElement.TITLE), moved.inZone(BarZone.START).map { it.element })
        val play = bar.items.indexOfFirst { it.element == BarElement.PLAY }
        val hidden = bar.hide(play)
        assertTrue(hidden.hidden.any { it.value.element == BarElement.PLAY })
        val back = hidden.moveTo(play, BarZone.CENTRE, 1)
        assertEquals(listOf(BarElement.NEXT, BarElement.PLAY), back.inZone(BarZone.CENTRE).map { it.element })
        assertEquals(bar.items.size, back.normalised().items.size)
    }

    @Test
    fun `spaces repeat, hiding one takes it out, and unique parts stay unique`() {
        val bar = CustomPlayerBar().normalised().add(BarElement.SPACER, BarZone.START).add(BarElement.SPACER, BarZone.START).add(BarElement.LIKE, BarZone.START)
        assertEquals(listOf(BarElement.COVER, BarElement.TITLE, BarElement.SPACER, BarElement.SPACER, BarElement.LIKE), bar.inZone(BarZone.START).map { it.element })
        assertEquals(1, bar.items.count { it.element == BarElement.LIKE })
        val one = bar.hide(bar.items.indexOfFirst { it.element == BarElement.SPACER })
        assertEquals(1, one.items.count { it.element == BarElement.SPACER })
        assertTrue(one.hidden.none { it.value.element == BarElement.SPACER })

        val np = CustomNowPlaying().normalised().add(NowPlayingBlock.SPACER).add(NowPlayingBlock.SPACER).add(NowPlayingBlock.LYRICS)
        assertEquals(2, np.shownBlocks.count { it.block == NowPlayingBlock.SPACER })
        assertEquals(NowPlayingBlock.LYRICS, np.shownBlocks.last().block)
        assertEquals(NowPlayingBlock.TOOLS, np.moveTo(np.blocks.indexOfFirst { it.block == NowPlayingBlock.TOOLS }, NowPlayingZone.MIDDLE, 0).shownBlocks.first().block)
    }

    @Test
    fun `every preset is on, already normal, and Like today is today's`() {
        CustomPlayerBar.PRESETS.forEach { assertTrue(it.value.on, it.name); assertEquals(it.value, it.value.normalised(), it.name) }
        CustomNowPlaying.PRESETS.forEach { assertTrue(it.value.on, it.name); assertEquals(it.value, it.value.normalised(), it.name) }
        assertEquals(CustomPlayerBar().normalised().items, CustomPlayerBar.PRESETS.first { it.name == "Like today" }.value.items)
        assertEquals(CustomNowPlaying().normalised().blocks, CustomNowPlaying.PRESETS.first().value.blocks)
    }

    @Test
    fun `every premade bar has a preset, holding the parts it has`() {
        assertEquals(PlayerBarStyle.entries.size, CustomPlayerBar.PRESETS.count { it.phone == false })
        assertEquals(PhonePlayerBarStyle.entries.size, CustomPlayerBar.PRESETS.count { it.phone == true })
        fun shown(bar: CustomPlayerBar) = bar.items.filter { it.shown }.map { it.element }.toSet()
        assertTrue(shown(CustomPlayerBar.of(PlayerBarStyle.TOOLBAR)).containsAll(setOf(BarElement.ADD, BarElement.STOP, BarElement.SEEK, BarElement.VOLUME)))
        assertEquals(PlayStyle.APART, CustomPlayerBar.of(PlayerBarStyle.TOOLBAR).items.single { it.element == BarElement.PLAY }.play)
        assertTrue(BarElement.HOME in shown(CustomPlayerBar.of(PlayerBarStyle.TASKBAR)) && BarElement.CLOCK in shown(CustomPlayerBar.of(PlayerBarStyle.TASKBAR)))
        assertEquals(560, CustomPlayerBar.of(PlayerBarStyle.ISLAND).width)
        // Centred: the controls over the seek bar, in the middle.
        val centred = CustomPlayerBar.of(PlayerBarStyle.CENTERED)
        assertEquals(listOf(0, 1), centred.lines(BarZone.CENTRE))
        assertEquals(listOf(BarElement.SEEK), centred.placed(BarZone.CENTRE, 1).map { it.value.element })
        // Every premade with a seek bar of its own has it in the bar, not put away.
        listOf(PlayerBarStyle.INLINE, PlayerBarStyle.CENTERED, PlayerBarStyle.SPOTLIGHT, PlayerBarStyle.FLOATING, PlayerBarStyle.DISPLAY, PlayerBarStyle.TASKBAR, PlayerBarStyle.TOOLBAR, PlayerBarStyle.TOOLBAR_2)
            .forEach { assertTrue(BarElement.SEEK in shown(CustomPlayerBar.of(it)), it.name) }
        NowPlayingLayout.entries.forEach { l -> CustomNowPlaying.of(l)?.let { assertTrue(it.shownBlocks.isNotEmpty(), l.name) } }
    }

    @Test
    fun `parts move between rows, rows stack, and a stacked row's title is one line`() {
        val bar = CustomPlayerBar(height = 80).normalised()
        val seek = bar.items.indexOfFirst { it.element == BarElement.SEEK }
        val stacked = bar.moveTo(seek, BarZone.CENTRE, 0, line = 1)
        assertEquals(listOf(0, 1), stacked.lines(BarZone.CENTRE))
        assertEquals(3, stacked.boardLines)
        assertEquals(2, bar.boardLines)
        // Moved within its zone without a row named, it keeps its row.
        assertEquals(1, stacked.moveTo(stacked.items.indexOfFirst { it.element == BarElement.SEEK }, BarZone.START, 0).items.single { it.element == BarElement.SEEK }.line)
        assertEquals(2, BarItem(BarElement.PLAY, BarZone.START, line = 9).let { CustomPlayerBar(items = listOf(it)).normalised().items.first().line })
        val title = bar.items.single { it.element == BarElement.TITLE }
        assertTrue(bar.twoLineTitle(title))
        val titleIndex = bar.items.indexOfFirst { it.element == BarElement.TITLE }
        val twoRows = bar.moveTo(seek, BarZone.START, 0, line = 1)
        assertFalse(twoRows.twoLineTitle(twoRows.items.single { it.element == BarElement.TITLE }))
        assertTrue(titleIndex >= 0)
    }

    @Test
    fun `Now playing places - old layouts all in the middle, blocks move between places, columns share the width`() {
        val np = CustomNowPlaying().normalised()
        assertTrue(np.allInMiddle)
        val queue = np.blocks.indexOfFirst { it.block == NowPlayingBlock.QUEUE }
        val right = np.moveTo(queue, NowPlayingZone.RIGHT, 0)
        assertEquals(listOf(NowPlayingZone.MIDDLE, NowPlayingZone.RIGHT), right.zonesInUse)
        assertFalse(right.allInMiddle)
        assertEquals(listOf(NowPlayingZone.MIDDLE to .5f, NowPlayingZone.RIGHT to .5f), right.columns())
        assertEquals(listOf(NowPlayingZone.MIDDLE to .7f, NowPlayingZone.RIGHT to .3f), right.copy(rightWidth = 30).columns().map { it.first to (Math.round(it.second * 10) / 10f) })
        assertEquals(listOf(NowPlayingBlock.QUEUE), right.rows(NowPlayingZone.RIGHT).flatten().map { it.value.block })
        assertEquals(60, CustomNowPlaying(leftWidth = 99).normalised().leftWidth)
        // A block made first in its place has nothing there to sit beside.
        val beside = np.with(queue) { copy(beside = true) }.moveTo(queue, NowPlayingZone.LEFT, 0)
        assertFalse(beside.blocks.single { it.block == NowPlayingBlock.QUEUE }.beside)
        val saved = json.decodeFromString(CustomNowPlaying.serializer(), """{"on":true,"blocks":[{"block":"COVER"}]}""").normalised()
        assertEquals(NowPlayingZone.MIDDLE, saved.blocks.first().zone)
    }

    @Test
    fun `every option reads what it sets`() {
        fun <T> check(value: T, options: List<EditorOption<T>>) = options.forEach { option ->
            when (option) {
                is ChoiceOption -> option.labels.indices.forEach { i -> assertEquals(i, option.chosen(option.pick(value, i)), option.name) }
                is NumberOption -> assertEquals(option.range.last, option.get(option.set(value, option.range.last)), option.name)
                is ToggleOption -> assertTrue(option.get(option.set(value, true)), option.name)
                is ColourOption -> assertEquals(0xFF123456, option.get(option.set(value, 0xFF123456)), option.name)
            }
        }
        BarElement.entries.forEach { check(BarItem(it, BarZone.START), barPartOptions(it)) }
        NowPlayingBlock.entries.forEach { check(BlockItem(it), nowPlayingBlockOptions(it)) }
        check(CustomPlayerBar(), playerBarOptions())
        check(CustomNowPlaying(), nowPlayingOptions(desktop = true))
    }

    @Test
    fun `blocks beside the one above share its row, widths stay in bounds, and the new parts start put away`() {
        val np = CustomNowPlaying(
            blocks = listOf(BlockItem(NowPlayingBlock.TITLE, beside = true), BlockItem(NowPlayingBlock.COVER), BlockItem(NowPlayingBlock.CONTROLS, beside = true, width = 5), BlockItem(NowPlayingBlock.SEEKBAR)),
        ).normalised()
        assertEquals(listOf(listOf(NowPlayingBlock.TITLE), listOf(NowPlayingBlock.COVER, NowPlayingBlock.CONTROLS), listOf(NowPlayingBlock.SEEKBAR)), np.rows(NowPlayingZone.MIDDLE).map { row -> row.map { it.value.block } })
        assertEquals(30, np.blocks.first { it.block == NowPlayingBlock.CONTROLS }.width)
        val bar = CustomPlayerBar().normalised()
        listOf(BarElement.SEEK, BarElement.STOP, BarElement.ADD, BarElement.MENU, BarElement.CLOCK, BarElement.BACK_10, BarElement.FORWARD_10)
            .forEach { e -> assertFalse(bar.items.single { it.element == e }.shown, e.name) }
        assertFalse(CustomNowPlaying().normalised().blocks.single { it.block == NowPlayingBlock.LIKE }.shown)
        val seek = bar.add(BarElement.SEEK, BarZone.CENTRE)
        assertFalse(seek.fills(BarZone.CENTRE))
        assertTrue(seek.with(seek.items.indexOfFirst { it.element == BarElement.SEEK }) { copy(size = PartSize.HUGE) }.fills(BarZone.CENTRE))
    }

    @Test
    fun `a bar too low for two lines puts the artist beside the title`() {
        val title = BarItem(BarElement.TITLE, BarZone.START)
        assertFalse(CustomPlayerBar(height = CustomPlayerBar.LOWEST).twoLineTitle(title))
        assertTrue(CustomPlayerBar().twoLineTitle(title))
        assertTrue(CustomPlayerBar().twoLineTitle(title.copy(size = PartSize.HUGE)))
        // Just above the lowest, two lines would still be cut: they stay on one until there is room.
        assertFalse(CustomPlayerBar(height = 43).twoLineTitle(title))
        // Bigger system text needs a taller bar for two lines.
        assertFalse(CustomPlayerBar(height = 50).twoLineTitle(title, fontScale = 1.3f))
    }

    @Test
    fun `undo and redo, with a dragged slider one change`() {
        val history = EditHistory<Int>()
        history.record(1, "height"); history.record(2, "height"); history.record(3, "height")
        assertEquals(1, history.undo(4))
        assertFalse(history.canUndo)
        assertEquals(4, history.redo(1))
        history.record(4); history.record(5)
        assertEquals(5, history.undo(6))
        assertEquals(4, history.undo(5))
        history.record(4)
        assertFalse(history.canRedo)
    }

    @Test
    fun `a whole look carries both, and wearing it brings them back`() {
        val np = CustomNowPlaying(on = true).normalised().let { it.moveTo(it.blocks.indexOfFirst { b -> b.block == NowPlayingBlock.LYRICS }, NowPlayingZone.MIDDLE, 0) }
        val built = NoctoriumPreferences(customPlayerBar = CustomPlayerBar(on = true, height = 80, floating = true), customNowPlaying = np)
        val look = WholeLook.read(WholeLook.write(built.asLook("Mine")))!!
        val worn = NoctoriumPreferences().wearing(look)
        assertEquals(80, worn.customPlayerBar.height)
        assertTrue(worn.customPlayerBar.floating)
        assertTrue(worn.customNowPlaying.on)
        assertEquals(NowPlayingBlock.LYRICS, worn.customNowPlaying.blocks.first().block)
    }
}
