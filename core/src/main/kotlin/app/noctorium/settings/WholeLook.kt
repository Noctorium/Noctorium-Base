package app.noctorium.settings

import app.noctorium.language.t
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What likes a song, drawn as. */
@Serializable
enum class LikeIcon(displayName: String) {
    HEART("Heart"),
    STAR("Star"),
    THUMB("Thumb"),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
}

/** The shape behind the player's buttons. */
@Serializable
enum class ButtonShape(displayName: String, description: String) {
    ROUND("Round", "Round buttons, as they have always been."),
    SQUARE("Square", "Square buttons with softened corners."),
    PLAIN("Plain", "The icon by itself, with nothing behind it."),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
    private val descriptionInEnglish = description
    val description: String get() = t(descriptionInEnglish)
}

/** How wide apart the lyrics' lines are. */
@Serializable
enum class LyricsSpacing(displayName: String, val scale: Float) {
    TIGHT("Tight", .82f),
    DEFAULT("Default", 1f),
    WIDE("Wide", 1.35f),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
}

/** How the line being sung is told from the rest. */
@Serializable
enum class LyricsHighlight(displayName: String, description: String) {
    COLOUR("Colour", "The line in the accent or in bright writing, as it has always been."),
    PILL("Pill", "The line on a soft pill of the accent."),
    LARGER("Larger", "The line a size up from the rest."),
    WORDS("Word by word", "Each word fills with the accent as it is sung, to sing along."),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
    private val descriptionInEnglish = description
    val description: String get() = t(descriptionInEnglish)
}

/** The player's buttons in the listener's own order, forgiving one from a later version. */
object PlayerButtonListSerializer : ForgivingEnumListSerializer<PlayerButton>(PlayerButton.entries)

/**
 * [this] group of a bar's buttons in the listener's [order]; those the order says nothing of stay after the ones it does,
 * as they were. A bar's groups stay where the bar has them: only the order within one changes.
 */
fun List<PlayerButton>.inOrder(order: List<PlayerButton>): List<PlayerButton> =
    if (order.isEmpty()) this else sortedBy { button -> order.indexOf(button).let { if (it < 0) order.size + indexOf(button) else it } }

/** [order] -- or, with none yet, the buttons as they come -- with [button] one place earlier or later. */
fun movedButton(order: List<PlayerButton>, button: PlayerButton, by: Int): List<PlayerButton> {
    val all = (order + PlayerButton.entries).distinct().toMutableList()
    val from = all.indexOf(button)
    all.add((from + by).coerceIn(0, all.lastIndex), all.removeAt(from))
    return all
}

/**
 * A whole look: everything that changes how Noctorium is drawn and nothing that says who is listening -- no account, no
 * key, no folder and no picture. A part left null is left as it is.
 */
@Serializable
data class WholeLook(
    val name: String,
    val theme: ThemePreset? = null,
    val customTheme: ThemeColours? = null,
    val accent: AccentPreset? = null,
    val customAccent: Long? = null,
    val surface: SurfaceStyle? = null,
    val font: FontChoice? = null,
    val corners: CornerStyle? = null,
    val seekBar: ProgressBarStyle? = null,
    val playerBar: PlayerBarStyle? = null,
    val phoneBar: PhonePlayerBarStyle? = null,
    val volume: VolumeLook? = null,
    val lyrics: LyricsLook? = null,
    val visualiser: VisualiserStyle? = null,
    val icons: IconSet? = null,
    val likeIcon: LikeIcon? = null,
    val buttons: ButtonShape? = null,
    val home: HomeLayout? = null,
    val cover: CoverStyle? = null,
    val backdrop: NowPlayingBackdrop? = null,
    val animations: Boolean? = null,
    val customBar: CustomPlayerBar? = null,
    val customNowPlaying: CustomNowPlaying? = null,
) {
    companion object {
        const val MOST = 30
        private const val LONGEST_FILE = 64 * 1024
        private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; explicitNulls = false; prettyPrint = true }

        /** A whole look as a file's text. */
        fun write(look: WholeLook): String = json.encodeToString(LookFile.serializer(), LookFile(1, look))

        /** The whole look a file's [text] holds, or null when it is not one. A part this build does not know is left out. */
        fun read(text: String): WholeLook? {
            if (text.length > LONGEST_FILE) return null
            val file = runCatching { json.decodeFromString(LookFile.serializer(), text) }.getOrNull() ?: return null
            if (file.noctoriumLook != 1) return null
            val look = file.look
            return look.copy(
                name = SavedTheme.cleanName(look.name),
                customAccent = look.customAccent?.let { it and 0xFFFFFF or 0xFF000000 },
                // A secret theme is reached by its code, not by somebody else's file; and a theme of one's own needs its colours.
                theme = look.theme?.takeUnless { it.hidden || (it == ThemePreset.CUSTOM && look.customTheme == null) },
                customTheme = look.customTheme?.let { c ->
                    fun solid(argb: Long) = argb and 0xFFFFFF or 0xFF000000
                    ThemeColours(solid(c.background), solid(c.panel), solid(c.card), solid(c.text), solid(c.subtext), solid(c.accent), c.light)
                },
            )
        }

        /** The looks that come with Noctorium, each a whole one by itself. */
        val BUILT_IN: List<WholeLook> get() = listOf(
            WholeLook(
                t("Minimal"), ThemePreset.NOCTORIUM_NIGHT, accent = AccentPreset.THEME, surface = SurfaceStyle.SOLID, font = FontChoice.DEFAULT,
                corners = CornerStyle.SOFT, seekBar = ProgressBarStyle.MINIMAL, playerBar = PlayerBarStyle.SLIM, phoneBar = PhonePlayerBarStyle.LINE,
                volume = VolumeLook(VolumeShape.PILL, percentage = false), lyrics = LyricsLook(), visualiser = VisualiserStyle.OFF, icons = IconSet.LINE,
                likeIcon = LikeIcon.HEART, buttons = ButtonShape.PLAIN, home = HomeLayout.COMPACT, cover = CoverStyle.ROUNDED, backdrop = NowPlayingBackdrop.PLAIN,
            ),
            WholeLook(
                t("Retro"), ThemePreset.WINDOWS_98_NOCTORIUM, accent = AccentPreset.THEME, surface = SurfaceStyle.SOLID, font = FontChoice.VT323,
                corners = CornerStyle.SHARP, seekBar = ProgressBarStyle.CLASSIC, playerBar = PlayerBarStyle.TASKBAR, phoneBar = PhonePlayerBarStyle.TASKBAR,
                volume = VolumeLook(VolumeShape.VERTICAL, VolumeStyle.RETRO), lyrics = LyricsLook(), visualiser = VisualiserStyle.BARS, icons = IconSet.SHARP,
                likeIcon = LikeIcon.STAR, buttons = ButtonShape.SQUARE, home = HomeLayout.CLASSIC, cover = CoverStyle.SQUARE, backdrop = NowPlayingBackdrop.PLAIN,
            ),
            WholeLook(
                t("Studio"), ThemePreset.SMOKE, accent = AccentPreset.MINT, surface = SurfaceStyle.SOLID, font = FontChoice.MONO,
                corners = CornerStyle.SHARP, seekBar = ProgressBarStyle.RULER, playerBar = PlayerBarStyle.DISPLAY, phoneBar = PhonePlayerBarStyle.CONTROLS,
                volume = VolumeLook(VolumeShape.VERTICAL, VolumeStyle.STUDIO), lyrics = LyricsLook(), visualiser = VisualiserStyle.LEVEL_METER, icons = IconSet.OUTLINED,
                likeIcon = LikeIcon.STAR, buttons = ButtonShape.SQUARE, home = HomeLayout.COMPACT, cover = CoverStyle.SQUARE, backdrop = NowPlayingBackdrop.PLAIN,
            ),
            WholeLook(
                t("Neon"), ThemePreset.SYNTHWAVE, accent = AccentPreset.THEME, surface = SurfaceStyle.SOLID, font = FontChoice.DEFAULT,
                corners = CornerStyle.ROUND, seekBar = ProgressBarStyle.NEON, playerBar = PlayerBarStyle.FLOATING, phoneBar = PhonePlayerBarStyle.FLOATING,
                volume = VolumeLook(VolumeShape.DIAL, VolumeStyle.NEON), lyrics = LyricsLook(glow = true), visualiser = VisualiserStyle.MIRROR, icons = IconSet.OUTLINED,
                likeIcon = LikeIcon.HEART, buttons = ButtonShape.ROUND, home = HomeLayout.CLASSIC, cover = CoverStyle.ROUNDED, backdrop = NowPlayingBackdrop.WASH,
            ),
            WholeLook(
                t("Cosy"), ThemePreset.NOCTORIUM_PAPER, accent = AccentPreset.THEME, surface = SurfaceStyle.SOLID, font = FontChoice.NUNITO,
                corners = CornerStyle.ROUND, seekBar = ProgressBarStyle.THICK, playerBar = PlayerBarStyle.CENTERED, phoneBar = PhonePlayerBarStyle.CLASSIC,
                volume = VolumeLook(VolumeShape.PILL, VolumeStyle.PAPER), lyrics = LyricsLook(spacing = LyricsSpacing.WIDE), visualiser = VisualiserStyle.WAVE, icons = IconSet.ROUNDED,
                likeIcon = LikeIcon.HEART, buttons = ButtonShape.ROUND, home = HomeLayout.TILES, cover = CoverStyle.ROUNDED, backdrop = NowPlayingBackdrop.PLAIN,
            ),
            WholeLook(
                t("Cinema"), ThemePreset.AFTERGLOW, accent = AccentPreset.ARTWORK, surface = SurfaceStyle.GLASS, font = FontChoice.DEFAULT,
                corners = CornerStyle.ROUND, seekBar = ProgressBarStyle.GRADIENT, playerBar = PlayerBarStyle.ISLAND, phoneBar = PhonePlayerBarStyle.SPOTLIGHT,
                volume = VolumeLook(VolumeShape.VERTICAL, VolumeStyle.GLASS), lyrics = LyricsLook(size = LyricsSize.LARGE, highlight = LyricsHighlight.LARGER), visualiser = VisualiserStyle.RING,
                icons = IconSet.ROUNDED, likeIcon = LikeIcon.HEART, buttons = ButtonShape.PLAIN, home = HomeLayout.TILES, cover = CoverStyle.ROUNDED, backdrop = NowPlayingBackdrop.COVER,
            ),
        )
    }
}

@Serializable
private data class LookFile(val noctoriumLook: Int, val look: WholeLook)

/** Everything about how Noctorium is drawn now, as one look called [name]. */
fun NoctoriumPreferences.asLook(name: String): WholeLook = WholeLook(
    name = SavedTheme.cleanName(name),
    theme = theme.takeUnless { it.hidden },
    customTheme = customTheme.takeIf { theme == ThemePreset.CUSTOM },
    accent = accent,
    customAccent = customAccent,
    surface = surfaceStyle,
    font = font,
    corners = cornerStyle,
    seekBar = progressBarStyle,
    playerBar = playerBarStyle,
    phoneBar = phone.playerBarStyle,
    volume = volumeLook,
    lyrics = lyrics,
    visualiser = visualiser,
    icons = iconSet,
    likeIcon = likeIcon,
    buttons = buttonShape,
    home = homeLayout,
    cover = desktop.nowPlaying.cover,
    backdrop = desktop.nowPlaying.backdrop,
    animations = animations,
    customBar = customPlayerBar,
    customNowPlaying = customNowPlaying,
)

/**
 * These preferences wearing [look], with how they were kept in [NoctoriumPreferences.lookBefore] for Undo. One theme
 * from then on: a look put on by hand should not be taken off by nightfall.
 */
fun NoctoriumPreferences.wearing(look: WholeLook): NoctoriumPreferences = copy(
    lookBefore = asLook(t("Before")),
    themeBefore = dayAndNight.mode,
    dayAndNight = dayAndNight.copy(mode = ThemeMode.ONE),
    theme = look.theme ?: theme,
    customTheme = look.customTheme ?: customTheme,
    accent = look.accent ?: accent,
    customAccent = look.customAccent ?: customAccent,
    surfaceStyle = look.surface ?: surfaceStyle,
    font = look.font ?: font,
    cornerStyle = look.corners ?: cornerStyle,
    progressBarStyle = look.seekBar ?: progressBarStyle,
    playerBarStyle = look.playerBar ?: playerBarStyle,
    phone = phone.copy(playerBarStyle = look.phoneBar ?: phone.playerBarStyle),
    volumeLook = look.volume ?: volumeLook,
    lyrics = look.lyrics ?: lyrics,
    visualiser = look.visualiser ?: visualiser,
    iconSet = look.icons ?: iconSet,
    likeIcon = look.likeIcon ?: likeIcon,
    buttonShape = look.buttons ?: buttonShape,
    homeLayout = look.home ?: homeLayout,
    desktop = desktop.copy(nowPlaying = desktop.nowPlaying.copy(cover = look.cover ?: desktop.nowPlaying.cover, backdrop = look.backdrop ?: desktop.nowPlaying.backdrop)),
    animations = look.animations ?: animations,
    customPlayerBar = look.customBar?.normalised() ?: customPlayerBar,
    customNowPlaying = look.customNowPlaying?.normalised() ?: customNowPlaying,
)

/** As they were before the last look was put on. */
fun NoctoriumPreferences.withoutLook(): NoctoriumPreferences {
    val before = lookBefore ?: return this
    return wearing(before).copy(lookBefore = null, dayAndNight = dayAndNight.copy(mode = themeBefore))
}
