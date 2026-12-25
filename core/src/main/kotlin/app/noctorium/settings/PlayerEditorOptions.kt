package app.noctorium.settings

import app.noctorium.language.t

/*
 * What the editor pages let be changed about each part and about the whole, said once here so the phone's and the
 * desktop's inspectors offer the same things under the same names: each app only draws these four kinds of control.
 */

/** One thing the inspector can change about a [T]: a part, a block, or the whole bar or screen. */
sealed interface EditorOption<T> {
    val name: String
    /** Changes with the same key one after another are one change to undo: a slider being dragged. */
    val key: String
    /** Whether it means anything for [value] as it is: the margin only while floating, say. */
    val shownFor: (T) -> Boolean
}

/** One of [labels]. */
class ChoiceOption<T>(
    override val name: String,
    override val key: String,
    val labels: List<String>,
    val chosen: (T) -> Int,
    val pick: (T, Int) -> T,
    override val shownFor: (T) -> Boolean = { true },
) : EditorOption<T>

/** A number of dp in [range]; [auto] names the app's own amount where null means that. */
class NumberOption<T>(
    override val name: String,
    override val key: String,
    val range: IntRange,
    val get: (T) -> Int?,
    val set: (T, Int?) -> T,
    val auto: String? = null,
    /** What the slider starts at when the app's own is turned off. */
    val fallback: Int = range.first,
    val unit: String = "dp",
    override val shownFor: (T) -> Boolean = { true },
) : EditorOption<T>

class ToggleOption<T>(
    override val name: String,
    override val key: String,
    val about: String,
    val get: (T) -> Boolean,
    val set: (T, Boolean) -> T,
    override val shownFor: (T) -> Boolean = { true },
) : EditorOption<T>

/** A colour, as 0xAARRGGBB. */
class ColourOption<T>(
    override val name: String,
    override val key: String,
    val get: (T) -> Long,
    val set: (T, Long) -> T,
    override val shownFor: (T) -> Boolean = { true },
) : EditorOption<T>

private inline fun <T, reified E : Enum<E>> choice(
    name: String, key: String, entries: List<E>, crossinline label: (E) -> String,
    crossinline get: (T) -> E, crossinline set: (T, E) -> T, noinline shownFor: (T) -> Boolean = { true },
) = ChoiceOption<T>(name, key, entries.map { label(it) }, { entries.indexOf(get(it)).coerceAtLeast(0) }, { t, i -> set(t, entries[i]) }, shownFor)

/** The colours the inspector offers as swatches, before "any colour". */
val EDITOR_SWATCHES: List<Long> = listOf(
    0xFF8AB4F8, 0xFF81C995, 0xFFFDD663, 0xFFF28B82, 0xFFFF8BCB, 0xFFC58AF9, 0xFF78D9EC, 0xFFFCAD70, 0xFFFFFFFF, 0xFF9AA0A6, 0xFF202124, 0xFF000000,
)

private fun sizeLabels(element: BarElement): (PartSize) -> String = when (element) {
    BarElement.SPACER, BarElement.SEEK -> { s -> if (s == PartSize.HUGE) t("Fill the gap") else s.displayName }
    else -> { s -> s.displayName }
}

/** What the inspector offers for the bar part [element]. */
fun barPartOptions(element: BarElement): List<EditorOption<BarItem>> = buildList {
    if (element != BarElement.DIVIDER) add(choice(t("Size"), "size", PartSize.entries, sizeLabels(element), { it.size }, { t, v -> t.copy(size = v) }))
    if (element != BarElement.COVER && element != BarElement.SPACER) {
        add(choice(t("Colour"), "colour", PartColour.entries, { it.displayName }, { it.colour }, { t, v -> t.copy(colour = v) }))
        add(ColourOption(t("My colour"), "argb", { it.argb }, { t, v -> t.copy(argb = v) }, shownFor = { it.colour == PartColour.CUSTOM }))
    }
    when (element) {
        BarElement.COVER -> {
            add(choice(t("Shape"), "cover", CoverShape.entries, { it.displayName }, { it.cover }, { t, v -> t.copy(cover = v) }))
            add(ToggleOption(t("Spin while playing"), "spin", t("Turns slowly, like a record."), { it.spin }, { t, v -> t.copy(spin = v) }))
        }
        BarElement.TITLE -> add(choice(t("Shows"), "title", TitleLines.entries, { it.displayName }, { it.title }, { t, v -> t.copy(title = v) }))
        BarElement.TIME -> add(choice(t("Shows"), "time", TimeShown.entries, { it.displayName }, { it.time }, { t, v -> t.copy(time = v) }))
        BarElement.PLAY -> add(choice(t("Button"), "play", PlayStyle.entries, { it.displayName }, { it.play }, { t, v -> t.copy(play = v) }))
        BarElement.SEEK -> add(ToggleOption(t("Times after it"), "timesAfter", t("Both times together after the bar, as a toolbar has them; off, one at each end."), { it.timesAfter }, { t, v -> t.copy(timesAfter = v) }))
        else -> Unit
    }
    add(ChoiceOption(t("Row"), "line", listOf(t("Top"), t("Second"), t("Third")), { it.line.coerceIn(0, CustomPlayerBar.LINES - 1) }, { t, i -> t.copy(line = i) }))
    add(ToggleOption(t("On a panel"), "panel", t("A panel behind it, shared with the parts beside it that are on one."), { it.panel }, { t, v -> t.copy(panel = v) }))
}

/** What the inspector offers for the bar as a whole. */
fun playerBarOptions(): List<EditorOption<CustomPlayerBar>> = listOf(
    NumberOption(t("Height"), "height", CustomPlayerBar.LOWEST..CustomPlayerBar.HIGHEST, { it.height }, { t, v -> t.copy(height = v ?: 64) }),
    choice(t("Progress"), "progress", BarProgress.entries, { it.displayName }, { it.progress }, { t, v -> t.copy(progress = v) }),
    NumberOption(
        t("Line thickness"), "thickness", 1..10, { it.thickness }, { t, v -> t.copy(thickness = v) }, auto = t("The seek bar style's own"), fallback = 3,
        shownFor = { it.progress == BarProgress.TOP || it.progress == BarProgress.BOTTOM },
    ),
    choice(t("Background"), "background", BarBackground.entries, { it.displayName }, { it.background }, { t, v -> t.copy(background = v) }),
    ColourOption(t("Background colour"), "backgroundArgb", { it.backgroundArgb }, { t, v -> t.copy(backgroundArgb = v) }, shownFor = { it.background == BarBackground.CUSTOM }),
    NumberOption(t("Corners"), "corner", 0..32, { it.corner }, { t, v -> t.copy(corner = v ?: 0) }),
    ToggleOption(t("Floating"), "floating", t("Off the edges of the screen, as a card."), { it.floating }, { t, v -> t.copy(floating = v) }),
    NumberOption(t("Room around it"), "margin", 0..32, { it.margin }, { t, v -> t.copy(margin = v ?: 0) }, shownFor = { it.floating }),
    NumberOption(t("Room between parts"), "spacing", 0..24, { it.spacing }, { t, v -> t.copy(spacing = v ?: 0) }),
    NumberOption(t("Room at the ends"), "padding", 0..40, { it.padding }, { t, v -> t.copy(padding = v) }, auto = t("The app's own"), fallback = 12),
    NumberOption(t("Width"), "width", 320..1600, { it.width }, { t, v -> t.copy(width = v) }, auto = t("The whole window"), fallback = 560),
)

private val ALIGNED = NowPlayingBlock.entries.toSet() - NowPlayingBlock.SPACER
private val WIDENED = setOf(
    NowPlayingBlock.SEEKBAR, NowPlayingBlock.VISUALISER, NowPlayingBlock.VOLUME, NowPlayingBlock.QUEUE, NowPlayingBlock.LYRICS,
    NowPlayingBlock.TOOLS, NowPlayingBlock.UP_NEXT,
)

/** The "Lined up" choice: the layout's own way first, then each of [BlockAlign]. */
private fun <T> alignChoice(name: String, own: String, get: (T) -> BlockAlign?, set: (T, BlockAlign?) -> T) = ChoiceOption<T>(
    name, "align", listOf(own) + BlockAlign.entries.map { it.displayName },
    { (get(it)?.ordinal ?: -1) + 1 }, { t, i -> set(t, if (i == 0) null else BlockAlign.entries[i - 1]) },
)
private val COLOURED = setOf(
    NowPlayingBlock.TITLE, NowPlayingBlock.SEEKBAR, NowPlayingBlock.CONTROLS, NowPlayingBlock.INFO, NowPlayingBlock.UP_NEXT,
    NowPlayingBlock.VISUALISER, NowPlayingBlock.QUEUE, NowPlayingBlock.VOLUME, NowPlayingBlock.LIKE,
)
private val SIZED = setOf(
    NowPlayingBlock.COVER, NowPlayingBlock.TITLE, NowPlayingBlock.CONTROLS, NowPlayingBlock.LYRICS, NowPlayingBlock.UP_NEXT,
    NowPlayingBlock.VISUALISER, NowPlayingBlock.INFO, NowPlayingBlock.QUEUE, NowPlayingBlock.SPACER, NowPlayingBlock.LIKE,
)

/** What the inspector offers for the Now playing block [block], on the desktop or the phone. */
fun nowPlayingBlockOptions(block: NowPlayingBlock, desktop: Boolean = false): List<EditorOption<BlockItem>> = buildList {
    if (block in SIZED) {
        val label: (PartSize) -> String = when (block) {
            NowPlayingBlock.SPACER -> { s -> if (s == PartSize.HUGE) t("Fill the room") else s.displayName }
            NowPlayingBlock.QUEUE -> { s -> t("{0} songs", queueLength(s)) }
            else -> { s -> s.displayName }
        }
        add(choice(t("Size"), "size", PartSize.entries, label, { it.size }, { t, v -> t.copy(size = v) }))
    }
    if (block in ALIGNED) add(alignChoice(t("Lined up"), t("As the whole is"), { it.align }, { t, v -> t.copy(align = v) }))
    if (block in WIDENED) add(NumberOption(t("Width"), "width", 30..100, { it.width }, { t, v -> t.copy(width = v) }, auto = t("The app's own"), fallback = 80, unit = "%"))
    if (block != NowPlayingBlock.SPACER) {
        add(NumberOption(t("Room above"), "gap", 0..120, { it.gapAbove }, { t, v -> t.copy(gapAbove = v ?: 0) }))
        add(ToggleOption(t("Next to the one above"), "beside", t("In one row with the block above it, rather than under it."), { it.beside }, { t, v -> t.copy(beside = v) }))
    }
    if (block in COLOURED) {
        add(choice(t("Colour"), "colour", PartColour.entries, { it.displayName }, { it.colour }, { t, v -> t.copy(colour = v) }))
        add(ColourOption(t("My colour"), "argb", { it.argb }, { t, v -> t.copy(argb = v) }, shownFor = { it.colour == PartColour.CUSTOM }))
    }
    when (block) {
        NowPlayingBlock.COVER -> {
            add(choice(t("Shape"), "cover", CoverShape.entries, { it.displayName }, { it.cover }, { t, v -> t.copy(cover = v) }))
            add(ToggleOption(t("Shadow"), "shadow", t("Lifted off the page."), { it.shadow }, { t, v -> t.copy(shadow = v) }))
            add(ToggleOption(t("Spin while playing"), "spin", t("Turns slowly, like a record."), { it.spin }, { t, v -> t.copy(spin = v) }))
        }
        NowPlayingBlock.TITLE -> add(NumberOption(t("Title lines"), "maxLines", 1..4, { it.maxLines }, { t, v -> t.copy(maxLines = v ?: 2) }, unit = ""))
        NowPlayingBlock.CONTROLS -> add(ToggleOption(t("Shuffle and repeat"), "sideButtons", t("Either side of the controls."), { it.sideButtons ?: !desktop }, { t, v -> t.copy(sideButtons = v) }))
        else -> Unit
    }
}

/** What the inspector offers for Now playing as a whole; [desktop] adds how wide it may grow. */
fun nowPlayingOptions(desktop: Boolean): List<EditorOption<CustomNowPlaying>> = buildList {
    add(choice(t("Background"), "background", NowPlayingBackground.entries, { it.displayName }, { it.background }, { t, v -> t.copy(background = v) }))
    add(ColourOption(t("Background colour"), "backgroundArgb", { it.backgroundArgb }, { t, v -> t.copy(backgroundArgb = v) }, shownFor = { it.background == NowPlayingBackground.CUSTOM }))
    add(NumberOption(t("Room at the sides"), "padding", 0..64, { it.padding }, { t, v -> t.copy(padding = v) }, auto = t("The app's own"), fallback = 24))
    add(alignChoice(t("Line everything up"), t("The app's own"), { it.align }, { t, v -> t.copy(align = v) }))
    add(
        ChoiceOption(
            t("Up and down"), "vertical", listOf(t("The app's own")) + VerticalPlace.entries.map { it.displayName },
            { (it.vertical?.ordinal ?: -1) + 1 }, { t, i -> t.copy(vertical = if (i == 0) null else VerticalPlace.entries[i - 1]) },
        ),
    )
    if (desktop) add(NumberOption(t("Widest"), "maxWidth", 360..1600, { it.maxWidth }, { t, v -> t.copy(maxWidth = v ?: 720) }))
    add(NumberOption(t("Left column"), "leftWidth", 20..60, { it.leftWidth }, { t, v -> t.copy(leftWidth = v) }, auto = t("Shares evenly"), fallback = 35, unit = "%", shownFor = { it.placed(NowPlayingZone.LEFT).isNotEmpty() }))
    add(NumberOption(t("Right column"), "rightWidth", 20..60, { it.rightWidth }, { t, v -> t.copy(rightWidth = v) }, auto = t("Shares evenly"), fallback = 35, unit = "%", shownFor = { it.placed(NowPlayingZone.RIGHT).isNotEmpty() }))
}

/** How many songs the Next songs block lists at [size]. */
fun queueLength(size: PartSize): Int = when (size) {
    PartSize.SMALL -> 2
    PartSize.MEDIUM -> 3
    PartSize.LARGE -> 5
    PartSize.HUGE -> 8
}

/** How tall a Space block is at [size], in dp; null for one that takes what room is left. */
fun spacerHeight(size: PartSize): Int? = when (size) {
    PartSize.SMALL -> 12
    PartSize.MEDIUM -> 24
    PartSize.LARGE -> 48
    PartSize.HUGE -> null
}

/** How wide a Space part is at [size], in dp; null for one that takes what room is left. */
fun spacerWidth(size: PartSize): Int? = when (size) {
    PartSize.SMALL -> 6
    PartSize.MEDIUM -> 12
    PartSize.LARGE -> 24
    PartSize.HUGE -> null
}
