package app.noctorium.settings

import kotlinx.serialization.Serializable

/*
 * The player bar and Now playing as the listener builds them in the editor: what each holds, in which order, at which
 * size and in which colour, and how the whole of it looks. Off until turned on, so every bar and layout there was stays
 * exactly as it was; the editor starts from an arrangement like the Classic bar and the standard Now playing, and every
 * option's default draws what 0.58.0 drew.
 *
 * Parts are edited by their place in the list rather than by what they are, since a space or a divider can be there
 * more than once.
 */

/** What a player bar of one's own can hold. [repeatable] parts may be added any number of times. */
@Serializable
enum class BarElement(val displayName: String, val repeatable: Boolean = false, val onPhone: Boolean = true, val onDesktop: Boolean = true) {
    COVER("Cover"),
    TITLE("Title and artist"),
    LIKE("Like"),
    SHUFFLE("Shuffle"),
    PREVIOUS("Previous"),
    PLAY("Play and pause"),
    NEXT("Next"),
    REPEAT("Repeat"),
    TIME("Time"),
    VOLUME("Volume"),
    LYRICS("Lyrics"),
    QUEUE("Queue"),
    DEVICES("Devices"),
    VISUALISER("Visualiser"),
    SPEED("Speed"),
    SLEEP("Sleep timer"),
    /** A slider to seek with among the buttons, as the Toolbar bar has it; it takes the room left, as the title does. */
    SEEK("Seek bar"),
    STOP("Stop"),
    ADD("Add to a playlist"),
    MENU("Song menu"),
    CLOCK("Clock"),
    BACK_10("Back 10 s"),
    FORWARD_10("Forward 10 s"),
    SPACER("Space", repeatable = true),
    DIVIDER("Divider", repeatable = true),
    ;

    fun availableOn(phone: Boolean) = if (phone) onPhone else onDesktop
}

/** The bar's three places: from its left edge, its middle, and from its right edge. */
@Serializable
enum class BarZone(val displayName: String) { START("Left"), CENTRE("Middle"), END("Right") }

@Serializable
enum class PartSize(val displayName: String, val scale: Float) { SMALL("Small", .8f), MEDIUM("Medium", 1f), LARGE("Large", 1.25f), HUGE("Huge", 1.5f) }

/** Where the bar shows how far into the song it is. [FILL] fills the bar's own background as the song plays. */
@Serializable
enum class BarProgress(val displayName: String) { TOP("Along the top"), BOTTOM("Along the bottom"), FILL("Fills the bar"), NONE("Nowhere") }

/** A part's colour. [THEME] is the colours it had before there was a choice. */
@Serializable
enum class PartColour(val displayName: String) { THEME("Theme"), ACCENT("Accent"), MUTED("Quiet"), COVER("From the cover"), CUSTOM("My colour") }

/** The cover's corners. [ROUNDED] is how each app drew it before there was a choice. */
@Serializable
enum class CoverShape(val displayName: String) { ROUNDED("Rounded"), SQUARE("Square"), CIRCLE("Circle") }

@Serializable
enum class TitleLines(val displayName: String) { BOTH("Title and artist"), TITLE("Title only"), SCROLLING("Scrolling") }

@Serializable
enum class TimeShown(val displayName: String) { BOTH("Played / length"), ELAPSED("Played"), REMAINING("Left") }

/** The play button. [STANDARD] is the app's own button. */
@Serializable
enum class PlayStyle(val displayName: String) { STANDARD("The app's own"), ICON("Just the icon"), FILLED("Filled circle") }

/** Behind the bar. [THEME] is the bar as it was. */
@Serializable
enum class BarBackground(val displayName: String) { THEME("Theme"), COVER_COLOUR("Cover colour"), BLURRED_COVER("Blurred cover"), CLEAR("See-through"), CUSTOM("My colour") }

/** A colour of one's own's default: Noctorium's blue. */
const val EDITOR_BLUE = 0xFF8AB4F8

@Serializable
data class BarItem(
    val element: BarElement,
    val zone: BarZone,
    val size: PartSize = PartSize.MEDIUM,
    val shown: Boolean = true,
    val colour: PartColour = PartColour.THEME,
    val argb: Long = EDITOR_BLUE,
    /** For the cover. */
    val cover: CoverShape = CoverShape.ROUNDED,
    /** For the cover: turns slowly while the song plays, like a record. */
    val spin: Boolean = false,
    /** For the title. */
    val title: TitleLines = TitleLines.BOTH,
    /** For the time. */
    val time: TimeShown = TimeShown.BOTH,
    /** For the play button. */
    val play: PlayStyle = PlayStyle.STANDARD,
    /** For the seek bar: both times together after it, as a toolbar has them, rather than one at each end. */
    val timesAfter: Boolean = true,
)

/** The room a Seek bar part takes, in dp, at [size]; null for one that takes what room is left. */
fun seekWidth(size: PartSize): Int? = when (size) {
    PartSize.SMALL -> 120
    PartSize.MEDIUM -> 200
    PartSize.LARGE -> 320
    PartSize.HUGE -> null
}

/** The seconds the Back and Forward parts jump by. */
const val JUMP_MS = 10_000L

/** One of the editor's starting points. */
data class EditorPreset<T>(val name: String, val about: String, val value: T)

@Serializable
data class CustomPlayerBar(
    /** Drawn in place of the bar chosen under Player bar. */
    val on: Boolean = false,
    /** In order; each shown part is drawn in its zone, in this order there. See [normalised]. */
    val items: List<BarItem> = DEFAULT_ITEMS,
    /** How tall, in dp: [LOWEST] to [HIGHEST]. */
    val height: Int = 64,
    val progress: BarProgress = BarProgress.TOP,
    /** How thick the progress line is, in dp; null for the progress style's own. */
    val thickness: Int? = null,
    val background: BarBackground = BarBackground.THEME,
    val backgroundArgb: Long = 0xFF1E1F24,
    /** Rounded corners, in dp, 0 to 32. */
    val corner: Int = 0,
    /** Off the screen's edges, as a card, [margin] dp from them. */
    val floating: Boolean = false,
    val margin: Int = 10,
    /** Room between parts, in dp. */
    val spacing: Int = 0,
    /** Room at the bar's ends, in dp; null for the app's own. */
    val padding: Int? = null,
) {
    /**
     * Every part that can be there only once, there exactly once -- one a newer build added put away, hidden; spaces
     * and dividers as many times as they were put there, and the hidden ones gone; every number within bounds.
     */
    fun normalised(): CustomPlayerBar {
        val unique = mutableSetOf<BarElement>()
        val ordered = items.filter { if (it.element.repeatable) it.shown else unique.add(it.element) }
        val missing = BarElement.entries.filter { !it.repeatable && it !in unique }.map { BarItem(it, BarZone.END, shown = false) }
        return copy(
            items = ordered + missing,
            height = height.coerceIn(LOWEST, HIGHEST),
            thickness = thickness?.coerceIn(1, 10),
            corner = corner.coerceIn(0, 32),
            margin = margin.coerceIn(0, 32),
            spacing = spacing.coerceIn(0, 24),
            padding = padding?.coerceIn(0, 40),
        )
    }

    /** Whether [zone] holds a part that takes what room is left: a space or a seek bar set to fill the gap. */
    fun fills(zone: BarZone): Boolean = inZone(zone).any {
        (it.element == BarElement.SPACER && spacerWidth(it.size) == null) || (it.element == BarElement.SEEK && seekWidth(it.size) == null)
    }

    /**
     * Whether the title part [item] has room for the title over the artist; a lower bar puts them on one line, so the
     * artist is not cut in half. Two lines take about 36 dp at Medium (grown by the system's [fontScale]), and the bar
     * keeps a few dp above and below.
     */
    fun twoLineTitle(item: BarItem, fontScale: Float = 1f): Boolean = height >= 36 * item.size.scale * fontScale + 8

    /** What [zone] draws, in its order. */
    fun inZone(zone: BarZone): List<BarItem> = items.filter { it.zone == zone && it.shown }

    /** What [zone] draws, with each part's place in [items], for editing. */
    fun placed(zone: BarZone): List<IndexedValue<BarItem>> = items.withIndex().filter { it.value.zone == zone && it.value.shown }

    /** The parts put away: in the editor's tray. */
    val hidden: List<IndexedValue<BarItem>> get() = items.withIndex().filter { !it.value.shown }

    /** The part at [index] changed by [change]. */
    fun with(index: Int, change: BarItem.() -> BarItem): CustomPlayerBar =
        copy(items = items.mapIndexed { i, it -> if (i == index) it.change() else it })

    /** The part at [index], shown, and moved to be the [at]th part drawn in [zone] (past the end: the last). */
    fun moveTo(index: Int, zone: BarZone, at: Int): CustomPlayerBar {
        val item = items.getOrNull(index) ?: return this
        val rest = items.toMutableList().apply { removeAt(index) }
        val there = rest.withIndex().filter { it.value.zone == zone && it.value.shown }
        val to = when {
            there.isEmpty() -> rest.size
            at >= there.size -> there.last().index + 1
            else -> there[at.coerceAtLeast(0)].index
        }
        rest.add(to, item.copy(zone = zone, shown = true))
        return copy(items = rest)
    }

    /** The part at [index] put away; a space or a divider is taken out instead, since more can be added. */
    fun hide(index: Int): CustomPlayerBar {
        val item = items.getOrNull(index) ?: return this
        return if (item.element.repeatable) copy(items = items.filterIndexed { i, _ -> i != index }) else with(index) { copy(shown = false) }
    }

    /** [element] at the end of [zone]: a new one if it can repeat, else the one there is, moved there. */
    fun add(element: BarElement, zone: BarZone): CustomPlayerBar {
        val at = placed(zone).size
        if (element.repeatable) return copy(items = items + BarItem(element, zone)).let { it.moveTo(it.items.lastIndex, zone, at) }
        val index = items.indexOfFirst { it.element == element }
        return if (index < 0) copy(items = items + BarItem(element, zone)) else moveTo(index, zone, at)
    }

    companion object {
        const val LOWEST = 40
        const val HIGHEST = 120
        val DEFAULT_ITEMS = listOf(
            BarItem(BarElement.COVER, BarZone.START),
            BarItem(BarElement.TITLE, BarZone.START),
            BarItem(BarElement.SHUFFLE, BarZone.CENTRE, shown = false),
            BarItem(BarElement.PREVIOUS, BarZone.CENTRE, shown = false),
            BarItem(BarElement.PLAY, BarZone.CENTRE),
            BarItem(BarElement.NEXT, BarZone.CENTRE),
            BarItem(BarElement.REPEAT, BarZone.CENTRE, shown = false),
            BarItem(BarElement.LIKE, BarZone.END),
            BarItem(BarElement.TIME, BarZone.END, shown = false),
        ).let { today -> today + BarElement.entries.filter { e -> !e.repeatable && today.none { it.element == e } }.map { BarItem(it, BarZone.END, shown = false) } }

        private fun bar(vararg parts: Pair<BarElement, BarZone>, change: CustomPlayerBar.() -> CustomPlayerBar = { this }) =
            CustomPlayerBar(on = true, items = parts.map { (e, z) -> BarItem(e, z) }).change().normalised()

        private val S = BarZone.START
        private val C = BarZone.CENTRE
        private val E = BarZone.END

        /** Where the editor can start from; the first is the bar it starts as. */
        val PRESETS: List<EditorPreset<CustomPlayerBar>> = listOf(
            EditorPreset("Like today", "Cover, title, play, next and like", CustomPlayerBar(on = true).normalised()),
            EditorPreset("Minimal", "Just the song and play", bar(BarElement.COVER to S, BarElement.TITLE to S, BarElement.PLAY to E)),
            EditorPreset(
                "Full controls", "Every button in the middle",
                bar(
                    BarElement.COVER to S, BarElement.TITLE to S, BarElement.SHUFFLE to C, BarElement.PREVIOUS to C, BarElement.PLAY to C,
                    BarElement.NEXT to C, BarElement.REPEAT to C, BarElement.LIKE to E, BarElement.TIME to E,
                ),
            ),
            EditorPreset(
                "Floating pill", "A rounded card off the edges, round cover",
                bar(BarElement.COVER to S, BarElement.TITLE to S, BarElement.PLAY to E, BarElement.NEXT to E) {
                    copy(floating = true, corner = 32, margin = 12, progress = BarProgress.FILL).with(0) { copy(cover = CoverShape.CIRCLE, spin = true) }
                },
            ),
            EditorPreset(
                "Big", "Taller, with large buttons",
                bar(BarElement.COVER to S, BarElement.TITLE to S, BarElement.PREVIOUS to E, BarElement.PLAY to E, BarElement.NEXT to E) {
                    copy(height = 88).let { b -> b.items.indices.fold(b) { acc, i -> acc.with(i) { if (shown) copy(size = PartSize.LARGE) else this } } }
                },
            ),
            EditorPreset(
                "Desk", "Buttons in the middle, tools on the right",
                bar(
                    BarElement.COVER to S, BarElement.TITLE to S, BarElement.LIKE to S, BarElement.SHUFFLE to C, BarElement.PREVIOUS to C,
                    BarElement.PLAY to C, BarElement.NEXT to C, BarElement.REPEAT to C, BarElement.TIME to E, BarElement.LYRICS to E,
                    BarElement.QUEUE to E, BarElement.VOLUME to E,
                ) { copy(height = 72) },
            ),
            EditorPreset(
                "Toolbar style", "Buttons, the song, then a seek bar that fills the gap and the volume",
                bar(
                    BarElement.PREVIOUS to S, BarElement.PLAY to S, BarElement.NEXT to S, BarElement.DIVIDER to S, BarElement.COVER to S,
                    BarElement.TITLE to S, BarElement.SEEK to E, BarElement.VOLUME to E,
                ) { copy(progress = BarProgress.NONE).let { b -> b.with(b.items.indexOfFirst { it.element == BarElement.SEEK }) { copy(size = PartSize.HUGE) } } },
            ),
            EditorPreset(
                "Colourful", "The bar in the cover's colour",
                bar(BarElement.COVER to S, BarElement.TITLE to S, BarElement.LIKE to E, BarElement.PLAY to E, BarElement.NEXT to E) {
                    copy(background = BarBackground.COVER_COLOUR, corner = 16, floating = true, margin = 8)
                },
            ),
        )
    }
}

/** What a Now playing of one's own is built of, top to bottom. */
@Serializable
enum class NowPlayingBlock(val displayName: String, val repeatable: Boolean = false, val onPhone: Boolean = true, val onDesktop: Boolean = true) {
    COVER("Cover"),
    TITLE("Title and artist"),
    SEEKBAR("Seek bar"),
    CONTROLS("Controls"),
    TOOLS("Buttons"),
    LYRICS("Lyrics"),
    UP_NEXT("Up next"),
    VISUALISER("Visualiser"),
    ARTIST("Follow the artist"),
    INFO("Album"),
    QUEUE("Next songs"),
    VOLUME("Volume"),
    LIKE("Like and the song menu"),
    SPACER("Space", repeatable = true),
    ;

    fun availableOn(phone: Boolean) = if (phone) onPhone else onDesktop
}

/** Which way a block lines up; null on a block is the app's own way. */
@Serializable
enum class BlockAlign(val displayName: String) { START("Left"), CENTRE("Middle"), END("Right") }

/** Where the blocks sit up and down when none of them takes the room left; null on the layout is the app's own. */
@Serializable
enum class VerticalPlace(val displayName: String) { TOP("Top"), MIDDLE("Middle"), BOTTOM("Bottom") }

/** Behind Now playing. [AS_SET] is the backdrop chosen under Now playing. */
@Serializable
enum class NowPlayingBackground(val displayName: String) {
    AS_SET("As set in Now playing"), BLURRED_COVER("Blurred cover"), COVER_GRADIENT("Cover colour"), PLAIN("Plain"), CUSTOM("My colour")
}

@Serializable
data class BlockItem(
    val block: NowPlayingBlock,
    val shown: Boolean = true,
    val size: PartSize = PartSize.MEDIUM,
    val align: BlockAlign? = null,
    /** Room above it, in dp. */
    val gapAbove: Int = 0,
    val colour: PartColour = PartColour.THEME,
    val argb: Long = EDITOR_BLUE,
    /** For the cover. */
    val cover: CoverShape = CoverShape.ROUNDED,
    val shadow: Boolean = false,
    val spin: Boolean = false,
    /** For the title: how many lines the title may take. */
    val maxLines: Int = 2,
    /** For the controls: shuffle and repeat either side; null for the app's own -- the phone has them, the desktop not. */
    val sideButtons: Boolean? = null,
    /** How much of the width it takes, in percent; null for the app's own. */
    val width: Int? = null,
    /** Drawn in one row with the block above it rather than under it. */
    val beside: Boolean = false,
)

@Serializable
data class CustomNowPlaying(
    /** Drawn in place of the layout chosen under Now playing. */
    val on: Boolean = false,
    /** Top to bottom. See [normalised]. */
    val blocks: List<BlockItem> = DEFAULT_BLOCKS,
    val background: NowPlayingBackground = NowPlayingBackground.AS_SET,
    val backgroundArgb: Long = 0xFF16171B,
    /** Room at the sides, in dp; null for the app's own. */
    val padding: Int? = null,
    /** How wide it may be on a big window, in dp. */
    val maxWidth: Int = 720,
    /** How every block lines up unless it says otherwise; null for the app's own. */
    val align: BlockAlign? = null,
    /** Up and down, when no block takes the room left. */
    val vertical: VerticalPlace? = null,
) {
    fun normalised(): CustomNowPlaying {
        val unique = mutableSetOf<NowPlayingBlock>()
        val ordered = blocks.filter { if (it.block.repeatable) it.shown else unique.add(it.block) }
            .map { it.copy(gapAbove = it.gapAbove.coerceIn(0, 120), maxLines = it.maxLines.coerceIn(1, 4), width = it.width?.coerceIn(30, 100)) }
        val missing = NowPlayingBlock.entries.filter { !it.repeatable && it !in unique }.map { BlockItem(it, shown = false) }
        return copy(blocks = ordered + missing, padding = padding?.coerceIn(0, 64), maxWidth = maxWidth.coerceIn(360, 1600))
    }

    val shownBlocks: List<BlockItem> get() = blocks.filter { it.shown }

    /** The blocks drawn, with each one's place in [blocks], for editing. */
    val placed: List<IndexedValue<BlockItem>> get() = blocks.withIndex().filter { it.value.shown }

    val hidden: List<IndexedValue<BlockItem>> get() = blocks.withIndex().filter { !it.value.shown }

    /** The blocks drawn, top to bottom, each row the blocks set beside the one above them; most rows hold one. */
    val rows: List<List<IndexedValue<BlockItem>>> get() = placed.fold(mutableListOf<MutableList<IndexedValue<BlockItem>>>()) { rows, block ->
        if (block.value.beside && rows.isNotEmpty()) rows.last().add(block) else rows.add(mutableListOf(block))
        rows
    }

    fun with(index: Int, change: BlockItem.() -> BlockItem): CustomNowPlaying =
        copy(blocks = blocks.mapIndexed { i, it -> if (i == index) it.change() else it })

    /** The block at [index], shown, and moved to be the [at]th block drawn. */
    fun moveTo(index: Int, at: Int): CustomNowPlaying {
        val item = blocks.getOrNull(index) ?: return this
        val rest = blocks.toMutableList().apply { removeAt(index) }
        val there = rest.withIndex().filter { it.value.shown }
        val to = when {
            there.isEmpty() -> 0
            at >= there.size -> there.last().index + 1
            else -> there[at.coerceAtLeast(0)].index
        }
        rest.add(to, item.copy(shown = true))
        return copy(blocks = rest)
    }

    fun hide(index: Int): CustomNowPlaying {
        val item = blocks.getOrNull(index) ?: return this
        return if (item.block.repeatable) copy(blocks = blocks.filterIndexed { i, _ -> i != index }) else with(index) { copy(shown = false) }
    }

    fun add(block: NowPlayingBlock): CustomNowPlaying {
        val at = placed.size
        if (block.repeatable) return copy(blocks = blocks + BlockItem(block, gapAbove = 24)).let { it.moveTo(it.blocks.lastIndex, at) }
        val index = blocks.indexOfFirst { it.block == block }
        return if (index < 0) copy(blocks = blocks + BlockItem(block)) else moveTo(index, at)
    }

    companion object {
        val DEFAULT_BLOCKS = listOf(
            BlockItem(NowPlayingBlock.COVER),
            BlockItem(NowPlayingBlock.TITLE),
            BlockItem(NowPlayingBlock.SEEKBAR),
            BlockItem(NowPlayingBlock.CONTROLS),
            BlockItem(NowPlayingBlock.TOOLS),
            BlockItem(NowPlayingBlock.LYRICS, shown = false),
            BlockItem(NowPlayingBlock.UP_NEXT, shown = false),
            BlockItem(NowPlayingBlock.VISUALISER, shown = false),
        ).let { today -> today + NowPlayingBlock.entries.filter { b -> !b.repeatable && today.none { it.block == b } }.map { BlockItem(it, shown = false) } }

        private fun layout(vararg blocks: BlockItem, change: CustomNowPlaying.() -> CustomNowPlaying = { this }) =
            CustomNowPlaying(on = true, blocks = blocks.toList()).change().normalised()

        val PRESETS: List<EditorPreset<CustomNowPlaying>> = listOf(
            EditorPreset("Like today", "Cover, title, seek bar, controls and buttons", CustomNowPlaying(on = true).normalised()),
            EditorPreset(
                "Big cover", "The cover as big as it goes, round-cornered and lifted",
                layout(
                    BlockItem(NowPlayingBlock.COVER, size = PartSize.HUGE, shadow = true), BlockItem(NowPlayingBlock.TITLE, size = PartSize.LARGE),
                    BlockItem(NowPlayingBlock.SEEKBAR), BlockItem(NowPlayingBlock.CONTROLS, size = PartSize.LARGE),
                ),
            ),
            EditorPreset(
                "Lyrics first", "Lyrics where the cover was",
                layout(
                    BlockItem(NowPlayingBlock.TITLE, align = BlockAlign.START), BlockItem(NowPlayingBlock.LYRICS, size = PartSize.HUGE),
                    BlockItem(NowPlayingBlock.SEEKBAR), BlockItem(NowPlayingBlock.CONTROLS), BlockItem(NowPlayingBlock.TOOLS),
                ),
            ),
            EditorPreset(
                "Record", "A spinning round cover over the sound",
                layout(
                    BlockItem(NowPlayingBlock.COVER, cover = CoverShape.CIRCLE, spin = true, shadow = true), BlockItem(NowPlayingBlock.VISUALISER),
                    BlockItem(NowPlayingBlock.TITLE), BlockItem(NowPlayingBlock.SEEKBAR), BlockItem(NowPlayingBlock.CONTROLS),
                ) { copy(background = NowPlayingBackground.COVER_GRADIENT) },
            ),
            EditorPreset(
                "Minimal", "Cover, title and play",
                layout(BlockItem(NowPlayingBlock.COVER), BlockItem(NowPlayingBlock.TITLE), BlockItem(NowPlayingBlock.CONTROLS, sideButtons = false)),
            ),
            EditorPreset(
                "Side by side", "A small cover with the song and the controls beside it, lined up on the left",
                layout(
                    BlockItem(NowPlayingBlock.COVER, size = PartSize.SMALL), BlockItem(NowPlayingBlock.TITLE, beside = true),
                    BlockItem(NowPlayingBlock.SEEKBAR, gapAbove = 16), BlockItem(NowPlayingBlock.CONTROLS), BlockItem(NowPlayingBlock.LIKE, beside = true),
                    BlockItem(NowPlayingBlock.QUEUE, gapAbove = 16),
                ) { copy(align = BlockAlign.START, vertical = VerticalPlace.TOP) },
            ),
            EditorPreset(
                "Everything", "Every block there is",
                layout(
                    BlockItem(NowPlayingBlock.COVER), BlockItem(NowPlayingBlock.TITLE), BlockItem(NowPlayingBlock.ARTIST), BlockItem(NowPlayingBlock.INFO),
                    BlockItem(NowPlayingBlock.SEEKBAR), BlockItem(NowPlayingBlock.CONTROLS), BlockItem(NowPlayingBlock.TOOLS),
                    BlockItem(NowPlayingBlock.VISUALISER, size = PartSize.SMALL), BlockItem(NowPlayingBlock.QUEUE, size = PartSize.SMALL),
                ),
            ),
        )
    }
}

/**
 * The editor's undo and redo: what each change replaced, up to [cap] of them. Changes that share a [record] key one
 * after another -- a slider being dragged -- are one change.
 */
class EditHistory<T>(private val cap: Int = 50) {
    private val back = ArrayDeque<T>()
    private val ahead = ArrayDeque<T>()
    private var lastKey: String? = null

    val canUndo: Boolean get() = back.isNotEmpty()
    val canRedo: Boolean get() = ahead.isNotEmpty()

    /** [before] is what the change about to be made replaces. */
    fun record(before: T, key: String? = null) {
        if (key != null && key == lastKey && back.isNotEmpty()) return
        lastKey = key
        back.addLast(before)
        if (back.size > cap) back.removeFirst()
        ahead.clear()
    }

    /** What to go back to from [now], or null when there is nothing to undo. */
    fun undo(now: T): T? = back.removeLastOrNull()?.also { ahead.addLast(now); lastKey = null }

    fun redo(now: T): T? = ahead.removeLastOrNull()?.also { back.addLast(now); lastKey = null }
}
