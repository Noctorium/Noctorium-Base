package app.noctorium.settings

import app.noctorium.language.t
import kotlinx.serialization.Serializable

/**
 * The handful of colours a theme is made of. Everything else on screen is derived from these.
 *
 * Six colours and a switch, which is what SpMp's themes came down to as well: where the page sits, where
 * a panel sits against it, where a card sits against that, what writing looks like on all three, and one
 * accent for whatever should be noticed. Material's forty-odd roles are worked out from them by each
 * player, so a theme written once reads the same on the desktop and the phone.
 */
@Serializable
data class ThemeColours(
    val background: Long,
    val panel: Long,
    val card: Long,
    val text: Long,
    val subtext: Long,
    val accent: Long,
    /** A light theme puts dark writing on a pale page, and the players need to know which way round. */
    val light: Boolean = false,
)

/**
 * The themes on offer.
 *
 * Noctorium's own three come first, then its three crimson ones. The rest are palettes people already
 * know from their editors and terminals and will want their music player to match: Catppuccin's four
 * flavours, which SpMp shipped in-app, and a few others of the same standing. The colour values are the
 * published ones; a palette is a set of numbers, and these are the numbers. CUSTOM has no colours of its
 * own -- the listener's are kept in the preferences beside the choice.
 *
 * Saved by name, so the order here is only the order they are offered in, and a name an older build has
 * never heard of costs that build the theme and nothing else: see SettingsRepository's coerceInputValues.
 */
@Serializable
enum class ThemePreset(
    displayName: String,
    val family: String,
    val colours: ThemeColours?,
    /** How it is drawn beyond its colours. Nearly every theme is only colours. */
    val skin: ThemeSkin = ThemeSkin.STANDARD,
    /** The light laid across its page, for the few that have one. See [ThemeGlow]. */
    val glow: ThemeGlow? = null,
    /**
     * Left out of every list of themes: reached only by a code in Settings › Experimental, and kept from then on
     * like any theme, until another is chosen.
     */
    val hidden: Boolean = false,
    /**
     * The window is see-through: whatever is behind it on the desktop shows through its pages, blurred where the
     * system can blur it. The colours are the ones it is drawn in where it cannot -- a phone, a terminal, a desktop
     * with nothing to show through -- and the tint laid over the desktop where it can. See [seeThrough].
     */
    val seeThrough: Boolean = false,
) {
    NOCTORIUM_NIGHT("Night", "Noctorium", ThemeColours(0xFF000000, 0xFF07050A, 0xFF15101C, 0xFFF8F4FF, 0xFFCFC5DA, 0xFFB47CFF)),
    NOCTORIUM_DUSK("Dusk", "Noctorium", ThemeColours(0xFF0D0B12, 0xFF141019, 0xFF1D1826, 0xFFF3F1F8, 0xFFC9C2D6, 0xFFB47CFF)),
    NOCTORIUM_DAY("Day", "Noctorium", ThemeColours(0xFFFAF7FF, 0xFFFFFFFF, 0xFFECE6F6, 0xFF1A1425, 0xFF5B5470, 0xFF7C3AED, light = true)),
    NOCTORIUM_OCEAN("Ocean", "Noctorium", ThemeColours(0xFF04101A, 0xFF061622, 0xFF0E2436, 0xFFEAF6FF, 0xFFA9C6DA, 0xFF3FB6F0)),
    NOCTORIUM_FOREST("Forest", "Noctorium", ThemeColours(0xFF07110B, 0xFF0B1810, 0xFF14261A, 0xFFEEF7EF, 0xFFB0C8B5, 0xFF5FCB7E)),
    NOCTORIUM_SUNSET("Sunset", "Noctorium", ThemeColours(0xFF160A12, 0xFF1F0E18, 0xFF2E1622, 0xFFFFF1E8, 0xFFDDB8B0, 0xFFFF8A4C)),
    NOCTORIUM_AMBER("Amber", "Noctorium", ThemeColours(0xFF0A0700, 0xFF100B02, 0xFF1C1405, 0xFFFFE2B0, 0xFFC79A4B, 0xFFFF9F1A)),
    NOCTORIUM_SAKURA("Sakura", "Noctorium", ThemeColours(0xFFFFF6F8, 0xFFFFFFFF, 0xFFFBE3EA, 0xFF3A1E28, 0xFF7E5765, 0xFFC2255C, light = true)),
    NOCTORIUM_PAPER("Paper", "Noctorium", ThemeColours(0xFFF7F3EA, 0xFFFFFDF7, 0xFFE9E2D2, 0xFF2B2620, 0xFF6B6156, 0xFF8A4B2A, light = true)),
    NOCTORIUM_CONTRAST("High contrast", "Noctorium", ThemeColours(0xFF000000, 0xFF0A0A0A, 0xFF1A1A1A, 0xFFFFFFFF, 0xFFE6E6E6, 0xFFFFC800)),
    /*
     * Pure black pages with red in everything laid on them, for an OLED screen: the page stays off and
     * only the panels, the cards and the accent light up. Three reds, so they are told apart by more than
     * a name -- Crimson keeps the panels all but black and puts the colour in the accent, Scarlet warms
     * the panels and brightens the accent, Garnet sinks both into a deep wine.
     */
    CRIMSON("Crimson", "Crimson", ThemeColours(0xFF000000, 0xFF080203, 0xFF170609, 0xFFFFF1F3, 0xFFD6B4BA, 0xFFE0243F)),
    CRIMSON_SCARLET("Scarlet", "Crimson", ThemeColours(0xFF000000, 0xFF110404, 0xFF230A0B, 0xFFFFF4F1, 0xFFE0BBB5, 0xFFFF3B36)),
    CRIMSON_GARNET("Garnet", "Crimson", ThemeColours(0xFF000000, 0xFF0F0307, 0xFF2A0B15, 0xFFFAEAEE, 0xFFCFA7B1, 0xFFC81E45)),
    CATPPUCCIN_LATTE("Latte", "Catppuccin", ThemeColours(0xFFEFF1F5, 0xFFE6E9EF, 0xFFCCD0DA, 0xFF4C4F69, 0xFF6C6F85, 0xFF8839EF, light = true)),
    CATPPUCCIN_FRAPPE("Frappé", "Catppuccin", ThemeColours(0xFF303446, 0xFF292C3C, 0xFF414559, 0xFFC6D0F5, 0xFFA5ADCE, 0xFFCA9EE6)),
    CATPPUCCIN_MACCHIATO("Macchiato", "Catppuccin", ThemeColours(0xFF24273A, 0xFF1E2030, 0xFF363A4F, 0xFFCAD3F5, 0xFFA5ADCB, 0xFFC6A0F6)),
    CATPPUCCIN_MOCHA("Mocha", "Catppuccin", ThemeColours(0xFF1E1E2E, 0xFF181825, 0xFF313244, 0xFFCDD6F4, 0xFFA6ADC8, 0xFFCBA6F7)),
    NORD("Nord", "Nord", ThemeColours(0xFF2E3440, 0xFF3B4252, 0xFF434C5E, 0xFFECEFF4, 0xFFD8DEE9, 0xFF88C0D0)),
    DRACULA("Dracula", "Dracula", ThemeColours(0xFF282A36, 0xFF21222C, 0xFF44475A, 0xFFF8F8F2, 0xFFBFBFBF, 0xFFBD93F9)),
    GRUVBOX("Gruvbox", "Gruvbox", ThemeColours(0xFF282828, 0xFF1D2021, 0xFF3C3836, 0xFFEBDBB2, 0xFFA89984, 0xFFFE8019)),
    ROSE_PINE("Rosé Pine", "Rosé Pine", ThemeColours(0xFF191724, 0xFF1F1D2E, 0xFF26233A, 0xFFE0DEF4, 0xFF908CAA, 0xFFC4A7E7)),
    TOKYO_NIGHT("Tokyo Night", "Tokyo Night", ThemeColours(0xFF1A1B26, 0xFF16161E, 0xFF24283B, 0xFFC0CAF5, 0xFFA9B1D6, 0xFF7AA2F7)),
    EVERFOREST_DARK("Everforest Dark", "Everforest", ThemeColours(0xFF2D353B, 0xFF232A2E, 0xFF3D484D, 0xFFD3C6AA, 0xFF9DA9A0, 0xFFE69875)),
    EVERFOREST_LIGHT("Everforest Light", "Everforest", ThemeColours(0xFFFDF6E3, 0xFFEFEBD4, 0xFFE6E2CC, 0xFF4D5960, 0xFF5F6C74, 0xFF5E7A13, light = true)),
    KANAGAWA("Kanagawa", "Kanagawa", ThemeColours(0xFF1F1F28, 0xFF16161D, 0xFF2A2A37, 0xFFDCD7BA, 0xFFC8C093, 0xFF7E9CD8)),
    MONOKAI("Monokai", "Monokai", ThemeColours(0xFF272822, 0xFF1E1F1C, 0xFF3E3D32, 0xFFF8F8F2, 0xFFB5B19F, 0xFFA6E22E)),
    ONE_DARK("One Dark", "One Dark", ThemeColours(0xFF282C34, 0xFF21252B, 0xFF3A3F4B, 0xFFBCC3CF, 0xFF9199A8, 0xFF61AFEF)),
    NIGHT_OWL("Night Owl", "Night Owl", ThemeColours(0xFF011627, 0xFF01111D, 0xFF1D3B53, 0xFFD6DEEB, 0xFF8FA9BF, 0xFF82AAFF)),
    AYU_DARK("Ayu Dark", "Ayu", ThemeColours(0xFF0B0E14, 0xFF0F131A, 0xFF1C212B, 0xFFE6E1CF, 0xFF8A9199, 0xFFE6B450)),
    AYU_LIGHT("Ayu Light", "Ayu", ThemeColours(0xFFF8F9FA, 0xFFFFFFFF, 0xFFEBEEF0, 0xFF50565B, 0xFF6E7378, 0xFFA85400, light = true)),
    SYNTHWAVE("Synthwave", "Synthwave", ThemeColours(0xFF262335, 0xFF1E1B2B, 0xFF34294F, 0xFFF4EEFF, 0xFFB6A9D6, 0xFFFF7EDB)),
    SOLARIZED_DARK("Solarized Dark", "Solarized", ThemeColours(0xFF002B36, 0xFF073642, 0xFF0D3D49, 0xFFEEE8D5, 0xFF93A1A1, 0xFF268BD2)),
    SOLARIZED_LIGHT("Solarized Light", "Solarized", ThemeColours(0xFFFDF6E3, 0xFFEEE8D5, 0xFFE7E0C9, 0xFF073642, 0xFF586E75, 0xFF268BD2, light = true)),
    /*
     * Near-black pages lit by a soft light, after the music players that let the cover's colour spill onto
     * the page around it: plain white controls, panels and cards barely stepping up from the page, and all
     * the colour in the light. Afterglow's is the playing cover's, behind the now playing screen and rising
     * up beside it, and red until there is a cover to follow; Cinder holds it at that red, for the look without
     * it changing every song. Velvet is a flat black under a plum light across the top, gone before the
     * middle, and Smoke is the same in no colour at all.
     *
     * White is the accent of three of them, because white is what those players draw their controls in,
     * leaving the colour to the light; "Match the artwork" is still there for anybody who wants the controls
     * in it too. So a button here is white with a dark label on it, which is what [onAccent] is for. The
     * light itself is a [ThemeGlow].
     */
    AFTERGLOW(
        "Afterglow", "Glow", ThemeColours(0xFF0B0A0A, 0xFF121111, 0xFF1A1A1A, 0xFFF6F2F1, 0xFFA8A2A0, 0xFFFFF7F4),
        glow = ThemeGlow(0xFFC41E0C, followsArtwork = true, placement = GlowPlacement.ARTWORK, strength = .34f),
    ),
    CINDER(
        "Cinder", "Glow", ThemeColours(0xFF0B0A0A, 0xFF121111, 0xFF1A1A1A, 0xFFF6F2F1, 0xFFA8A2A0, 0xFFD93826),
        glow = ThemeGlow(0xFFC41E0C, placement = GlowPlacement.ARTWORK, strength = .28f),
    ),
    VELVET(
        "Velvet", "Glow", ThemeColours(0xFF0A0A0A, 0xFF0F0F0F, 0xFF141414, 0xFFF7F7F7, 0xFFA7A7A7, 0xFFFFFFFF),
        glow = ThemeGlow(0xFF7A2450, placement = GlowPlacement.TOP, strength = .2f),
    ),
    SMOKE(
        "Smoke", "Glow", ThemeColours(0xFF0A0A0A, 0xFF0F0F0F, 0xFF141414, 0xFFF7F7F7, 0xFFA7A7A7, 0xFFFFFFFF),
        glow = ThemeGlow(0xFF8C8C8C, placement = GlowPlacement.TOP, strength = .1f),
    ),
    // The same light in other colours, each with an accent of its own colour rather than white.
    AURORA(
        "Aurora", "Glow", ThemeColours(0xFF080B0B, 0xFF0E1212, 0xFF151A1A, 0xFFF2F7F6, 0xFFA3ADAB, 0xFF5FE0B7),
        glow = ThemeGlow(0xFF1E7A63, placement = GlowPlacement.TOP, strength = .2f),
    ),
    EMBER(
        "Ember", "Glow", ThemeColours(0xFF0B0908, 0xFF120F0D, 0xFF1B1613, 0xFFF7F2EE, 0xFFADA39C, 0xFFFF9A52),
        glow = ThemeGlow(0xFFB4480A, placement = GlowPlacement.ARTWORK, strength = .24f),
    ),
    LAGOON(
        "Lagoon", "Glow", ThemeColours(0xFF070A0C, 0xFF0D1114, 0xFF141A1F, 0xFFF1F6F9, 0xFFA1ABB3, 0xFF57C7E8),
        glow = ThemeGlow(0xFF17607A, placement = GlowPlacement.TOP, strength = .22f),
    ),
    NEBULA(
        "Nebula", "Glow", ThemeColours(0xFF0A080D, 0xFF110E16, 0xFF19151F, 0xFFF5F1FA, 0xFFA9A1B5, 0xFFD29BFF),
        glow = ThemeGlow(0xFF6A32A8, placement = GlowPlacement.ARTWORK, strength = .3f),
    ),
    /*
     * Two desktops everybody of a certain age can picture. 98 is the grey of its window face with white
     * where a list sat and the navy of a title bar for the accent; XP is Luna's beige page, the pale blue of
     * Explorer's task pane and the blue of its taskbar. The system colours those releases shipped with,
     * as near as a six-colour theme can hold them -- and then the skin draws the rest, the bevels, title
     * bars and taskbars, from [Windows98Colours] and [WindowsXpColours].
     */
    WINDOWS_98("98", "Windows", ThemeColours(0xFFC0C0C0, 0xFFB4B4B4, 0xFFFFFFFF, 0xFF000000, 0xFF3A3A3A, 0xFF000080, light = true), ThemeSkin.WINDOWS_98),
    /*
     * 98 as Noctorium would have shipped it: the same bevels, title bars, taskbar and desktop, drawn in the
     * night instead of the grey -- a dark violet face, black lists, violet title bars and a night-sky desktop,
     * with Noctorium's own accent for links. The 98 skin draws it from [Windows98Palette.NOCTORIUM].
     */
    WINDOWS_98_NOCTORIUM("Noctorium 98", "Windows", ThemeColours(0xFF231B2E, 0xFF1B1524, 0xFF0B0810, 0xFFF8F4FF, 0xFFCFC5DA, 0xFFB47CFF), ThemeSkin.WINDOWS_98),
    WINDOWS_XP("XP", "Windows",ThemeColours(0xFFECE9D8, 0xFFD6DFF7, 0xFFFFFFFF, 0xFF000000, 0xFF4D4D4D, 0xFF245EDC, light = true), ThemeSkin.WINDOWS_XP),
    /*
     * The window as a pane of smoked glass, after the browsers that let the desktop show through their chrome:
     * the page is the desktop behind it, blurred and darkened by the system, with the panels and cards a little
     * more frosted so the writing on them stays readable whatever the wallpaper is. An ice-blue accent, since
     * glass has no colour of its own. Where a window cannot be see-through these are a cool, dark slate.
     */
    GLASS("Glass", "Glass", ThemeColours(0xFF0E1218, 0xFF141921, 0xFF1C232D, 0xFFF4F7FB, 0xFFB9C3D0, 0xFF8FD3FF), seeThrough = true),
    /*
     * A secret: near-black, with crimson in everything that is noticed and the players' own streaks and gold ring
     * drawn over the page, and the listener's own picture behind it if they give one. Reached only by the code
     * "sh@d0w" in Settings › Experimental -- see [hidden].
     */
    SHADOW("Shadow", "Secret", ThemeColours(0xFF070506, 0xFF0E0A0B, 0xFF181012, 0xFFF5EFEF, 0xFFB3A2A4, 0xFFE3262F),
        glow = ThemeGlow(0xFFC8102E, placement = GlowPlacement.TOP, strength = .24f), hidden = true),
    /** Bundled Shadow artwork and a separate Chaos Control design, unlocked only by sh@d0w2. */
    SHADOW_CHAOS("Shadow · Chaos Control", "Secret",
        ThemeColours(0xFF050608, 0xFF0C0E12, 0xFF17191F, 0xFFFFF8EE, 0xFFBDB5B0, 0xFFFF3546),
        glow = ThemeGlow(0xFFB50922, placement = GlowPlacement.TOP, strength = .18f), hidden = true),
    /*
     * The seasons' own, put on by "Seasons" for a while each year (see [Season]) and offered nowhere else: ice on a
     * winter night, spring's green on white, a summer evening's warmth, and Halloween's orange on purple-black.
     */
    SEASON_WINTER("Winter", "Seasons", ThemeColours(0xFF07101C, 0xFF0B1624, 0xFF142236, 0xFFF0F6FF, 0xFFB4C4D8, 0xFF9FD8FF), hidden = true),
    SEASON_SPRING("Spring", "Seasons", ThemeColours(0xFFF4FAF2, 0xFFFFFFFF, 0xFFE3F0DF, 0xFF1C2A1E, 0xFF55685A, 0xFF2F7D45, light = true), hidden = true),
    SEASON_SUMMER("Summer", "Seasons", ThemeColours(0xFF140C06, 0xFF1C1209, 0xFF2A1B0E, 0xFFFFF3E2, 0xFFDCC0A0, 0xFFFFB347), hidden = true),
    SEASON_HALLOWEEN("Halloween", "Seasons", ThemeColours(0xFF0A0610, 0xFF110A18, 0xFF1E1228, 0xFFFFF1E6, 0xFFC9B4C8, 0xFFFF7A1A), hidden = true),
    CUSTOM("Custom", "Yours", null),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
}

/** The gold of the Shadow theme's ring and trim, beside its crimson accent. */
const val SHADOW_GOLD: Long = 0xFFF2C14E

/** The themes a list of them offers: all but the secret ones, which only a code reaches. */
val offeredThemes: List<ThemePreset> get() = ThemePreset.entries.filterNot { it.hidden }

/** Whether the window is see-through: the theme in force asks for it. The listener's own colours are opaque. */
val NoctoriumPreferences.seeThrough: Boolean get() = theme.seeThrough

/** The colours in force: the preset's, or the listener's own when the preset is CUSTOM. */
fun NoctoriumPreferences.themeColours(): ThemeColours = theme.colours ?: customTheme

/** The skin in force. The listener's own colours are only colours. */
val NoctoriumPreferences.themeSkin: ThemeSkin get() = theme.skin

/** The colours the 98 skin is drawn in for this theme: Noctorium's for Noctorium 98, 98's own grey otherwise. */
val ThemePreset.windows98Palette: Windows98Palette
    get() = if (this == ThemePreset.WINDOWS_98_NOCTORIUM) Windows98Palette.NOCTORIUM else Windows98Palette.STANDARD

/** The colours the 98 skin is drawn in, while it is the skin in force. */
val NoctoriumPreferences.windows98Palette: Windows98Palette get() = theme.windows98Palette

/**
 * How a theme is drawn beyond its colours.
 *
 * Nearly every theme is a palette: the same interface in other colours. The Windows ones cannot be -- 98 is
 * bevelled grey slabs, navy title bars and a teal desktop, XP is Luna's rounded blue and its green start
 * button -- and as palettes alone they were a grey or beige page that only reminded anybody of Windows. A
 * skin is the rest of the look, which each player draws in its own way from the same numbers.
 */
enum class ThemeSkin { STANDARD, WINDOWS_98, WINDOWS_XP }

/**
 * Windows 98's system colours, as its Windows Standard scheme set them: what every bevel, title bar and list
 * of the time was drawn with, so that the 98 skin is the same grey on every player.
 *
 * A raised edge is two lines on each side: [HIGHLIGHT] then [LIGHT] along the top and the left, [DARK_SHADOW]
 * then [SHADOW] along the bottom and the right, outermost first. A sunken one is the same four the other way
 * round. A window's frame swaps the outer pair for [LIGHT] outside and [HIGHLIGHT] within.
 */
object Windows98Colours {
    const val FACE = 0xFFC0C0C0
    const val HIGHLIGHT = 0xFFFFFFFF
    const val LIGHT = 0xFFDFDFDF
    const val SHADOW = 0xFF808080
    const val DARK_SHADOW = 0xFF000000

    /** Where a list, a field or a document sat: white, inside a sunken edge. */
    const val WINDOW = 0xFFFFFFFF
    const val TEXT = 0xFF000000

    /** Writing on something that cannot be used, with [HIGHLIGHT] a pixel below and to the right of it. */
    const val GREY_TEXT = 0xFF808080
    const val SELECTION = 0xFF000080
    const val SELECTION_TEXT = 0xFFFFFFFF

    /** The active title bar, from the first to the second, left to right; then a window not in use. */
    const val TITLE = 0xFF000080
    const val TITLE_END = 0xFF1084D0
    const val INACTIVE_TITLE = 0xFF808080
    const val INACTIVE_TITLE_END = 0xFFB5B5B5
    const val TITLE_TEXT = 0xFFFFFFFF
    const val TOOLTIP = 0xFFFFFFE1

    /** The desktop behind every window: the teal 98 was installed with. */
    const val DESKTOP = 0xFF008080
}

/**
 * Everything the 98 skin is drawn with, as one set: [STANDARD], which is [Windows98Colours] as 98 shipped them,
 * or [NOCTORIUM], the same look at night.
 *
 * 98 let anybody change its scheme -- Eggplant, Plum, High Contrast Black -- and every bevel and title bar
 * followed, because each was drawn from these roles rather than from a grey of its own. The skins read them
 * the same way, so a palette here is a whole 98 on every player. The bevel rule is the one written on
 * [Windows98Colours]: on a dark face it holds as long as [highlight] and [light] are paler than [face], and
 * [shadow] and [darkShadow] darker.
 */
data class Windows98Palette(
    val face: Long,
    val highlight: Long,
    val light: Long,
    val shadow: Long,
    val darkShadow: Long,
    /** Where a list, a field or a document sits, inside a sunken edge; [text] is written on it and on [face]. */
    val window: Long,
    val text: Long,
    val greyText: Long,
    val selection: Long,
    val selectionText: Long,
    val title: Long,
    val titleEnd: Long,
    val inactiveTitle: Long,
    val inactiveTitleEnd: Long,
    val titleText: Long,
    /** A tooltip's face, with [text] on it. */
    val tooltip: Long,
    val desktop: Long,
) {
    /** True when [face] is a dark one, for whatever a player needs to turn round, such as its system bars. */
    val dark: Boolean get() = contrastRatio(0xFFFFFFFF, face) > contrastRatio(0xFF000000, face)

    companion object {
        val STANDARD = Windows98Palette(
            face = Windows98Colours.FACE,
            highlight = Windows98Colours.HIGHLIGHT,
            light = Windows98Colours.LIGHT,
            shadow = Windows98Colours.SHADOW,
            darkShadow = Windows98Colours.DARK_SHADOW,
            window = Windows98Colours.WINDOW,
            text = Windows98Colours.TEXT,
            greyText = Windows98Colours.GREY_TEXT,
            selection = Windows98Colours.SELECTION,
            selectionText = Windows98Colours.SELECTION_TEXT,
            title = Windows98Colours.TITLE,
            titleEnd = Windows98Colours.TITLE_END,
            inactiveTitle = Windows98Colours.INACTIVE_TITLE,
            inactiveTitleEnd = Windows98Colours.INACTIVE_TITLE_END,
            titleText = Windows98Colours.TITLE_TEXT,
            tooltip = Windows98Colours.TOOLTIP,
            desktop = Windows98Colours.DESKTOP,
        )

        /**
         * 98 in Noctorium's night: a dark violet face lit along its top edges in a paler violet, lists and fields
         * as black as Night's panels, title bars from a deep violet into Noctorium's own, Day's violet for a
         * selection, and behind it all a night sky rather than the teal.
         *
         * The lit edges are brighter than 98's are against its grey, on purpose. 98's depth comes mostly from the
         * black along the bottom and the right, and black on a dark face hardly shows; so here the light along the
         * top and the left carries it, standing out from the face more than twice as much as 98's white does from
         * its grey, or every button reads as a flat box.
         */
        val NOCTORIUM = Windows98Palette(
            face = 0xFF231B2E,
            highlight = 0xFF8F7BB8,
            light = 0xFF45395A,
            shadow = 0xFF120D18,
            darkShadow = 0xFF000000,
            window = 0xFF0B0810,
            text = 0xFFF8F4FF,
            greyText = 0xFF7D7191,
            selection = 0xFF7C3AED,
            selectionText = 0xFFFFFFFF,
            title = 0xFF2B0E5C,
            titleEnd = 0xFF8B5CF6,
            inactiveTitle = 0xFF2D2737,
            inactiveTitleEnd = 0xFF5A5068,
            titleText = 0xFFFFFFFF,
            tooltip = 0xFF1D1826,
            desktop = 0xFF140A26,
        )
    }
}

/**
 * Windows XP's Luna, in its default blue: its windows, title bars, buttons, progress bars and taskbar.
 *
 * Luna drew most of itself from bitmaps rather than from system colours, so these are read off them: the stops
 * of its gradients rather than one flat value each.
 */
object WindowsXpColours {
    /** The window face: the beige every dialog and toolbar sat on. */
    const val FACE = 0xFFECE9D8
    const val WINDOW = 0xFFFFFFFF
    const val TEXT = 0xFF000000
    const val GREY_TEXT = 0xFFACA899
    const val SELECTION = 0xFF316AC5
    const val SELECTION_TEXT = 0xFFFFFFFF

    /** The title bar, top to bottom: a bright rim, the deep blue, lighter again towards a darker foot. */
    const val TITLE_TOP = 0xFF0997FF
    const val TITLE = 0xFF0053EE
    const val TITLE_LOW = 0xFF0066FF
    const val TITLE_FOOT = 0xFF003DD7
    const val INACTIVE_TITLE = 0xFF7A96DF
    const val TITLE_TEXT = 0xFFFFFFFF

    /** The frame round a window, in the same blue. */
    const val FRAME = 0xFF0831D9

    /** The caption buttons: blue with a white glyph, and the close button's red. */
    const val CAPTION_BUTTON = 0xFF2A6CF0
    const val CLOSE = 0xFFE0532F

    /** A button: a rounded edge of this dark blue over white fading to [BUTTON_FOOT], glowing [HOT] when pointed at. */
    const val BUTTON_EDGE = 0xFF003C74
    const val BUTTON_FOOT = 0xFFD6D0C5
    const val HOT = 0xFFF8B636
    const val FOCUS = 0xFF98B8EA

    /** The pale blue round a text box or a list. */
    const val FIELD_EDGE = 0xFF7F9DB9

    /** A group box's edge, and the blue of its title. */
    const val GROUP_EDGE = 0xFFD0D0BF
    const val GROUP_TITLE = 0xFF0046D5

    /** A tab's edge, and the orange along the top of the one chosen. */
    const val TAB_EDGE = 0xFF919B9C
    const val TAB_CHOSEN = 0xFFFFC83C

    /** The progress bar's green blocks: pale at their top and bottom, deep through the middle. */
    const val PROGRESS_LIGHT = 0xFFACEDAD
    const val PROGRESS = 0xFF2ED330

    /** The scroll bar's pale blue thumb and arrow buttons, edged a little darker, with dark blue arrows. */
    const val SCROLL_THUMB = 0xFFC8D6FB
    const val SCROLL_EDGE = 0xFFA4B9F1
    const val SCROLL_ARROW = 0xFF4D6185

    /** The taskbar, top to bottom; the start button's green; the tray at its right end, edged on its left. */
    const val TASKBAR_TOP = 0xFF3168D5
    const val TASKBAR = 0xFF245DDA
    const val TASKBAR_FOOT = 0xFF1941A5
    const val START = 0xFF3C9A3C
    const val START_LIGHT = 0xFF5DB85D
    const val TRAY = 0xFF0F8BF2
    const val TRAY_EDGE = 0xFF1042AF

    /** Explorer's task pane down the left of a folder: a blue gradient, top to bottom, holding pale panels. */
    const val TASK_PANE_TOP = 0xFF7BA2E7
    const val TASK_PANE_FOOT = 0xFF6375D6
    const val TASK_PANEL = 0xFFD6DFF7
    const val TASK_PANEL_TITLE = 0xFF215DC6
    const val TOOLTIP = 0xFFFFFFE1

    /** A desktop of a blue sky over a green hill: only the colours of one, since XP's was a photograph. */
    const val SKY = 0xFF3B73D4
    const val SKY_LOW = 0xFFA8CBF3
    const val HILL = 0xFF5CA332
    const val HILL_SHADE = 0xFF2F7D1F
}

/**
 * The accent in force, given what the artwork offered.
 *
 * "Theme's own" takes the theme's accent; "Match the artwork" takes the cover's colour and falls back to
 * the theme's when there is no cover or nothing was sampled from it; a named accent is itself. The cover's
 * colour is the one [ArtworkColour.of] finds, the same one an artwork glow takes its light from.
 */
fun NoctoriumPreferences.resolvedAccent(artworkArgb: Long?): Long = when (accent) {
    AccentPreset.THEME -> themeColours().accent
    AccentPreset.ARTWORK -> artworkArgb ?: themeColours().accent
    AccentPreset.CUSTOM -> customAccent or 0xFF000000L
    else -> accent.argb ?: themeColours().accent
}

/**
 * Reads "#RRGGBB" or "RRGGBB" -- also with an alpha in front -- into an opaque ARGB value, or null.
 *
 * Forgiving about the hash and the case, strict about the length: a five-digit colour is a typo, not a
 * colour, and guessing at what was meant would paint the interface a surprise. SimpMusic's custom colour
 * box parses the same way.
 */
fun parseHexColour(text: String): Long? {
    val clean = text.trim().removePrefix("#")
    val argb = when (clean.length) {
        6 -> "FF$clean"
        8 -> clean
        else -> return null
    }
    if (argb.any { it !in "0123456789abcdefABCDEF" }) return null
    return argb.toLong(16) or 0xFF000000L
}

/** The colour as "#RRGGBB", for a text field. */
fun Long.toHexColour(): String = "#%06X".format(this and 0xFFFFFF)

/**
 * The contrast between two colours as WCAG counts it, 1 for identical and 21 for black on white.
 *
 * Used by the tests to keep every shipped theme readable, and by the custom editor to warn when the
 * writing is about to disappear into the page.
 */
fun contrastRatio(foreground: Long, background: Long): Double {
    val l1 = relativeLuminance(foreground)
    val l2 = relativeLuminance(background)
    val lighter = maxOf(l1, l2)
    val darker = minOf(l1, l2)
    return (lighter + 0.05) / (darker + 0.05)
}

/**
 * The colour of writing and icons laid on [accent]: a button's label, the triangle on a play button, the tick
 * on a chosen chip, the thumb of a switch that is on.
 *
 * Dark on a bright accent and white on a deep one, the dark being the accent itself taken most of the way to
 * black so that it still belongs to it. These are the sums the desktop and the phone each did for themselves,
 * brought here once the Glow themes made the accent white, since a white button with a white triangle on it
 * is a white circle. It is here for every player to take -- Material's onPrimary on the desktop and the phone,
 * the web's --on-accent, the terminal's -- so that a label is the same colour everywhere, where the web and
 * the terminal each had their own idea of how bright is bright.
 */
fun onAccent(accent: Long): Long =
    if (relativeLuminance(accent) > .35) mixColours(accent, 0xFF000000, .84) else 0xFFFFFFFF

/** Writing on this theme's own accent. For the accent in force, which may not be the theme's, [onAccent] that. */
val ThemeColours.onAccent: Long get() = onAccent(accent)

/** [from] taken [ratio] of the way to [to], channel by channel, rounded as Compose rounds a colour. */
private fun mixColours(from: Long, to: Long, ratio: Double): Long {
    fun channel(shift: Int): Long {
        val a = (from shr shift) and 0xFF
        val b = (to shr shift) and 0xFF
        return Math.round(a + (b - a) * ratio).coerceIn(0, 255) shl shift
    }
    return 0xFF000000L or channel(16) or channel(8) or channel(0)
}

internal fun relativeLuminance(argb: Long): Double {
    fun channel(shift: Int): Double {
        val c = ((argb shr shift) and 0xFF) / 255.0
        return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
    }
    return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
}
