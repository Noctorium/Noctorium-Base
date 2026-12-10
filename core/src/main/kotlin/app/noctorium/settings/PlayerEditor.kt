package app.noctorium.settings

import kotlinx.serialization.Serializable

/*
 * The player bar and Now playing as the listener builds them in the editor: what each holds, in which order and at
 * which size. Off until turned on, so every bar and layout there was stays exactly as it was; the editor starts from
 * an arrangement like the Classic bar and the standard Now playing.
 */

/** What a player bar of one's own can hold. */
@Serializable
enum class BarElement(val displayName: String) {
    COVER("Cover"),
    TITLE("Title and artist"),
    LIKE("Like"),
    SHUFFLE("Shuffle"),
    PREVIOUS("Previous"),
    PLAY("Play and pause"),
    NEXT("Next"),
    REPEAT("Repeat"),
    TIME("Time"),
}

/** The bar's three places: from its left edge, its middle, and from its right edge. */
@Serializable
enum class BarZone(val displayName: String) { START("Left"), CENTRE("Middle"), END("Right") }

@Serializable
enum class PartSize(val displayName: String, val scale: Float) { SMALL("Small", .8f), MEDIUM("Medium", 1f), LARGE("Large", 1.25f) }

/** Where the bar shows how far into the song it is. */
@Serializable
enum class BarProgress(val displayName: String) { TOP("Along the top"), BOTTOM("Along the bottom"), NONE("Nowhere") }

@Serializable
data class BarItem(val element: BarElement, val zone: BarZone, val size: PartSize = PartSize.MEDIUM, val shown: Boolean = true)

@Serializable
data class CustomPlayerBar(
    /** Drawn in place of the bar chosen under Player bar. */
    val on: Boolean = false,
    /** Every element once, in order; each is drawn in its zone, in this order there. See [normalised]. */
    val items: List<BarItem> = DEFAULT_ITEMS,
    /** How tall, in dp: [LOWEST] to [HIGHEST]. */
    val height: Int = 64,
    val progress: BarProgress = BarProgress.TOP,
) {
    /** Every element exactly once, the ones a newer build added put away at the end; the height within bounds. */
    fun normalised(): CustomPlayerBar {
        val seen = items.distinctBy { it.element }
        val missing = BarElement.entries.filter { e -> seen.none { it.element == e } }.map { BarItem(it, BarZone.END, shown = false) }
        return copy(items = seen + missing, height = height.coerceIn(LOWEST, HIGHEST))
    }

    /** What [zone] draws, in its order. */
    fun inZone(zone: BarZone): List<BarItem> = items.filter { it.zone == zone && it.shown }

    /** [element] changed by [change]. */
    fun with(element: BarElement, change: BarItem.() -> BarItem): CustomPlayerBar =
        copy(items = items.map { if (it.element == element) it.change() else it })

    /** [element] moved [by] places among those in its zone; it stays where it is at either end. */
    fun moved(element: BarElement, by: Int): CustomPlayerBar {
        val item = items.firstOrNull { it.element == element } ?: return this
        val zone = items.filter { it.zone == item.zone }
        val to = (zone.indexOf(item) + by).coerceIn(0, zone.lastIndex)
        val reordered = zone.toMutableList().apply { remove(item); add(to, item) }
        val rest = reordered.iterator()
        return copy(items = items.map { if (it.zone == item.zone) rest.next() else it })
    }

    companion object {
        const val LOWEST = 48
        const val HIGHEST = 112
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
        )
    }
}

/** What a Now playing of one's own is built of, top to bottom. */
@Serializable
enum class NowPlayingBlock(val displayName: String) {
    COVER("Cover"),
    TITLE("Title and artist"),
    SEEKBAR("Seek bar"),
    CONTROLS("Controls"),
    TOOLS("Buttons"),
    LYRICS("Lyrics"),
    UP_NEXT("Up next"),
    VISUALISER("Visualiser"),
}

@Serializable
data class BlockItem(val block: NowPlayingBlock, val shown: Boolean = true, val size: PartSize = PartSize.MEDIUM)

@Serializable
data class CustomNowPlaying(
    /** Drawn in place of the layout chosen under Now playing. */
    val on: Boolean = false,
    /** Every block once, top to bottom. See [normalised]. */
    val blocks: List<BlockItem> = DEFAULT_BLOCKS,
) {
    fun normalised(): CustomNowPlaying {
        val seen = blocks.distinctBy { it.block }
        return copy(blocks = seen + NowPlayingBlock.entries.filter { b -> seen.none { it.block == b } }.map { BlockItem(it, shown = false) })
    }

    val shownBlocks: List<BlockItem> get() = blocks.filter { it.shown }

    fun with(block: NowPlayingBlock, change: BlockItem.() -> BlockItem): CustomNowPlaying =
        copy(blocks = blocks.map { if (it.block == block) it.change() else it })

    fun moved(block: NowPlayingBlock, by: Int): CustomNowPlaying {
        val at = blocks.indexOfFirst { it.block == block }.takeIf { it >= 0 } ?: return this
        val to = (at + by).coerceIn(0, blocks.lastIndex)
        return copy(blocks = blocks.toMutableList().apply { add(to, removeAt(at)) })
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
        )
    }
}
