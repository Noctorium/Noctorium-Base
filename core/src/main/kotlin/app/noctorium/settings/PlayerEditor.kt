package app.noctorium.settings

import app.noctorium.language.t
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
enum class BarElement(displayName: String, val repeatable: Boolean = false, val onPhone: Boolean = true, val onDesktop: Boolean = true) {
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
    /** The Taskbar bar's start button: opens Now playing. */
    HOME("Start button"),
    SPACER("Space", repeatable = true),
    DIVIDER("Divider", repeatable = true),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)

    fun availableOn(phone: Boolean) = if (phone) onPhone else onDesktop
}

/** The bar's three places: from its left edge, its middle, and from its right edge. */
@Serializable
enum class BarZone(displayName: String) { START("Left"), CENTRE("Middle"), END("Right") ; private val displayNameInEnglish = displayName; val displayName: String get() = t(displayNameInEnglish) }

@Serializable
enum class PartSize(displayName: String, val scale: Float) { SMALL("Small", .8f), MEDIUM("Medium", 1f), LARGE("Large", 1.25f), HUGE("Huge", 1.5f) ; private val displayNameInEnglish = displayName; val displayName: String get() = t(displayNameInEnglish) }

/** Where the bar shows how far into the song it is. [FILL] fills the bar's own background as the song plays. */
@Serializable
enum class BarProgress(displayName: String) { TOP("Along the top"), BOTTOM("Along the bottom"), FILL("Fills the bar"), NONE("Nowhere") ; private val displayNameInEnglish = displayName; val displayName: String get() = t(displayNameInEnglish) }

/** A part's colour. [THEME] is the colours it had before there was a choice. */
@Serializable
enum class PartColour(displayName: String) { THEME("Theme"), ACCENT("Accent"), MUTED("Quiet"), COVER("From the cover"), CUSTOM("My colour") ; private val displayNameInEnglish = displayName; val displayName: String get() = t(displayNameInEnglish) }

/** The cover's corners. [ROUNDED] is how each app drew it before there was a choice. */
@Serializable
enum class CoverShape(displayName: String) { ROUNDED("Rounded"), SQUARE("Square"), CIRCLE("Circle") ; private val displayNameInEnglish = displayName; val displayName: String get() = t(displayNameInEnglish) }

@Serializable
enum class TitleLines(displayName: String) { BOTH("Title and artist"), TITLE("Title only"), SCROLLING("Scrolling") ; private val displayNameInEnglish = displayName; val displayName: String get() = t(displayNameInEnglish) }

@Serializable
enum class TimeShown(displayName: String) { BOTH("Played / length"), ELAPSED("Played"), REMAINING("Time left") ; private val displayNameInEnglish = displayName; val displayName: String get() = t(displayNameInEnglish) }

/** The play button. [STANDARD] is the app's own button. */
@Serializable
enum class PlayStyle(displayName: String) { STANDARD("The app's own"), ICON("Just the icon"), FILLED("Filled circle"), APART("Play and pause apart") ; private val displayNameInEnglish = displayName; val displayName: String get() = t(displayNameInEnglish) }

/** Behind the bar. [THEME] is the bar as it was. */
@Serializable
enum class BarBackground(displayName: String) {
    THEME("Theme"), COVER_COLOUR("Cover colour"), BLURRED_COVER("Blurred cover"), CLEAR("See-through"), CUSTOM("My colour"),
    /** The cover's colour at the start, fading out along the bar, as the Spotlight bar has it. */
    COVER_FADE("Cover colour, fading"),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
}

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
    /** Which of its place's rows it is on, 0 to 2, top first: a place with parts on more than one stacks its rows. */
    val line: Int = 0,
    /** On a panel: neighbouring parts on one share it, as the Display bar's display and the Taskbar's tray are. */
    val panel: Boolean = false,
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

/** One of the editor's starting points; [phone] true for the phone's alone, false for the desktop's, null for both. */
data class EditorPreset<T>(val name: String, val about: String, val value: T, val phone: Boolean? = null) {
    fun shownOn(phone: Boolean) = this.phone == null || this.phone == phone
}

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
    /** How wide, in dp, centred in the window, as the Island bar is; null for the window's whole width. */
    val width: Int? = null,
) {
    /**
     * Every part that can be there only once, there exactly once -- one a newer build added put away, hidden; spaces
     * and dividers as many times as they were put there, and the hidden ones gone; every number within bounds.
     */
    fun normalised(): CustomPlayerBar {
        val unique = mutableSetOf<BarElement>()
        val ordered = items.filter { if (it.element.repeatable) it.shown else unique.add(it.element) }.map { it.copy(line = it.line.coerceIn(0, LINES - 1)) }
        val missing = BarElement.entries.filter { !it.repeatable && it !in unique }.map { BarItem(it, BarZone.END, shown = false) }
        return copy(
            items = ordered + missing,
            height = height.coerceIn(LOWEST, HIGHEST),
            thickness = thickness?.coerceIn(1, 10),
            corner = corner.coerceIn(0, 32),
            margin = margin.coerceIn(0, 32),
            spacing = spacing.coerceIn(0, 24),
            padding = padding?.coerceIn(0, 40),
            width = width?.coerceIn(320, 1600),
        )
    }

    /** Whether [zone] holds a part that takes what room is left: a space or a seek bar set to fill the gap. */
    fun fills(zone: BarZone): Boolean = inZone(zone).any(::fillsGap)

    /** Whether row [line] of [zone] holds a part that takes what room is left. */
    fun fills(zone: BarZone, line: Int): Boolean = inZone(zone).any { it.line == line && fillsGap(it) }

    private fun fillsGap(it: BarItem) =
        (it.element == BarElement.SPACER && spacerWidth(it.size) == null) || (it.element == BarElement.SEEK && seekWidth(it.size) == null)

    /**
     * Whether the title part [item] has room for the title over the artist; a lower bar, or a row of a place stacked
     * in rows, puts them on one line, so the artist is not cut in half. Two lines take about 36 dp at Medium (grown by
     * the system's [fontScale]), and the bar keeps a few dp above and below.
     */
    fun twoLineTitle(item: BarItem, fontScale: Float = 1f): Boolean =
        height / lines(item.zone).size.coerceAtLeast(1) >= 36 * item.size.scale * fontScale + 8

    /** What [zone] draws, in its order. */
    fun inZone(zone: BarZone): List<BarItem> = items.filter { it.zone == zone && it.shown }

    /** What [zone] draws, with each part's place in [items], for editing. */
    fun placed(zone: BarZone): List<IndexedValue<BarItem>> = items.withIndex().filter { it.value.zone == zone && it.value.shown }

    /** What row [line] of [zone] draws, with each part's place in [items]. */
    fun placed(zone: BarZone, line: Int): List<IndexedValue<BarItem>> = placed(zone).filter { it.value.line == line }

    /** The rows [zone] has parts on, top first; most places have one. */
    fun lines(zone: BarZone): List<Int> = inZone(zone).map { it.line }.distinct().sorted()

    /** How many rows the editor's board shows: those in use and one more to drop a part on, up to [LINES]. */
    val boardLines: Int get() = ((items.filter { it.shown }.maxOfOrNull { it.line } ?: 0) + 2).coerceAtMost(LINES)

    /** The parts put away: in the editor's tray. */
    val hidden: List<IndexedValue<BarItem>> get() = items.withIndex().filter { !it.value.shown }

    /** The part at [index] changed by [change]. */
    fun with(index: Int, change: BarItem.() -> BarItem): CustomPlayerBar =
        copy(items = items.mapIndexed { i, it -> if (i == index) it.change() else it })

    /**
     * The part at [index], shown, and moved to be the [at]th part drawn in row [line] of [zone] (past the end: the
     * last); a part put back from the tray goes on the top row unless told otherwise.
     */
    fun moveTo(index: Int, zone: BarZone, at: Int, line: Int = items.getOrNull(index)?.takeIf { it.shown }?.line ?: 0): CustomPlayerBar {
        val item = items.getOrNull(index) ?: return this
        val row = line.coerceIn(0, LINES - 1)
        val rest = items.toMutableList().apply { removeAt(index) }
        val there = rest.withIndex().filter { it.value.zone == zone && it.value.shown && it.value.line == row }
        val to = when {
            there.isEmpty() -> rest.size
            at >= there.size -> there.last().index + 1
            else -> there[at.coerceAtLeast(0)].index
        }
        rest.add(to, item.copy(zone = zone, shown = true, line = row))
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

        /** The most rows a place can stack. */
        const val LINES = 3

        private fun p(e: BarElement, z: BarZone, line: Int = 0, size: PartSize = PartSize.MEDIUM, panel: Boolean = false, change: BarItem.() -> BarItem = { this }) =
            BarItem(e, z, size = size, line = line, panel = panel).change()

        private fun parts(vararg items: BarItem, change: CustomPlayerBar.() -> CustomPlayerBar = { this }) =
            CustomPlayerBar(on = true, items = items.toList(), progress = BarProgress.NONE).change().normalised()

        private val transport = arrayOf(p(BarElement.PREVIOUS, S), p(BarElement.PLAY, S), p(BarElement.NEXT, S))
        private val fullTransport = arrayOf(p(BarElement.SHUFFLE, S), *transport, p(BarElement.REPEAT, S), p(BarElement.LIKE, S))
        private fun seekFill(z: BarZone, line: Int = 0, timesAfter: Boolean = false) = p(BarElement.SEEK, z, line, PartSize.HUGE) { copy(timesAfter = timesAfter) }

        /** The desktop's premade bar [style], built of parts, as near as parts can draw it. */
        fun of(style: PlayerBarStyle): CustomPlayerBar = when (style) {
            PlayerBarStyle.INLINE -> parts(*fullTransport, p(BarElement.COVER, S), p(BarElement.TITLE, S), seekFill(C), p(BarElement.VOLUME, E), p(BarElement.QUEUE, E))
            PlayerBarStyle.STACKED -> parts(
                p(BarElement.COVER, S), p(BarElement.TITLE, S), p(BarElement.LIKE, S), p(BarElement.SHUFFLE, C), p(BarElement.PREVIOUS, C), p(BarElement.PLAY, C),
                p(BarElement.NEXT, C), p(BarElement.REPEAT, C), p(BarElement.VOLUME, E), p(BarElement.QUEUE, E),
            ) { copy(progress = BarProgress.TOP, height = 72) }
            PlayerBarStyle.CENTERED -> parts(
                p(BarElement.COVER, S), p(BarElement.TITLE, S), p(BarElement.LIKE, S), p(BarElement.SHUFFLE, C), p(BarElement.PREVIOUS, C), p(BarElement.PLAY, C),
                p(BarElement.NEXT, C), p(BarElement.REPEAT, C), p(BarElement.SEEK, C, line = 1, size = PartSize.LARGE) { copy(timesAfter = false) },
                p(BarElement.VOLUME, E), p(BarElement.QUEUE, E),
            ) { copy(height = 84) }
            PlayerBarStyle.SLIM -> parts(
                p(BarElement.COVER, S, size = PartSize.SMALL), p(BarElement.TITLE, S), p(BarElement.TIME, E), p(BarElement.SHUFFLE, E), p(BarElement.PREVIOUS, E),
                p(BarElement.PLAY, E, size = PartSize.SMALL), p(BarElement.NEXT, E), p(BarElement.REPEAT, E), p(BarElement.VOLUME, E),
            ) { copy(height = LOWEST, progress = BarProgress.TOP, thickness = 2) }
            PlayerBarStyle.SLIM_LEFT -> parts(
                p(BarElement.SHUFFLE, S), p(BarElement.PREVIOUS, S), p(BarElement.PLAY, S) { copy(play = PlayStyle.ICON) }, p(BarElement.NEXT, S),
                p(BarElement.REPEAT, S), p(BarElement.COVER, S, size = PartSize.SMALL), p(BarElement.TITLE, S), p(BarElement.VOLUME, E),
            ) { copy(height = LOWEST, progress = BarProgress.TOP, thickness = 2) }
            PlayerBarStyle.SPOTLIGHT -> parts(
                p(BarElement.COVER, S, size = PartSize.HUGE), p(BarElement.TITLE, C, size = PartSize.LARGE), seekFill(C, line = 1),
                p(BarElement.PREVIOUS, E, size = PartSize.LARGE), p(BarElement.PLAY, E, size = PartSize.LARGE) { copy(play = PlayStyle.FILLED) },
                p(BarElement.NEXT, E, size = PartSize.LARGE), p(BarElement.REPEAT, E),
            ) { copy(height = 116, background = BarBackground.COVER_FADE) }
            PlayerBarStyle.FLOATING -> parts(*fullTransport, p(BarElement.COVER, S), p(BarElement.TITLE, S), seekFill(C), p(BarElement.VOLUME, E), p(BarElement.QUEUE, E)) {
                copy(floating = true, corner = 24, margin = 12)
            }
            PlayerBarStyle.ISLAND -> parts(
                p(BarElement.COVER, S), p(BarElement.TITLE, S), p(BarElement.PREVIOUS, E), p(BarElement.PLAY, E), p(BarElement.NEXT, E),
            ) { copy(width = 560, floating = true, corner = 32, margin = 12, progress = BarProgress.BOTTOM, thickness = 3, height = 60) }
            PlayerBarStyle.DISPLAY -> parts(
                *transport, p(BarElement.COVER, C, size = PartSize.LARGE, panel = true), p(BarElement.TITLE, C, panel = true),
                p(BarElement.SEEK, C, line = 1, size = PartSize.HUGE, panel = true) { copy(timesAfter = true) },
                p(BarElement.VOLUME, E), p(BarElement.QUEUE, E),
            ) { copy(height = 88) }
            PlayerBarStyle.TASKBAR -> parts(
                p(BarElement.HOME, S), *transport, p(BarElement.COVER, S, size = PartSize.SMALL, panel = true), p(BarElement.TITLE, S, panel = true),
                seekFill(C, timesAfter = true), p(BarElement.VOLUME, E, panel = true), p(BarElement.CLOCK, E, panel = true),
            ) { copy(height = 52, spacing = 2) }
            PlayerBarStyle.TOOLBAR -> parts(
                p(BarElement.ADD, S), p(BarElement.DIVIDER, S), p(BarElement.PREVIOUS, S), p(BarElement.PLAY, S) { copy(play = PlayStyle.APART) },
                p(BarElement.STOP, S), p(BarElement.NEXT, S), p(BarElement.DIVIDER, S), p(BarElement.COVER, S, size = PartSize.SMALL), p(BarElement.TITLE, S),
                seekFill(C, timesAfter = true), p(BarElement.DIVIDER, E), p(BarElement.REPEAT, E), p(BarElement.SHUFFLE, E), p(BarElement.VOLUME, E),
            ) { copy(height = 52, spacing = 1) }
            PlayerBarStyle.TOOLBAR_2 -> parts(
                p(BarElement.PREVIOUS, S), p(BarElement.PLAY, S) { copy(play = PlayStyle.ICON) }, p(BarElement.NEXT, S), p(BarElement.DIVIDER, S),
                p(BarElement.COVER, S, size = PartSize.SMALL), p(BarElement.TITLE, S), seekFill(C, timesAfter = true), p(BarElement.DIVIDER, E),
                p(BarElement.LIKE, E), p(BarElement.LYRICS, E), p(BarElement.QUEUE, E), p(BarElement.DIVIDER, E), p(BarElement.REPEAT, E),
                p(BarElement.SHUFFLE, E), p(BarElement.SLEEP, E), p(BarElement.DEVICES, E), p(BarElement.SPEED, E), p(BarElement.VOLUME, E),
            ) { copy(height = 52, spacing = 1) }
        }

        /** The phone's premade bar [style], built of parts. */
        fun of(style: PhonePlayerBarStyle): CustomPlayerBar = when (style) {
            PhonePlayerBarStyle.CLASSIC -> parts(p(BarElement.COVER, S), p(BarElement.TITLE, S), p(BarElement.PLAY, E), p(BarElement.NEXT, E)) {
                copy(progress = BarProgress.TOP, thickness = 2)
            }
            PhonePlayerBarStyle.SLIM -> parts(
                p(BarElement.COVER, S, size = PartSize.SMALL), p(BarElement.TITLE, S), p(BarElement.SHUFFLE, E, size = PartSize.SMALL),
                p(BarElement.PREVIOUS, E, size = PartSize.SMALL), p(BarElement.PLAY, E) { copy(play = PlayStyle.ICON) },
                p(BarElement.NEXT, E, size = PartSize.SMALL), p(BarElement.REPEAT, E, size = PartSize.SMALL),
            ) { copy(height = 48, progress = BarProgress.TOP, thickness = 2, padding = 8) }
            PhonePlayerBarStyle.SLIM_LEFT -> parts(
                p(BarElement.SHUFFLE, S, size = PartSize.SMALL), p(BarElement.PREVIOUS, S, size = PartSize.SMALL), p(BarElement.PLAY, S) { copy(play = PlayStyle.ICON) },
                p(BarElement.NEXT, S, size = PartSize.SMALL), p(BarElement.REPEAT, S, size = PartSize.SMALL), p(BarElement.TITLE, E),
                p(BarElement.COVER, E, size = PartSize.SMALL),
            ) { copy(height = 48, progress = BarProgress.TOP, thickness = 2, padding = 8) }
            PhonePlayerBarStyle.CONTROLS -> parts(
                p(BarElement.COVER, S), p(BarElement.TITLE, S), p(BarElement.PREVIOUS, S), p(BarElement.PLAY, S), p(BarElement.NEXT, S),
                seekFill(S, line = 1),
            ) { copy(height = 104, padding = 12) }
            PhonePlayerBarStyle.SPOTLIGHT -> parts(
                p(BarElement.COVER, S, size = PartSize.LARGE), p(BarElement.TITLE, S, size = PartSize.LARGE),
                p(BarElement.PLAY, E, size = PartSize.LARGE) { copy(play = PlayStyle.FILLED) }, p(BarElement.NEXT, E),
            ) { copy(height = 88, progress = BarProgress.TOP, thickness = 2, background = BarBackground.COVER_FADE) }
            PhonePlayerBarStyle.FLOATING -> parts(p(BarElement.COVER, S), p(BarElement.TITLE, S), p(BarElement.PLAY, E), p(BarElement.NEXT, E)) {
                copy(floating = true, corner = 20, margin = 10, progress = BarProgress.BOTTOM, thickness = 2)
            }
            PhonePlayerBarStyle.LINE -> parts(p(BarElement.TITLE, S), p(BarElement.PLAY, E) { copy(play = PlayStyle.ICON) }) {
                copy(height = LOWEST, progress = BarProgress.BOTTOM, thickness = 2)
            }
            PhonePlayerBarStyle.RECORD -> parts(
                p(BarElement.COVER, S) { copy(cover = CoverShape.CIRCLE, spin = true) }, p(BarElement.TITLE, S), p(BarElement.PLAY, E), p(BarElement.NEXT, E),
            ) { copy(progress = BarProgress.TOP, thickness = 2) }
            PhonePlayerBarStyle.TASKBAR -> parts(
                p(BarElement.HOME, S), p(BarElement.COVER, S, size = PartSize.SMALL, panel = true), p(BarElement.TITLE, S, panel = true),
                p(BarElement.PLAY, E, panel = true) { copy(play = PlayStyle.ICON) }, p(BarElement.CLOCK, E, panel = true),
            ) { copy(height = 52, padding = 6, spacing = 4) }
            PhonePlayerBarStyle.TOOLBAR -> parts(
                p(BarElement.COVER, S, size = PartSize.SMALL), p(BarElement.TITLE, S), p(BarElement.TIME, S),
                seekFill(S, line = 1),
                p(BarElement.ADD, S, line = 2), p(BarElement.PREVIOUS, S, line = 2), p(BarElement.PLAY, S, line = 2) { copy(play = PlayStyle.APART) },
                p(BarElement.STOP, S, line = 2), p(BarElement.NEXT, S, line = 2), p(BarElement.SPACER, S, line = 2, size = PartSize.HUGE),
                p(BarElement.REPEAT, S, line = 2), p(BarElement.SHUFFLE, S, line = 2), p(BarElement.VOLUME, S, line = 2),
            ) { copy(height = 120, padding = 12) }
            PhonePlayerBarStyle.TOOLBAR_2 -> parts(
                p(BarElement.COVER, S, size = PartSize.SMALL), p(BarElement.TITLE, S),
                p(BarElement.LIKE, S, line = 1), p(BarElement.PREVIOUS, S, line = 1), p(BarElement.PLAY, S, line = 1) { copy(play = PlayStyle.ICON) },
                p(BarElement.NEXT, S, line = 1), p(BarElement.QUEUE, S, line = 1), p(BarElement.SHUFFLE, S, line = 1), p(BarElement.REPEAT, S, line = 1),
                seekFill(S, line = 2, timesAfter = true),
            ) { copy(height = 120, padding = 12, spacing = 4) }
        }

        /** Where the editor can start from: each premade bar, then a few more; "Like today" is the bar it starts as. */
        val PRESETS: List<EditorPreset<CustomPlayerBar>> get() =
            PlayerBarStyle.entries.map { EditorPreset(it.displayName, it.description, of(it), phone = false) } +
                PhonePlayerBarStyle.entries.map { EditorPreset(it.displayName, it.description, of(it), phone = true) } + listOf(
            EditorPreset(t("Like today"), t("Cover, title, play, next and like"), CustomPlayerBar(on = true).normalised()),
            EditorPreset(t("Minimal"), t("Just the song and play"), bar(BarElement.COVER to S, BarElement.TITLE to S, BarElement.PLAY to E)),
            EditorPreset(
                t("Full controls"), t("Every button in the middle"),
                bar(
                    BarElement.COVER to S, BarElement.TITLE to S, BarElement.SHUFFLE to C, BarElement.PREVIOUS to C, BarElement.PLAY to C,
                    BarElement.NEXT to C, BarElement.REPEAT to C, BarElement.LIKE to E, BarElement.TIME to E,
                ),
            ),
            EditorPreset(
                t("Floating pill"), t("A rounded card off the edges, round cover"),
                bar(BarElement.COVER to S, BarElement.TITLE to S, BarElement.PLAY to E, BarElement.NEXT to E) {
                    copy(floating = true, corner = 32, margin = 12, progress = BarProgress.FILL).with(0) { copy(cover = CoverShape.CIRCLE, spin = true) }
                },
            ),
            EditorPreset(
                t("Big"), t("Taller, with large buttons"),
                bar(BarElement.COVER to S, BarElement.TITLE to S, BarElement.PREVIOUS to E, BarElement.PLAY to E, BarElement.NEXT to E) {
                    copy(height = 88).let { b -> b.items.indices.fold(b) { acc, i -> acc.with(i) { if (shown) copy(size = PartSize.LARGE) else this } } }
                },
            ),
            EditorPreset(
                t("Desk"), t("Buttons in the middle, tools on the right"),
                bar(
                    BarElement.COVER to S, BarElement.TITLE to S, BarElement.LIKE to S, BarElement.SHUFFLE to C, BarElement.PREVIOUS to C,
                    BarElement.PLAY to C, BarElement.NEXT to C, BarElement.REPEAT to C, BarElement.TIME to E, BarElement.LYRICS to E,
                    BarElement.QUEUE to E, BarElement.VOLUME to E,
                ) { copy(height = 72) },
            ),
            EditorPreset(
                t("Colourful"), t("The bar in the cover's colour"),
                bar(BarElement.COVER to S, BarElement.TITLE to S, BarElement.LIKE to E, BarElement.PLAY to E, BarElement.NEXT to E) {
                    copy(background = BarBackground.COVER_COLOUR, corner = 16, floating = true, margin = 8)
                },
            ),
        )
    }
}

/** What a Now playing of one's own is built of, top to bottom. */
@Serializable
enum class NowPlayingBlock(displayName: String, val repeatable: Boolean = false, val onPhone: Boolean = true, val onDesktop: Boolean = true) {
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

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)

    fun availableOn(phone: Boolean) = if (phone) onPhone else onDesktop
}

/** Which way a block lines up; null on a block is the app's own way. */
@Serializable
enum class BlockAlign(displayName: String) { START("Left"), CENTRE("Middle"), END("Right") ; private val displayNameInEnglish = displayName; val displayName: String get() = t(displayNameInEnglish) }

/** Where the blocks sit up and down when none of them takes the room left; null on the layout is the app's own. */
@Serializable
enum class VerticalPlace(displayName: String) { TOP("Top"), MIDDLE("Middle"), BOTTOM("Bottom") ; private val displayNameInEnglish = displayName; val displayName: String get() = t(displayNameInEnglish) }

/**
 * Where on Now playing a block sits: a band across the top, three columns side by side, a band across the foot. A
 * column with nothing in it takes no room, so a layout all in [MIDDLE] -- every one before there were places -- is
 * drawn as it was.
 */
@Serializable
enum class NowPlayingZone(displayName: String) { TOP("Top"), LEFT("Left"), MIDDLE("Middle"), RIGHT("Right"), BOTTOM("Bottom") ; private val displayNameInEnglish = displayName; val displayName: String get() = t(displayNameInEnglish) }

/** Behind Now playing. [AS_SET] is the backdrop chosen under Now playing. */
@Serializable
enum class NowPlayingBackground(displayName: String) {
    AS_SET("As set in Now playing"), BLURRED_COVER("Blurred cover"), COVER_GRADIENT("Cover colour"), PLAIN("Plain"), CUSTOM("My colour"),
    /** The cover itself, sharp, filling the screen, as the Full cover layout has it. */
    COVER("The cover, filling it"),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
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
    val zone: NowPlayingZone = NowPlayingZone.MIDDLE,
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
    /** How much of the width the Left column takes, in percent, while the Middle has blocks too; null to share evenly. */
    val leftWidth: Int? = null,
    val rightWidth: Int? = null,
) {
    fun normalised(): CustomNowPlaying {
        val unique = mutableSetOf<NowPlayingBlock>()
        val ordered = blocks.filter { if (it.block.repeatable) it.shown else unique.add(it.block) }
            .map { it.copy(gapAbove = it.gapAbove.coerceIn(0, 120), maxLines = it.maxLines.coerceIn(1, 4), width = it.width?.coerceIn(30, 100)) }
        val missing = NowPlayingBlock.entries.filter { !it.repeatable && it !in unique }.map { BlockItem(it, shown = false) }
        return copy(
            blocks = ordered + missing, padding = padding?.coerceIn(0, 64), maxWidth = maxWidth.coerceIn(360, 1600),
            leftWidth = leftWidth?.coerceIn(20, 60), rightWidth = rightWidth?.coerceIn(20, 60),
        )
    }

    val shownBlocks: List<BlockItem> get() = blocks.filter { it.shown }

    /** The blocks drawn, with each one's place in [blocks], for editing. */
    val placed: List<IndexedValue<BlockItem>> get() = blocks.withIndex().filter { it.value.shown }

    /** The blocks [zone] draws, top to bottom, with each one's place in [blocks]. */
    fun placed(zone: NowPlayingZone): List<IndexedValue<BlockItem>> = placed.filter { it.value.zone == zone }

    val hidden: List<IndexedValue<BlockItem>> get() = blocks.withIndex().filter { !it.value.shown }

    /** The places that have blocks, in the order they are drawn. */
    val zonesInUse: List<NowPlayingZone> get() = NowPlayingZone.entries.filter { placed(it).isNotEmpty() }

    /** Whether everything is in the Middle, as every layout was before there were places: drawn just as it was. */
    val allInMiddle: Boolean get() = zonesInUse.all { it == NowPlayingZone.MIDDLE }

    /** [zone]'s blocks, top to bottom, each row the blocks set beside the one above them; most rows hold one. */
    fun rows(zone: NowPlayingZone): List<List<IndexedValue<BlockItem>>> = placed(zone).fold(mutableListOf<MutableList<IndexedValue<BlockItem>>>()) { rows, block ->
        if (block.value.beside && rows.isNotEmpty()) rows.last().add(block) else rows.add(mutableListOf(block))
        rows
    }

    /**
     * Each column in use and the share of the width it takes: a Left or Right with its own width takes that, and the
     * rest share what is left evenly.
     */
    fun columns(): List<Pair<NowPlayingZone, Float>> {
        val shown = listOf(NowPlayingZone.LEFT, NowPlayingZone.MIDDLE, NowPlayingZone.RIGHT).filter { placed(it).isNotEmpty() }
        if (shown.size < 2) return shown.map { it to 1f }
        val set = mapOf(NowPlayingZone.LEFT to leftWidth, NowPlayingZone.RIGHT to rightWidth).filterKeys { it in shown }.mapNotNull { (z, w) -> w?.let { z to it / 100f } }.toMap()
        val free = shown.filter { it !in set }
        val left = (1f - set.values.sum()).coerceAtLeast(.1f)
        return shown.map { it to (set[it] ?: (left / free.size.coerceAtLeast(1))) }
    }

    fun with(index: Int, change: BlockItem.() -> BlockItem): CustomNowPlaying =
        copy(blocks = blocks.mapIndexed { i, it -> if (i == index) it.change() else it })

    /** The block at [index], shown, and moved to be the [at]th block drawn in [zone] (past the end: the last). */
    fun moveTo(index: Int, zone: NowPlayingZone, at: Int): CustomNowPlaying {
        val item = blocks.getOrNull(index) ?: return this
        val rest = blocks.toMutableList().apply { removeAt(index) }
        val there = rest.withIndex().filter { it.value.shown && it.value.zone == zone }
        val to = when {
            there.isEmpty() -> rest.withIndex().lastOrNull { it.value.shown }?.index?.plus(1) ?: 0
            at >= there.size -> there.last().index + 1
            else -> there[at.coerceAtLeast(0)].index
        }
        // The first block of a place has nothing above it there to sit beside.
        rest.add(to, item.copy(shown = true, zone = zone, beside = item.beside && at > 0 && there.isNotEmpty()))
        return copy(blocks = rest)
    }

    fun hide(index: Int): CustomNowPlaying {
        val item = blocks.getOrNull(index) ?: return this
        return if (item.block.repeatable) copy(blocks = blocks.filterIndexed { i, _ -> i != index }) else with(index) { copy(shown = false) }
    }

    fun add(block: NowPlayingBlock, zone: NowPlayingZone = NowPlayingZone.MIDDLE): CustomNowPlaying {
        val at = placed(zone).size
        if (block.repeatable) return copy(blocks = blocks + BlockItem(block, gapAbove = 24)).let { it.moveTo(it.blocks.lastIndex, zone, at) }
        val index = blocks.indexOfFirst { it.block == block }
        return if (index < 0) copy(blocks = blocks + BlockItem(block, zone = zone)) else moveTo(index, zone, at)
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

        private val L = NowPlayingZone.LEFT
        private val M = NowPlayingZone.MIDDLE
        private val R = NowPlayingZone.RIGHT
        private fun b(block: NowPlayingBlock, zone: NowPlayingZone, size: PartSize = PartSize.MEDIUM, change: BlockItem.() -> BlockItem = { this }) =
            BlockItem(block, zone = zone, size = size).change()
        private fun track(zone: NowPlayingZone) = arrayOf(b(NowPlayingBlock.TITLE, zone), b(NowPlayingBlock.SEEKBAR, zone), b(NowPlayingBlock.CONTROLS, zone), b(NowPlayingBlock.TOOLS, zone))

        /**
         * The premade Now playing [layout], built of blocks in places; null for the two blocks cannot draw -- Cover
         * flow's row of covers and Playlist's table.
         */
        fun of(layout: NowPlayingLayout): CustomNowPlaying? = when (layout) {
            NowPlayingLayout.SIDE_BY_SIDE -> layout(b(NowPlayingBlock.COVER, L), *track(L), b(NowPlayingBlock.QUEUE, R, PartSize.LARGE), b(NowPlayingBlock.LYRICS, R, PartSize.HUGE)) { copy(maxWidth = 1600) }
            NowPlayingLayout.PANEL_LEFT -> layout(b(NowPlayingBlock.QUEUE, L, PartSize.LARGE), b(NowPlayingBlock.LYRICS, L, PartSize.HUGE), b(NowPlayingBlock.COVER, R), *track(R)) { copy(maxWidth = 1600) }
            NowPlayingLayout.STAGE -> layout(b(NowPlayingBlock.COVER, L, PartSize.HUGE) { copy(shadow = true) }, *track(R)) {
                copy(maxWidth = 1400, vertical = VerticalPlace.MIDDLE, align = BlockAlign.START)
            }
            NowPlayingLayout.FOCUS -> layout(b(NowPlayingBlock.COVER, M) { copy(shadow = true) }, *track(M)) { copy(align = BlockAlign.CENTRE) }
            NowPlayingLayout.BANNER -> layout(
                b(NowPlayingBlock.COVER, NowPlayingZone.TOP, PartSize.SMALL), b(NowPlayingBlock.TITLE, NowPlayingZone.TOP) { copy(beside = true) },
                b(NowPlayingBlock.CONTROLS, NowPlayingZone.TOP) { copy(beside = true) }, b(NowPlayingBlock.SEEKBAR, NowPlayingZone.TOP),
                b(NowPlayingBlock.LYRICS, L, PartSize.HUGE), b(NowPlayingBlock.QUEUE, R, PartSize.HUGE),
            ) { copy(maxWidth = 1600, align = BlockAlign.START) }
            NowPlayingLayout.SING_ALONG -> layout(b(NowPlayingBlock.COVER, L), b(NowPlayingBlock.TITLE, L), b(NowPlayingBlock.SEEKBAR, L), b(NowPlayingBlock.CONTROLS, L), b(NowPlayingBlock.LYRICS, M, PartSize.HUGE)) {
                copy(maxWidth = 1600, leftWidth = 30)
            }
            NowPlayingLayout.IMMERSIVE -> layout(
                b(NowPlayingBlock.TITLE, NowPlayingZone.BOTTOM, PartSize.LARGE), b(NowPlayingBlock.SEEKBAR, NowPlayingZone.BOTTOM), b(NowPlayingBlock.CONTROLS, NowPlayingZone.BOTTOM),
            ) { copy(background = NowPlayingBackground.COVER, vertical = VerticalPlace.BOTTOM, maxWidth = 1600, align = BlockAlign.START) }
            NowPlayingLayout.SPLIT -> layout(b(NowPlayingBlock.COVER, L, PartSize.HUGE), *track(R), b(NowPlayingBlock.QUEUE, R)) { copy(maxWidth = 1600, leftWidth = 50) }
            NowPlayingLayout.TURNTABLE -> layout(
                b(NowPlayingBlock.COVER, L) { copy(cover = CoverShape.CIRCLE, spin = true, shadow = true) }, *track(L),
                b(NowPlayingBlock.QUEUE, R, PartSize.LARGE), b(NowPlayingBlock.LYRICS, R, PartSize.HUGE),
            ) { copy(maxWidth = 1600) }
            NowPlayingLayout.POSTER -> layout(
                b(NowPlayingBlock.TITLE, M, PartSize.HUGE) { copy(maxLines = 4) }, b(NowPlayingBlock.SEEKBAR, M), b(NowPlayingBlock.CONTROLS, M, PartSize.LARGE),
            ) { copy(align = BlockAlign.START, vertical = VerticalPlace.MIDDLE) }
            NowPlayingLayout.COVER_FLOW, NowPlayingLayout.PLAYLIST -> null
        }

        val PRESETS: List<EditorPreset<CustomNowPlaying>> get() = listOf(
            EditorPreset(t("Like today"), t("Cover, title, seek bar, controls and buttons"), CustomNowPlaying(on = true).normalised()),
        ) + NowPlayingLayout.entries.mapNotNull { l -> of(l)?.let { EditorPreset(l.displayName, l.description, it) } } + listOf(
            EditorPreset(
                t("Big cover"), t("The cover as big as it goes, round-cornered and lifted"),
                layout(
                    BlockItem(NowPlayingBlock.COVER, size = PartSize.HUGE, shadow = true), BlockItem(NowPlayingBlock.TITLE, size = PartSize.LARGE),
                    BlockItem(NowPlayingBlock.SEEKBAR), BlockItem(NowPlayingBlock.CONTROLS, size = PartSize.LARGE),
                ),
            ),
            EditorPreset(
                t("Lyrics first"), t("Lyrics where the cover was"),
                layout(
                    BlockItem(NowPlayingBlock.TITLE, align = BlockAlign.START), BlockItem(NowPlayingBlock.LYRICS, size = PartSize.HUGE),
                    BlockItem(NowPlayingBlock.SEEKBAR), BlockItem(NowPlayingBlock.CONTROLS), BlockItem(NowPlayingBlock.TOOLS),
                ),
            ),
            EditorPreset(
                t("Record"), t("A spinning round cover over the sound"),
                layout(
                    BlockItem(NowPlayingBlock.COVER, cover = CoverShape.CIRCLE, spin = true, shadow = true), BlockItem(NowPlayingBlock.VISUALISER),
                    BlockItem(NowPlayingBlock.TITLE), BlockItem(NowPlayingBlock.SEEKBAR), BlockItem(NowPlayingBlock.CONTROLS),
                ) { copy(background = NowPlayingBackground.COVER_GRADIENT) },
            ),
            EditorPreset(
                t("Minimal"), t("Cover, title and play"),
                layout(BlockItem(NowPlayingBlock.COVER), BlockItem(NowPlayingBlock.TITLE), BlockItem(NowPlayingBlock.CONTROLS, sideButtons = false)),
            ),
            EditorPreset(
                t("Small cover beside"), t("A small cover with the song and the controls beside it, lined up on the left"),
                layout(
                    BlockItem(NowPlayingBlock.COVER, size = PartSize.SMALL), BlockItem(NowPlayingBlock.TITLE, beside = true),
                    BlockItem(NowPlayingBlock.SEEKBAR, gapAbove = 16), BlockItem(NowPlayingBlock.CONTROLS), BlockItem(NowPlayingBlock.LIKE, beside = true),
                    BlockItem(NowPlayingBlock.QUEUE, gapAbove = 16),
                ) { copy(align = BlockAlign.START, vertical = VerticalPlace.TOP) },
            ),
            EditorPreset(
                t("Everything"), t("Every block there is"),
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
