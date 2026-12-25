package app.noctorium.settings

import app.noctorium.language.t
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.MonthDay

/*
 * 0.56's ways to make Noctorium one's own: a page that moves, how close together everything sits, themes that
 * come with the time of year, the mini player's skin, the sidebar in one's own order, and sounds for the buttons.
 * Each starts as it always was, and changes only when chosen.
 */

/** Something moving behind the pages, under the background picture's dimming. See [app.noctorium.motion.Motion]. */
@Serializable
enum class PageMotion(displayName: String, description: String) {
    NONE("Still", "Nothing moves behind the pages."),
    AURORA("Aurora", "Slow curtains of light in the theme's colours."),
    DRIFT("Drift", "Soft colours from the cover, drifting."),
    RAIN("Rain", "Rain falling past the window."),
    SNOW("Snow", "Snow falling, slowly."),
    STARS("Stars", "A sky of stars, twinkling."),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
    private val descriptionInEnglish = description
    val description: String get() = t(descriptionInEnglish)
}

/** How close together rows and cards sit. Comfortable is how they have always been. */
@Serializable
enum class LayoutDensity(
    displayName: String,
    description: String,
    /** A song row's height against today's. */
    val rowScale: Float,
    /** The gap between cards, and the padding inside things, against today's. */
    val spaceScale: Float,
    /** A card's cover against today's. */
    val coverScale: Float,
) {
    COMPACT("Compact", "More on the screen, closer together.", .78f, .6f, .85f),
    COMFORTABLE("Comfortable", "As it has always been.", 1f, 1f, 1f),
    SPACIOUS("Spacious", "Room to breathe, and bigger covers.", 1.2f, 1.45f, 1.15f),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
    private val descriptionInEnglish = description
    val description: String get() = t(descriptionInEnglish)

    /** [dp] taken by [spaceScale], rounded to a whole one. */
    fun space(dp: Int): Int = Math.round(dp * spaceScale)
    fun row(dp: Int): Int = Math.round(dp * rowScale)
    fun cover(dp: Int): Int = Math.round(dp * coverScale)
}

/**
 * A time of year with a look of its own, put on while "Seasons" is on: see [Seasons]. Each has its own theme, hidden
 * from the theme lists, and a [motion] that is drawn while the listener has not chosen one of their own.
 */
enum class Season(displayName: String, val from: MonthDay, val to: MonthDay, val theme: ThemePreset, val motion: PageMotion) {
    WINTER("Winter", MonthDay.of(12, 1), MonthDay.of(1, 6), ThemePreset.SEASON_WINTER, PageMotion.SNOW),
    SPRING("Spring", MonthDay.of(4, 1), MonthDay.of(4, 30), ThemePreset.SEASON_SPRING, PageMotion.DRIFT),
    SUMMER("Summer", MonthDay.of(7, 1), MonthDay.of(8, 31), ThemePreset.SEASON_SUMMER, PageMotion.DRIFT),
    HALLOWEEN("Halloween", MonthDay.of(10, 20), MonthDay.of(10, 31), ThemePreset.SEASON_HALLOWEEN, PageMotion.STARS),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)

    /** Whether [date] falls in it, the ends included; Winter runs over the turn of the year. */
    fun contains(date: LocalDate): Boolean {
        val day = MonthDay.from(date)
        return if (from <= to) day in from..to else day >= from || day <= to
    }

    /** The last day of it that [date] is in, for "until 6 January". */
    fun lastDay(date: LocalDate): LocalDate {
        val end = to.atYear(date.year)
        return if (end < date) to.atYear(date.year + 1) else end
    }
}

object Seasons {
    /** The season [date] is in, or null for the rest of the year. */
    fun seasonFor(date: LocalDate): Season? = Season.entries.firstOrNull { it.contains(date) }

    /** The themes the seasons put on, which a list of themes does not offer. */
    val THEMES: Set<ThemePreset> get() = Season.entries.mapTo(mutableSetOf()) { it.theme }
}

/** The moving background drawn now: the listener's own, or else the season's while seasons are on. */
fun NoctoriumPreferences.pageMotionNow(date: LocalDate = LocalDate.now()): PageMotion = when {
    pageMotion != PageMotion.NONE -> pageMotion
    seasons -> Seasons.seasonFor(date)?.motion ?: PageMotion.NONE
    else -> PageMotion.NONE
}

/** The mini player's skin. Standard is the one it has always had. */
@Serializable
enum class MiniPlayerSkin(displayName: String, description: String) {
    STANDARD("Standard", "The cover, the song and the buttons, as it has always been."),
    CASSETTE("Cassette", "A tape, its reels turning while it plays."),
    TURNTABLE("Turntable", "The cover as a record, spinning."),
    PILL("Pill", "One slim line."),
    SQUARE("Square", "The cover filling a square, with the buttons over it when pointed at."),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
    private val descriptionInEnglish = description
    val description: String get() = t(descriptionInEnglish)
}

/** What a sidebar can hold, in the order it always had them. */
enum class SidebarItem(displayName: String, val canHide: Boolean = true) {
    HOME("Home", canHide = false),
    SEARCH("Search"),
    LINK("Paste link"),
    LIBRARY("Library"),
    DOWNLOADS("Downloads"),
    NOW_PLAYING("Now playing"),
    QUEUE("Queue"),
    CONNECT("Connect"),
    TOGETHER("Listen together"),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
}

/**
 * The sidebar as the listener has it: its items in their [order], less the [hidden] ones, maybe as icons alone, and
 * maybe on the right. Kept by name, so an item a later version adds or drops costs nothing here.
 */
@Serializable
data class SidebarLook(
    val order: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
    val iconsOnly: Boolean = false,
    val onRight: Boolean = false,
) {
    /** Every item, in the listener's order, those never placed after them in their own; hidden ones included. */
    fun ordered(): List<SidebarItem> {
        val named = order.mapNotNull { name -> SidebarItem.entries.firstOrNull { it.name == name } }.distinct()
        return named + SidebarItem.entries.filterNot { it in named }
    }

    /** The items shown, in order. */
    fun shown(): List<SidebarItem> = ordered().filter { !it.canHide || it.name !in hidden }

    fun isHidden(item: SidebarItem): Boolean = item.canHide && item.name in hidden

    /** [item] moved one place up ([by] -1) or down (+1). */
    fun moved(item: SidebarItem, by: Int): SidebarLook {
        val all = ordered().toMutableList()
        val at = all.indexOf(item)
        val to = (at + by).coerceIn(0, all.lastIndex)
        if (at == to) return this
        all.removeAt(at)
        all.add(to, item)
        return copy(order = all.map { it.name })
    }

    fun withHidden(item: SidebarItem, hide: Boolean): SidebarLook =
        if (!item.canHide) this else copy(hidden = if (hide) hidden + item.name else hidden - item.name)
}

/** Sounds the buttons make, made by [app.noctorium.sound.UiSounds]. */
@Serializable
enum class UiSoundPack(displayName: String, description: String) {
    NONE("None", "Quiet, as it has always been."),
    SOFT("Soft", "Gentle taps and chimes."),
    RETRO("Retro", "Eight-bit blips, like an old console."),
    TYPEWRITER("Typewriter", "Keys and a bell."),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
    private val descriptionInEnglish = description
    val description: String get() = t(descriptionInEnglish)
}

@Serializable
data class UiSoundsLook(
    val pack: UiSoundPack = UiSoundPack.NONE,
    /** Out of a hundred, against the music's own volume. */
    val volume: Int = 50,
    /** A short sound as Noctorium opens. */
    val startup: Boolean = false,
)
