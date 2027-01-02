package app.noctorium.settings

import app.noctorium.language.t
import app.noctorium.platform.TextFiles

import app.noctorium.core.Destination
import app.noctorium.discord.DiscordPresenceSettings
import app.noctorium.lyrics.LyricsProviderId
import app.noctorium.widgets.StreamWidgetPreferences
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path

/**
 * Browsers yt-dlp can read cookies from. Chromium-based browsers keep their cookie database locked while
 * running and, on Windows, encrypt it with App-Bound Encryption from Chrome 127 onwards, which yt-dlp cannot
 * decrypt — Firefox is listed first because it is the only one that works without extra steps.
 */
@Serializable
enum class BrowserSession(
    val displayName: String,
    val ytDlpName: String,
    val processName: String,
    val chromium: Boolean,
) {
    FIREFOX("Mozilla Firefox", "firefox", "firefox", false),
    CHROME("Google Chrome", "chrome", "chrome", true),
    EDGE("Microsoft Edge", "edge", "msedge", true),
    BRAVE("Brave", "brave", "brave", true),
    OPERA("Opera", "opera", "opera", true),
    VIVALDI("Vivaldi", "vivaldi", "vivaldi", true),
}

/**
 * Where Noctorium gets the cookies for one provider: either a browser profile yt-dlp reads directly, or a
 * Netscape-format cookies.txt the listener exported. Only the location is stored — never cookie values.
 */
@Serializable
data class CookieSource(
    val browser: BrowserSession? = null,
    val profile: String = "",
    val container: String = "",
    val cookieFile: String = "",
    val verifiedAtEpochSeconds: Long? = null,
) {
    val isConfigured: Boolean get() = cookieFile.isNotBlank() || browser != null
    val usesCookieFile: Boolean get() = cookieFile.isNotBlank()

    fun ytDlpArguments(): List<String> = when {
        cookieFile.isNotBlank() -> listOf("--cookies", cookieFile)
        browser != null -> listOf("--cookies-from-browser", browserSpecification())
        else -> emptyList()
    }

    /** yt-dlp's `BROWSER[:PROFILE][::CONTAINER]` selector. */
    fun browserSpecification(): String {
        val name = browser?.ytDlpName ?: return ""
        return buildString {
            append(name)
            if (profile.isNotBlank()) append(':').append(profile)
            if (container.isNotBlank()) append("::").append(container)
        }
    }

    fun describe(): String = when {
        cookieFile.isNotBlank() -> t("cookies.txt file")
        browser != null -> buildString {
            append(browser.displayName)
            if (profile.isNotBlank()) append(t(" · profile ")).append(profile)
            if (container.isNotBlank()) append(t(" · container ")).append(container)
        }
        else -> t("Public mode")
    }

    companion object {
        fun ofBrowser(browser: BrowserSession, profile: String = "", container: String = "") =
            CookieSource(browser = browser, profile = profile.trim(), container = container.trim())

        fun ofFile(path: String) = CookieSource(cookieFile = path.trim())
    }
}

enum class AccountConnectionStatus { DISCONNECTED, CHECKING, CONNECTED, WARNING, ERROR }

/** Live result of the last connection check. Never persisted — a session is only trusted after it is checked. */
data class AccountConnectionState(
    val status: AccountConnectionStatus = AccountConnectionStatus.DISCONNECTED,
    val detail: String? = null,
    val hint: String? = null,
)

/**
 * Accent the whole interface is built from.
 *
 * THEME has no colour of its own: it is whatever the chosen theme's accent is, which is what most people
 * want once they have picked a theme. ARTWORK follows the cover art. The named ones override the theme.
 */
@Serializable
enum class AccentPreset(displayName: String, val argb: Long?) {
    THEME("Theme's own", null),
    VIOLET("Violet", 0xFFB47CFF),
    MAGENTA("Magenta", 0xFFFF6EC7),
    EMBER("Ember", 0xFFFF9757),
    AZURE("Azure", 0xFF5AB2FF),
    MINT("Mint", 0xFF5FE3B0),
    ARTWORK("Match the artwork", null),
    /** The listener's own colour, kept in [NoctoriumPreferences.customAccent]. */
    CUSTOM("Your own", null),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
}

@Serializable
enum class BackgroundDepth(displayName: String, description: String) {
    AMOLED("Pure black", "True black, which saves power on OLED panels."),
    DARK("Soft dark", "Lifted slightly off black, gentler in a lit room."),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
    private val descriptionInEnglish = description
    val description: String get() = t(descriptionInEnglish)
}

@Serializable
enum class CardSize(displayName: String, val widthDp: Int) {
    COMPACT("Compact", 140),
    COMFORTABLE("Comfortable", 172),
    LARGE("Large", 208),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
}

@Serializable
enum class BadgePolicy(displayName: String, description: String) {
    AUTO("Only when mixed", "Shown when a row holds more than one service."),
    ALWAYS("Always", "Every card names its service."),
    NEVER("Never", "No service badges anywhere."),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
    private val descriptionInEnglish = description
    val description: String get() = t(descriptionInEnglish)
}

@Serializable
enum class HoverControls(displayName: String, description: String) {
    ON_HOVER("On hover", "Play and menu buttons appear when you point at something."),
    ALWAYS("Always visible", "Buttons stay put, easier to find and to hit."),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
    private val descriptionInEnglish = description
    val description: String get() = t(descriptionInEnglish)
}

@Serializable
enum class TimeDisplay(displayName: String) {
    TOTAL("Total length"),
    REMAINING("Time remaining"),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
}

/** Where the Settings button lives: on the home screen beside the profile picture, or in the sidebar or bottom bar. */
@Serializable
enum class SettingsButton(displayName: String) {
    HOME("Home screen"),
    TOOLBAR("Toolbar"),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
}

@Serializable
enum class StartPage(displayName: String) {
    HOME("Home"),
    SEARCH("Search"),
    LIBRARY("Library"),
    NOW_PLAYING("Now playing"),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
}

/** Layout of the desktop's player bar. The phone has its own, [PhonePlayerBarStyle]. */
@Serializable
enum class PlayerBarStyle(displayName: String, description: String) {
    INLINE(
        "Inline",
        "One row: transport on the left, then the track, the seek bar and the tools.",
    ),
    STACKED(
        "Stacked",
        "Seek bar across the top, with the track on the left and controls centred beneath.",
    ),
    CENTERED(
        "Centred",
        "The track on the left, the controls in the middle with the seek bar under them, the tools on the right.",
    ),
    SLIM(
        "Slim",
        "One short row with every control and a hairline of progress, so the page gets as much of the window as it can.",
    ),
    SLIM_LEFT(
        "Slim left",
        "Slim with the controls on the left and the track after them.",
    ),
    SPOTLIGHT(
        "Spotlight",
        "A taller bar with a large cover, tinted with the colours of the artwork.",
    ),
    FLOATING(
        "Floating",
        "The bar lifted off the edge of the window and rounded, with a gap all round it, like a dock.",
    ),
    ISLAND(
        "Island",
        "Only a small pill in the middle: the cover, the track, previous, play and next, and the progress along its edge.",
    ),
    DISPLAY(
        "Display",
        "The track in a display at the centre, like a stereo's, with the controls to its left and the volume to its right.",
    ),
    TASKBAR(
        "Taskbar",
        "A desktop's taskbar: a start button that opens Now playing, the song as a pressed button, and a tray with the volume and the clock.",
    ),
    /**
     * A desktop music player's toolbar: flat buttons in one row -- add to a playlist, previous, play, pause, stop and
     * next -- then a slider, the time, and repeat, shuffle and the volume. Play and pause are two buttons here,
     * as they were on the players it is drawn after, and Stop is among the buttons whether or not it is asked
     * for elsewhere: see [PlayerButton.isShown] and its partOfLayout.
     */
    TOOLBAR(
        "Toolbar",
        "One row of flat buttons, as a desktop music player has them: add to a playlist, previous, play, pause, stop and next, a slider and the time, then repeat, shuffle and the volume.",
    ),
    /**
     * The Toolbar with play and pause one button again and no add button, and every other button the bar can carry
     * along its far end: like, lyrics and the queue, then repeat and shuffle, then the sleep timer, Connect, the
     * speed and the volume. Stop is an ordinary button here, there when asked for, as on the other bars; any of the
     * rest can be put away in the same setting.
     */
    TOOLBAR_2(
        "Toolbar 2",
        "The Toolbar's flat buttons with play and pause as one, and more of them: like, lyrics and the queue, repeat and shuffle, the sleep timer, Connect, the speed and the volume.",
    ),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
    private val descriptionInEnglish = description
    val description: String get() = t(descriptionInEnglish)
}

/**
 * Layout of the phone's player bar, chosen apart from the desktop's: a bar across a wide window and a strip
 * above a thumb want different things, and a choice that suited one would be a poor default for the other.
 */
@Serializable
enum class PhonePlayerBarStyle(displayName: String, description: String) {
    CLASSIC(
        "Classic",
        "The cover, the track, play and next.",
    ),
    SLIM(
        "Slim",
        "A short strip: the track, then shuffle, previous, play, next and repeat.",
    ),
    SLIM_LEFT(
        "Slim left",
        "Slim with the controls on the left, under the other thumb, and the track after them.",
    ),
    CONTROLS(
        "Controls",
        "Previous, play and next under the track, with a seek bar you can drag.",
    ),
    SPOTLIGHT(
        "Spotlight",
        "A larger cover, over a blur of the artwork.",
    ),
    FLOATING(
        "Floating",
        "A rounded bar floating above the tabs, with a margin all round and the progress along its foot.",
    ),
    LINE(
        "Line",
        "Only the title and the artist over a thin line of progress, and play: the least that still says what is on.",
    ),
    RECORD(
        "Record",
        "The cover as a small record that turns while the music plays, with the track and play beside it.",
    ),
    TASKBAR(
        "Taskbar",
        "A start button, the song as a pressed taskbar button, and a clock, like the desktops of old.",
    ),
    /** Flat buttons in a row under the track, Stop among them, over a thin slider: the desktop's Toolbar, for a thumb. */
    TOOLBAR(
        "Toolbar",
        "The track over a row of flat buttons -- previous, play, pause, stop and next -- with a thin slider and the time.",
    ),
    /** The desktop's Toolbar 2 for a thumb: play and pause as one, and like, the queue, shuffle and repeat in the row. */
    TOOLBAR_2(
        "Toolbar 2",
        "The track over a row of flat buttons with play and pause as one, and more of them: like, previous, play, next, the queue, shuffle and repeat, over a thin slider and the time.",
    ),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
    private val descriptionInEnglish = description
    val description: String get() = t(descriptionInEnglish)
}

/** Which edge of the window the player bar is fixed to. */
@Serializable
enum class PlayerBarPosition(displayName: String, description: String) {
    BOTTOM(
        "Bottom",
        "Along the foot of the window, under whatever you are browsing.",
    ),
    TOP(
        "Top",
        "Across the head of the window, above whatever you are browsing.",
    ),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
    private val descriptionInEnglish = description
    val description: String get() = t(descriptionInEnglish)
}

/**
 * How the seek bar is drawn.
 *
 * All of them seek, by tap and by drag, and all of them say the same two times. The difference is what
 * the bar looks like while it does it, which on the one control somebody stares at for the length of
 * every song is not a small thing.
 */
@Serializable
enum class ProgressBarStyle(displayName: String, description: String) {
    MINIMAL(
        "Minimal",
        "A hairline track with a small dot, and the times sitting quietly at each end.",
    ),
    MATERIAL(
        "Material",
        "The standard slider, with a larger handle and a thicker track.",
    ),
    WAVE(
        "Wave",
        "The part that has played is a wave, and it travels while the music does.",
    ),
    SEGMENTS(
        "Segments",
        "The track in even blocks, filling one at a time.",
    ),
    CAPSULE(
        "Capsule",
        "One thick rounded bar, filled from the left. No handle, nothing else.",
    ),
    /**
     * Bars of different heights, which look like a waveform and are not one: Noctorium never holds the audio
     * to measure -- the services stream it straight to the player -- so the heights are a pattern the song
     * keeps instead. See [SeekBar.barHeights].
     */
    BARS(
        "Bars",
        "A row of thin bars of different heights, lit as the song plays. Every song has a row of its own.",
    ),
    BEADS(
        "Beads",
        "A string of dots: the ones played are filled in, and the one the song has reached is larger.",
    ),
    NEON(
        "Neon",
        "A bright line with a glow round it and a spark at its head, and what is still to come in faint dashes.",
    ),
    RULER(
        "Ruler",
        "A tick every few seconds and a longer one each minute, with a pointer riding above the song's place.",
    ),
    CLASSIC(
        "Classic",
        "The old Windows kind: a sunken well filling with square blocks, and a raised slab for a handle.",
    ),
    LUNA(
        "Luna",
        "Windows XP's: green blocks filling a rounded white well, and its pointed handle.",
    ),
    /** A desktop music player's slider: a thin groove, the accent up to where the song is, and a small round handle. */
    SLIDER(
        "Slider",
        "A thin groove that fills with the accent as the song plays, and a small round handle to drag.",
    ),
    GRADIENT(
        "Gradient",
        "A bar that fades in from the page to the accent, brightest where the song is.",
    ),
    DOTTED(
        "Dotted",
        "A line of small dots, and a solid line for what has played.",
    ),
    THICK(
        "Thick",
        "A tall bar with the corners of a pill and a notch to hold it by.",
    ),
    CASSETTE(
        "Cassette",
        "Two reels of tape: one winds down as the song plays and the other fills.",
    ),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
    private val descriptionInEnglish = description
    val description: String get() = t(descriptionInEnglish)

    /** Whether this one is drawn rather than handed to Material's own slider. */
    val isDrawn: Boolean get() = this != MATERIAL
}

/**
 * The numbers the drawn seek bars are made of, so both players draw the same bar.
 *
 * In density-independent pixels throughout, and deliberately not colours: the colours are whatever the
 * theme and the accent are, which is what lets a wave look right on Gruvbox and on Latte.
 */
object SeekBar {
    /** Thickness of the hairline track, and of the wave's stroke. */
    const val LINE_DP = 3

    /** The head of a minimal or wave bar. */
    const val DOT_RADIUS_DP = 6

    /** How tall the wave stands off the centre line, peak to centre. */
    const val WAVE_AMPLITUDE_DP = 4

    /** One full crest-and-trough, along the bar. */
    const val WAVE_LENGTH_DP = 20

    /** Seconds for the wave to travel one whole wavelength. Slow: it is a seek bar, not a screensaver. */
    const val WAVE_SECONDS_PER_CYCLE = 1.6f

    /**
     * How wide one block and its gap are together. The *count* follows from the bar's width.
     *
     * The other way round -- a fixed number of blocks -- was the first attempt, and it makes the block
     * a different size on every screen: forty of them across a phone came out as a row of dots, and the
     * same forty across a desktop window are chunky bars. Fixing the pitch instead means a block is a
     * block everywhere, and a wider bar simply has more of them.
     */
    const val SEGMENT_PITCH_DP = 15

    /** The gap between those blocks, as a fraction of one block's width. */
    const val SEGMENT_GAP_RATIO = .28f

    /** Thickness of the capsule. Fat enough to be the bar rather than a line under the title. */
    const val CAPSULE_DP = 10

    /** The classic bar's sunken well, top to bottom, bevel included. */
    const val CLASSIC_WELL_DP = 14

    /** One of the square blocks that fill it, and the gap after each, as Windows 98's progress bar had them. */
    const val CLASSIC_BLOCK_DP = 8
    const val CLASSIC_BLOCK_GAP_DP = 2

    /** The raised slab that is the classic bar's handle. Taller than the well, as a trackbar's thumb was. */
    const val CLASSIC_THUMB_WIDTH_DP = 11
    const val CLASSIC_THUMB_HEIGHT_DP = 22

    /** The face of that slab: the grey every button and scroll box of the time was made of. */
    const val CLASSIC_FACE = 0xFFC0C0C0

    /** What an unplayed track is drawn at, against the writing colour. */
    const val TRACK_ALPHA = .22f

    /** One bar and the gap after it, and how wide the bar itself is within that. */
    const val BARS_PITCH_DP = 5
    const val BARS_WIDTH_DP = 3

    /** The tallest a bar stands. The rest are a fraction of it, and none less than [BARS_MIN_FRACTION]. */
    const val BARS_HEIGHT_DP = 22
    const val BARS_MIN_FRACTION = .18f

    /** One bead and the gap after it, a bead, and the larger one the song has reached. */
    const val BEAD_PITCH_DP = 10
    const val BEAD_RADIUS_DP = 2.5f
    const val BEAD_HEAD_RADIUS_DP = 5

    /** The neon line, how far its glow spreads either side, and the dashes of what is still to come. */
    const val NEON_LINE_DP = 2
    const val NEON_GLOW_DP = 8
    const val NEON_DASH_DP = 6
    const val NEON_DASH_GAP_DP = 5

    /** The ruler: a tick, the longer one on each minute, and the pointer riding above them. */
    const val RULER_TICK_DP = 6
    const val RULER_MAJOR_TICK_DP = 12
    const val RULER_POINTER_DP = 8

    /** XP's well, the blocks that fill it and the gap after each, and its pointed handle. */
    const val LUNA_WELL_DP = 14
    const val LUNA_BLOCK_DP = 6
    const val LUNA_BLOCK_GAP_DP = 2
    const val LUNA_THUMB_WIDTH_DP = 11
    const val LUNA_THUMB_HEIGHT_DP = 21

    /** The slider's groove, top to bottom, and the radius of its round handle. Thin and small, like a desktop's own. */
    const val SLIDER_GROOVE_DP = 4
    const val SLIDER_HANDLE_RADIUS_DP = 7

    /** The gradient's and the thick bar's heights, and the thick one's notch. */
    const val GRADIENT_DP = 6
    const val THICK_DP = 18
    const val THICK_NOTCH_DP = 3

    /** The dotted line: a dot and the gap after it, and the line over what has played. */
    const val DOTTED_PITCH_DP = 7
    const val DOTTED_RADIUS_DP = 1.5f
    const val DOTTED_LINE_DP = 3

    /** The cassette: the reels' largest and smallest, as radii, and the tape between them. */
    const val CASSETTE_REEL_DP = 11
    const val CASSETTE_HUB_DP = 4
    const val CASSETTE_TAPE_DP = 2

    /** How far the reel on one side is wound, as a radius between hub and full, for [share] of the tape on it. */
    fun reelRadius(share: Float): Float {
        // Tape is wound in layers, so the area grows with how much there is and the radius with its root.
        val hub = CASSETTE_HUB_DP * CASSETTE_HUB_DP
        val full = CASSETTE_REEL_DP * CASSETTE_REEL_DP
        return kotlin.math.sqrt(hub + (full - hub) * share.coerceIn(0f, 1f))
    }

    /** How many swells a song's bars rise and fall through from end to end, and how finely they are made. */
    private const val BARS_SECTIONS = 8
    private const val BARS_SAMPLES = 160

    /**
     * The heights of [count] bars for the song keyed [seed], each from [BARS_MIN_FRACTION] up to 1.
     *
     * Taken along the song rather than bar by bar, so a wider bar has more of them and the same shape: the
     * same song rises and falls in the same places on a phone, in a window and in a terminal. Slow swells
     * across its length, like the sections of a song, with quicker beats inside them softened against their
     * neighbours, so the row reads as music rather than as static. Made with FNV-1a and xorshift, which the
     * web player repeats in a few lines of its own.
     */
    fun barHeights(seed: String, count: Int): FloatArray {
        if (count <= 0) return FloatArray(0)
        var hash = 0x811C9DC5.toInt()
        seed.forEach { hash = (hash xor it.code) * 16777619 }
        var state = if (hash == 0) 0x9E3779B9.toInt() else hash
        fun next(): Float {
            state = state xor (state shl 13)
            state = state xor (state ushr 17)
            state = state xor (state shl 5)
            return (state ushr 8) / 16_777_216f
        }
        val sections = FloatArray(BARS_SECTIONS + 1) { .35f + .65f * next() }
        val raw = FloatArray(BARS_SAMPLES) { next() }
        val beats = FloatArray(BARS_SAMPLES) { i ->
            (raw[(i - 1).coerceAtLeast(0)] + 2 * raw[i] + raw[(i + 1).coerceAtMost(BARS_SAMPLES - 1)]) / 4
        }
        return FloatArray(count) { i ->
            val along = (i + .5f) / count
            val height = (sampled(sections, along) * (.45f + .55f * sampled(beats, along))).coerceIn(0f, 1f)
            BARS_MIN_FRACTION + (1 - BARS_MIN_FRACTION) * height
        }
    }

    /** [values] read at [along], from 0 to 1, between the two nearest. */
    private fun sampled(values: FloatArray, along: Float): Float {
        val at = along.coerceIn(0f, 1f) * (values.size - 1)
        val below = at.toInt().coerceAtMost(values.size - 2)
        return values[below] + (values[below + 1] - values[below]) * (at - below)
    }

    /** One of the ruler's ticks: how far along the song it is, from 0 to 1, and whether it marks a minute. */
    data class RulerTick(val fraction: Float, val major: Boolean)

    /** The spacings a ruler is allowed, in seconds, finest first. */
    private val RULER_STEPS = listOf(5, 10, 15, 30, 60, 120, 300, 600)

    /**
     * Where the ruler's ticks fall along a song [durationMs] long, no more than [maxTicks] of them: the finest
     * spacing that fits, from every five seconds up to every ten minutes. The long ones are the minutes, or
     * every five minutes once a tick is a minute or more apart, or every half hour on a set hours long. The
     * ends are left bare, since the times are written there. Nothing for a song with no length yet.
     */
    fun rulerTicks(durationMs: Long, maxTicks: Int): List<RulerTick> {
        if (durationMs <= 0 || maxTicks <= 0) return emptyList()
        val seconds = durationMs / 1000.0
        val step = RULER_STEPS.firstOrNull { seconds / it <= maxTicks } ?: return emptyList()
        val majorEvery = when {
            step < 60 -> 60
            step < 300 -> 300
            else -> 1800
        }
        return (step until seconds.toInt() step step).map { at ->
            RulerTick((at / seconds).toFloat(), major = at % majorEvery == 0)
        }
    }
}

@Serializable
data class NoctoriumPreferences(
    val profileName: String = "Noctorium Listener",
    val progressBarStyle: ProgressBarStyle = ProgressBarStyle.MINIMAL,
    val playerBarStyle: PlayerBarStyle = PlayerBarStyle.INLINE,
    val playerBarPosition: PlayerBarPosition = PlayerBarPosition.BOTTOM,
    /**
     * Whether a taskbar shows the clock in its tray: the Taskbar player bar's, and the ones the 98 and XP
     * themes draw. On unless switched off, as Windows had it, and switched off the way Windows let it be --
     * "Show the clock" -- for somebody whose own taskbar already says the time a few inches away.
     */
    val taskbarClock: Boolean = true,
    val accent: AccentPreset = AccentPreset.THEME,
    /** The colour [AccentPreset.CUSTOM] means, as opaque ARGB. Kept when another accent is chosen, for coming back to. */
    val customAccent: Long = 0xFFB47CFF,
    /** The typeface the interface is set in. */
    val font: FontChoice = FontChoice.DEFAULT,
    /** How the lyrics are set, on the now playing screen and wherever else they appear. */
    val lyrics: LyricsLook = LyricsLook(),
    /** The equaliser, applied by whichever player is playing. */
    val equalizer: EqualizerSettings = EqualizerSettings(),
    /** The parts of Home the listener put away. Empty is Home as it has always been. */
    @Serializable(with = HomePartSetSerializer::class)
    val hiddenHomeParts: Set<HomePart> = emptySet(),
    /**
     * The theme, and the colours for it when the theme is the listener's own.
     *
     * The theme took over from backgroundDepth, which chose between two blacks. A saved "Soft dark" is
     * carried across into the Dusk theme once, in [migrated]; the field itself stays so an older build
     * reading the same file still finds it.
     */
    val theme: ThemePreset = ThemePreset.NOCTORIUM_NIGHT,
    val customTheme: ThemeColours = ThemePreset.NOCTORIUM_NIGHT.colours!!,
    val backgroundDepth: BackgroundDepth = BackgroundDepth.AMOLED,
    /** Panels as solid colour, or as glass over a blurred wash of the cover. See [SurfaceStyle]. */
    val surfaceStyle: SurfaceStyle = SurfaceStyle.SOLID,
    /**
     * Material 3 Expressive: big rounded shapes, and on a phone from Android 12 the colours of the wallpaper. Off,
     * so the look is Noctorium's own until it is asked for; the Windows themes keep theirs either way.
     */
    val materialExpressive: Boolean = false,
    /**
     * The page behind the content, apart from the buttons: solid, or the cover's wash that glass bends. Null follows
     * [surfaceStyle], which is how everyone who chose glass before the two came apart keeps what they had.
     */
    val backgroundSurface: SurfaceStyle? = null,
    /** How round every corner is. Soft is what the players drew before this was a choice. */
    val cornerStyle: CornerStyle = CornerStyle.SOFT,
    /** Every text size at once, scaled. Separate from the system's own setting, which covers everything. */
    val textSize: TextSize = TextSize.DEFAULT,
    /** What Noctorium is written in: the computer's or phone's own language where Noctorium has it, unless one is chosen. */
    val language: app.noctorium.language.Language = app.noctorium.language.Language.SYSTEM,
    val cardSize: CardSize = CardSize.COMFORTABLE,
    val badgePolicy: BadgePolicy = BadgePolicy.AUTO,
    val hoverControls: HoverControls = HoverControls.ON_HOVER,
    val timeDisplay: TimeDisplay = TimeDisplay.TOTAL,
    val ambientBackdrop: Boolean = true,
    /**
     * Whether things move: screens easing in, pages sliding, a track's name giving way to the next one.
     *
     * On by default, and one switch for all of it on both players. Off is for anybody who finds motion
     * distracting or worse, and it means off -- every change happens at once, as it did before there was any.
     */
    val animations: Boolean = true,
    /**
     * Whether a YouTube video jumps past the parts SponsorBlock's contributors have marked as not the
     * music: the intro, the outro, the sponsor read, the minute of talking before the song. YouTube Music
     * tracks have none of these and are never touched.
     */
    val skipNonMusic: Boolean = true,
    /**
     * Songs and their audio are found by the Noctorium engine rather than the original one: yt-dlp on a computer,
     * NewPipe on a phone. Off until chosen, and what it cannot find the original still does. See
     * [app.noctorium.playback.EngineChoice].
     */
    val noctoriumEngine: Boolean = false,
    /**
     * Songs play on Noctorium's own player rather than the standard one (mpv on a computer, Media3 on a phone). Off
     * until chosen; what it cannot play yet the standard one still does. See [app.noctorium.playback.ChosenPlaybackEngine].
     */
    val noctoriumPlayer: Boolean = false,
    /**
     * Each song kept on the device once it has played whole, so playing it again starts at once and works with no
     * network. On by default, as asked for; [songCacheMb] is the most it takes before the songs played longest
     * ago make room. See [app.noctorium.playback.SongCache].
     */
    val songCache: Boolean = true,
    val songCacheMb: Long = app.noctorium.playback.SongCache.DEFAULT_MB,
    /** The next song in the queue saved into the song cache while this one plays, so skipping to it is instant. Off by default. */
    val loadNextAhead: Boolean = false,
    /** Every song brought to the same loudness, from its second play on (the first measures it). Off by default. See [app.noctorium.playback.SongLevels]. */
    val sameLoudness: Boolean = false,
    val startPage: StartPage = StartPage.HOME,
    val settingsButton: SettingsButton = SettingsButton.HOME,
    /**
     * The lyrics source to read first, whenever it has an answer for the song.
     *
     * Set by picking a source, in Settings or right on the lyrics themselves; every source is still asked,
     * and a song this one has nothing for opens on the best of the others. Null means always the best.
     */
    val lyricsProvider: LyricsProviderId? = null,
    /**
     * The small note above lyrics found by a close match -- a song uploaded under somebody else's name -- that
     * they may not be the song's. Off hides the note; the close match is still looked for and shown.
     */
    val lyricsCloseMatchWarning: Boolean = true,
    /**
     * The listener's own picture behind the Shadow theme: where this device keeps its copy of it, blank for none.
     * On this device only, never anywhere else.
     */
    val shadowPicture: String = "",
    /** Where Noctorium playlists are kept, so every Noctorium the listener uses has them. */
    val playlistCloud: app.noctorium.playlists.PlaylistCloudPreferences = app.noctorium.playlists.PlaylistCloudPreferences(),
    /**
     * How long the sleep timer ran last time, in minutes.
     *
     * Remembered rather than configured: the picker on either player is where it is chosen, and this
     * is only so the same length is one tap away next time. Shared by both players, which is why it is
     * not under [phone] any more.
     */
    val sleepTimerMinutes: Int = 30,
    /** Where saved music is written. Blank means the desktop, which is where it can be seen. */
    val exportFolder: String = "",
    val youtubeCookies: CookieSource = CookieSource(),
    val soundCloudCookies: CookieSource = CookieSource(),
    /** Which YouTube channel to act as. Blank means the account's default channel. */
    val youtubePageId: String = "",
    /** Name of that channel, shown in Settings so the choice is legible. */
    val youtubeChannelName: String = "",
    /**
     * Which Google account in the session the channel belongs to: `authuser`. Zero, the first, unless the
     * listener chose a channel of another account signed in to the same browser.
     */
    val youtubeAuthUser: Int = 0,
    /** That channel's picture, shown beside its name. */
    val youtubeChannelPhoto: String = "",
    /**
     * Whether what is played here is added to the YouTube Music history of the account, as it would be
     * played on YouTube Music itself, so the service's own recommendations follow it.
     */
    val youtubeHistory: Boolean = true,
    /**
     * What the browser that signed in called itself. Every signed-in request is sent the same way, so the
     * session is not seen coming from one browser at sign-in and another straight afterwards -- a phone
     * signing in as Chrome on Android and then asking as Chrome on Windows looks, to Google, like a session
     * that has turned up on a second device. Blank for sessions saved before this was kept.
     */
    val youtubeUserAgent: String = "",
    /** Profile name from soundcloud.com/<name>; SoundCloud addresses a listener's own playlists by it. */
    val soundCloudUsername: String = "",
    /**
     * Client id of a Spotify app the listener registered themselves, to sign in through.
     *
     * It is an identifier rather than a secret — the flow Noctorium uses is the one built for programs that
     * cannot keep one — so unlike a token it lives in the settings file instead of the credential store.
     * Blank means there is none to sign in through (see SpotifyApplication).
     */
    val spotifyClientId: String = "",
    /** Name of the connected Spotify account, kept only so Settings can say whose library is showing. */
    val spotifyAccountName: String = "",
    /**
     * Where Spotify songs are played: matched to the same recording on YouTube Music, or on Spotify itself.
     *
     * On Spotify needs the Premium sign-in ([spotifyCanPlay]); without it, this is ignored and songs are
     * matched as they always were.
     */
    val spotifyPlayback: SpotifyPlayback = SpotifyPlayback.MATCHED,
    /** The Spotify sign-in was the Premium one, which lets Noctorium tell the account's Spotify app what to play. */
    val spotifyCanPlay: Boolean = false,
    /** The Spotify device to play on, by Spotify's id. Blank for whichever one Spotify has active. */
    val spotifyDevice: String = "",
    /**
     * Public Spotify playlists the library follows without a sign-in, by Spotify id, in the order they were added.
     *
     * Ids and nothing else: each is read afresh from its public page every time the library is, and the last good
     * copy of each lives in a file of its own beside the settings (see app.noctorium.spotify.SpotifyPublicCopies).
     * Empty for a settings file from before there were any, which therefore reads as it always did.
     */
    val spotifyPublicPlaylists: List<String> = emptyList(),

    /**
     * The number of the listener's Deezer profile, `deezer.com/profile/<number>`, whose public playlists, loved
     * tracks and albums the library shows. Blank for none.
     *
     * A number rather than a sign-in, as Bandcamp's is a name: Deezer shows a public profile to anybody, and lets
     * no new application sign anybody in.
     */
    val deezerProfileId: String = "",
    /** That profile's name, as Deezer gave it when the number was checked, so Settings can say whose it is. */
    val deezerProfileName: String = "",
    /**
     * The Tidal account signed in: its id, which its collection is read by, and a name for Settings to show. Both
     * blank when nobody is; the sign-in itself lives in the credential store, never here, and so does the client id
     * and secret of a Tidal app of the listener's own.
     */
    val tidalUserId: String = "",
    val tidalAccountName: String = "",
    /** The country Tidal said the account is in, which its catalogue is read in. Blank until somebody signs in. */
    val tidalCountry: String = "",
    /**
     * Whether somebody is signed in to Apple Music, kept exactly as long as the sign-in is: the listener's token
     * itself lives in the credential store, never here, and so does a developer token of their own.
     */
    val appleMusicSignedIn: Boolean = false,
    /**
     * The storefront -- `us`, `gb` -- of the account signed in to Apple Music, which the catalogue is read in. Blank
     * until somebody signs in, and then this device's country is used, or the United States'.
     */
    val appleMusicStorefront: String = "",
    /** How fast to play, 1 being as recorded; between [app.noctorium.playback.MIN_SPEED] and MAX_SPEED. */
    val playbackSpeed: Float = 1f,
    /**
     * How many seconds one song fades into the next, 0 for none (the default), up to [Crossfade.MAX_SECONDS].
     * Only where the player can overlap two songs ([app.noctorium.playback.PlaybackEngine.crossfades]), and never
     * inside an album, where the gaps between tracks are part of the record.
     */
    val crossfadeSeconds: Int = 0,
    /**
     * The volume booster's level, as a percentage of the amplitude: 100 is off, 1000 the most there is. See
     * [app.noctorium.playback.VolumeBoost]. Kept, so a restart comes back as loud as it was left -- which is
     * why the booster says so on the volume button whenever it is on.
     */
    val volumeBoostPercent: Int = app.noctorium.playback.VolumeBoost.OFF_PERCENT,
    /** The last level above 100% that was used, for the boost button to go back to: 200% until there is one. */
    val lastVolumeBoostPercent: Int = app.noctorium.playback.VolumeBoost.FIRST_PERCENT,
    /** How the volume is shown and changed, where a player has a volume of its own. */
    val volumeLook: VolumeLook = VolumeLook(),
    /** What the visualiser draws, where there is one on screen. Shared by every player, like the equaliser. */
    val visualiser: VisualiserStyle = VisualiserStyle.BARS,
    /** Where Now playing shows it: see [VisualiserPlace]. */
    val visualiserPlace: VisualiserPlace = VisualiserPlace.BUTTON,
    /** The columns of the queue's table in the Playlist layout, in their order. Read through [QueueColumn.normalised]. */
    @Serializable(with = QueueColumnListSerializer::class)
    val queueColumns: List<QueueColumn> = QueueColumn.DEFAULT,
    /**
     * The status bar along the foot of the Playlist layout: what is playing -- "Opus, stereo, 48 kHz, 128 kbit/s" --
     * on the left, and how far into the whole queue on the right. On, as it is part of the look.
     */
    val statusBar: Boolean = true,
    /** The icons the player's buttons are drawn with. Standard is each player's own, as they have always been. */
    val iconSet: IconSet = IconSet.STANDARD,
    /**
     * How a service badge is drawn: the service's own mark, or the letters, YTM or SC, it had before there were
     * marks. Marks unless the listener goes back to the letters; a file from before this opens with marks.
     */
    val serviceBadgeStyle: ServiceBadgeStyle = ServiceBadgeStyle.MARKS,
    /** Noctorium's own icon: the new drawing unless the listener goes back to the classic one. */
    val appIconStyle: AppIconStyle = AppIconStyle.NEW,
    /** When each playlist was last played from, by [app.noctorium.core.libraryKey]: the Library puts the latest first. */
    val playlistPlayedAt: Map<String, Long> = emptyMap(),
    /** The playlists pinned to the top of the Library, by [app.noctorium.core.libraryKey], in the order they were pinned. */
    val pinnedPlaylists: List<String> = emptyList(),
    /** When the queue runs out, carry on with songs like the last one rather than stopping. */
    val autoplay: Boolean = true,
    /** Where autoplay's songs come from: the service of the song that ended the queue, or always YouTube Music. */
    val autoplayFrom: AutoplaySource = AutoplaySource.SAME_SERVICE,
    /** Autoplay leaves out songs played lately, so the same few do not come round again. */
    val autoplayAvoidRecent: Boolean = true,
    /** How much of a radio started from a song, an artist or a mood is the listener's own songs, out of a hundred. 0, all new, is the default. */
    val radioFamiliarPercent: Int = 0,
    /** The queue is kept when Noctorium closes, and picked up where it was left. */
    val keepQueue: Boolean = true,
    /**
     * What is played here is added to the history on the profile page: see [app.noctorium.history.PlayHistory].
     * Off adds nothing more and keeps what is there. Only the choice is in this file; the history has a file of its
     * own and never leaves the device.
     */
    val keepHistory: Boolean = true,
    /**
     * What playing a song from Home or from a search does: start a radio from it -- autoplay's songs after it -- or
     * play on through the rest of its shelf or results, which is what it always did before. Named for Home, where it
     * began. See [app.noctorium.core.AppState.playFromHome] and [app.noctorium.core.AppState.playFromSearch].
     */
    val homePlay: HomePlay = HomePlay.AUTOPLAY,
    /** How Home is laid out: see [HomeLayout]. */
    val homeLayout: HomeLayout = HomeLayout.CLASSIC,
    /** Two themes, one for the day and one for the night, and which of them when. */
    val dayAndNight: DayAndNight = DayAndNight(),
    /** The listener's own themes, kept by name. The one being edited is [customTheme]. */
    val savedThemes: List<SavedTheme> = emptyList(),
    /** The listener's own picture behind the pages. This device's alone. */
    val pageBackdrop: PageBackdrop = PageBackdrop(),
    /** Something moving behind the pages: see [PageMotion] and [pageMotionNow]. */
    val pageMotion: PageMotion = PageMotion.NONE,
    /** The moving background swells a little with the music, where the player can hear it. */
    val motionWithBeat: Boolean = false,
    /** How close together rows and cards sit. */
    val density: LayoutDensity = LayoutDensity.COMFORTABLE,
    /** The queue's rows with their covers, as they have always had them. */
    val queueCovers: Boolean = true,
    /** Themes that come by themselves at the time of year: see [Season]. */
    val seasons: Boolean = false,
    /** The season whose theme was put on, and the theme it took the place of, to put back when it is over. */
    val seasonApplied: String? = null,
    val themeBeforeSeason: ThemePreset? = null,
    val miniPlayerSkin: MiniPlayerSkin = MiniPlayerSkin.STANDARD,
    val sidebar: SidebarLook = SidebarLook(),
    val uiSounds: UiSoundsLook = UiSoundsLook(),
    val likeIcon: LikeIcon = LikeIcon.HEART,
    val buttonShape: ButtonShape = ButtonShape.ROUND,
    /** The player's buttons in the listener's order; empty is as each bar has them. See [inOrder]. */
    @Serializable(with = PlayerButtonListSerializer::class)
    val playerButtonOrder: List<PlayerButton> = emptyList(),
    /** The player bar the listener built in its editor; off until turned on. See [CustomPlayerBar]. */
    val customPlayerBar: CustomPlayerBar = CustomPlayerBar(),
    /** Now playing as the listener built it in its editor; off until turned on. See [CustomNowPlaying]. */
    val customNowPlaying: CustomNowPlaying = CustomNowPlaying(),
    /** Whole looks the listener kept, and how things were before the last one was put on, for Undo. */
    val savedLooks: List<WholeLook> = emptyList(),
    val lookBefore: WholeLook? = null,
    val themeBefore: ThemeMode = ThemeMode.ONE,
    /**
     * Whether the first-time setup has been finished or skipped. True unless said otherwise, so that a settings file
     * from before there was a setup -- somebody who has used Noctorium for months -- reads as done and never shows
     * it after an update. Only a first start, with no settings file at all, begins with it false: see
     * [SettingsRepository.load]. Being false, it is then written down, and stays until the setup is finished or
     * skipped, however often Noctorium is closed in between.
     */
    val setupDone: Boolean = true,
    /** Where the setup was left, and which way through: closed halfway, it opens there again. */
    val setupStep: SetupStep = SetupStep.WELCOME,
    val setupQuick: Boolean = true,
    /** The artists and moods the listener likes: see [Taste]. */
    val taste: Taste = Taste(),
    /** The artists followed in Noctorium, whatever their service, whose new releases Home shows. */
    @Serializable(with = app.noctorium.social.FollowedArtistsSerializer::class)
    val followedArtists: List<app.noctorium.social.FollowedArtist> = emptyList(),
    /** Whether a new release by one of them is said in a notification too. */
    val announceReleases: Boolean = false,
    /** A playlist of songs not heard before, made again each Monday: see [app.noctorium.radio.Discovery]. */
    val discoverWeekly: Boolean = false,
    /** The week "Discover weekly" was last made for, as [app.noctorium.radio.Discovery.week] gives it. */
    val discoverWeek: String? = null,
    /**
     * The services that answer a Hybrid search. Each still has to be signed in where it needs that. Read a service
     * at a time, so one from a later version is left out rather than costing every setting in the file.
     */
    @Serializable(with = ProviderTypeSetSerializer::class)
    val hybridSearch: Set<app.noctorium.domain.ProviderType> = DEFAULT_HYBRID_SEARCH,
    /**
     * Whether a link pasted into the search box plays at once, as it does on the Link page, instead of being searched
     * for. On unless switched off: nobody pastes a link to search for its words.
     */
    val playLinksFromSearch: Boolean = true,
    /** The search mode last chosen, by name, so search opens where it was left. */
    val searchMode: String = "HYBRID",
    /** Seconds over which a sleep timer lowers the volume before it pauses. Zero stops it at once. */
    val sleepFadeSeconds: Int = 0,
    /**
     * The name in the listener's Bandcamp address, `bandcamp.com/<name>`, whose collection the library shows.
     *
     * A name rather than a sign-in: Bandcamp shows a fan's collection to anybody, so this is all it takes.
     */
    val bandcampUsername: String = "",
    /** Bandcamp's genres Home has a row for, in this order. */
    val bandcampGenres: List<app.noctorium.bandcamp.BandcampGenre> = app.noctorium.bandcamp.BandcampGenre.DEFAULT_HOME,
    /**
     * Choices that only mean something on a phone.
     *
     * Kept in the same file rather than a second one, because the settings file is per-device anyway and
     * a desktop reading these simply ignores them. Grouped so it stays obvious which is which.
     */
    val phone: PhonePreferences = PhonePreferences(),
    /** The same, for a desktop: choices about a window a phone has not got. */
    val desktop: DesktopPreferences = DesktopPreferences(),
    /** Noctorium Connect: this device on the local network. */
    val connect: ConnectPreferences = ConnectPreferences(),
    val updates: UpdatePreferences = UpdatePreferences(),
    val discord: DiscordPresenceSettings = DiscordPresenceSettings(),
    /**
     * The stream widgets: what Noctorium is playing, as pages a streaming program lays over a stream. Off unless
     * switched on, and missing from every file written before there were any, which therefore reads as off.
     */
    val streamWidgets: StreamWidgetPreferences = StreamWidgetPreferences(),
    /**
     * The remote control: a page and an API at http://localhost:6932 that drive this Noctorium from a browser or a
     * script. Off unless switched on, and missing from every file written before there was one.
     */
    val remoteControl: app.noctorium.remote.RemoteControlPreferences = app.noctorium.remote.RemoteControlPreferences(),
    /** Replaced by [discord]; read once so settings written by older builds keep their choice. */
    val discordPresenceEnabled: Boolean = false,
    val lastFmUsername: String = "",
    val listenBrainzUsername: String = "",
    /** Who Libre.fm said is signed in, as [lastFmUsername] is for Last.fm; the sign-in itself is in the credential store. */
    val libreFmUsername: String = "",
    /** Keeps [TravellingSettings] the same on every device signed in to the Noctorium account. */
    val settingsSync: Boolean = false,
    /** Whether that was offered since signing in, so it is asked once. */
    val settingsSyncAsked: Boolean = false,
    /** Under a lyric in another script, the same line in Latin letters. */
    val lyricsInLatin: Boolean = false,
    /** Replaced by [youtubeCookies]; only read once so settings written by older builds keep working. */
    val youtubeBrowser: BrowserSession? = null,
    /** Replaced by [soundCloudCookies]; only read once so settings written by older builds keep working. */
    val soundCloudBrowser: BrowserSession? = null,
) {
    internal fun migrated(): NoctoriumPreferences = copy(
        discord = if (!discord.enabled && discordPresenceEnabled) discord.copy(enabled = true) else discord,
        youtubeCookies = (
            youtubeCookies.takeIf { it.isConfigured }
                ?: youtubeBrowser?.let { CookieSource.ofBrowser(it) }
                ?: youtubeCookies
            ).rehomed(),
        soundCloudCookies = (
            soundCloudCookies.takeIf { it.isConfigured }
                ?: soundCloudBrowser?.let { CookieSource.ofBrowser(it) }
                ?: soundCloudCookies
            ).rehomed(),
        youtubeBrowser = null,
        soundCloudBrowser = null,
        // Cleared once its choice has been carried across, like the browser fields above. Leaving it set
        // is what let it be mistaken for the live setting and reported back as Disabled.
        discordPresenceEnabled = false,
        // The phone-only length moves up to be shared with the desktop. Only carried across when it
        // was actually changed, so a default never overwrites a choice made since.
        sleepTimerMinutes = if (sleepTimerMinutes == 30 && phone.sleepTimerMinutes != 30) phone.sleepTimerMinutes else sleepTimerMinutes,
        // "Soft dark" was the one alternative to pure black before there were themes; it is the Dusk
        // theme now. Carried across once, and the old field put back to its default so it cannot carry
        // again after the listener has chosen something else.
        theme = if (theme == ThemePreset.NOCTORIUM_NIGHT && backgroundDepth == BackgroundDepth.DARK) ThemePreset.NOCTORIUM_DUSK else theme,
        backgroundDepth = BackgroundDepth.AMOLED,
    )

    /** Follows a saved cookie jar into the folder's new name, so a rename does not read as a sign-out. */
    private fun CookieSource.rehomed(): CookieSource =
        if (cookieFile.isBlank()) this else copy(cookieFile = AppDirectories.rebase(cookieFile))
}


/**
 * How this device presents itself to the listener other devices.
 *
 * The id is generated once and then kept for the life of the installation, because it is what a device
 * is recognised as across restarts and across a changed name. The name is what a person actually picks
 * from a list, and is left blank to mean whatever the platform calls this machine.
 */
@Serializable
data class ConnectPreferences(
    val enabled: Boolean = true,
    val deviceId: String = "",
    val deviceName: String = "",
)

/**
 * Whether Noctorium looks for a new version of itself.
 *
 * On by default, and a single quiet request to GitHub at launch. Off is a real choice: somebody on a
 * metered connection, or who would simply rather nothing reached out on its own, should be able to say
 * so and have it mean it -- nothing else in the application checks.
 */
@Serializable
data class UpdatePreferences(
    val checkOnLaunch: Boolean = true,
    /**
     * The version somebody said "not now" to, so the offer is not made about it again.
     *
     * Saved rather than held for the session, because the check runs at every launch and an offer that
     * comes back every launch after being declined is not an offer, it is nagging. Empty until
     * something has been turned down. The next version asks once, as this one did.
     */
    val dismissedVersion: String = "",
)

/**
 * How the phone's now playing screen is arranged, chosen apart from the desktop's: a tall screen held in one
 * hand and a wide window want different things, as the player bars found first.
 */
@Serializable
enum class PhoneNowPlayingLayout(displayName: String, description: String) {
    /**
     * The default. Kept under the old default's stored name, so everyone on the old default moves to this one with the
     * update; the old one is [OLD_CLASSIC], still there for anyone who wants it back.
     */
    CLASSIC(
        "Noctorium",
        "The cover, the track and the controls, with the speed, sleep timer and lyrics up top and the queue a swipe up.",
    ),
    OLD_CLASSIC(
        "Old default",
        "The cover, then the track, the seek bar and the controls, as it was before 0.42.",
    ),
    FULL_COVER(
        "Full cover",
        "The cover fills the screen behind everything, with the track and the controls over its foot.",
    ),
    RECORD(
        "Record",
        "The cover set into a record that turns while the music plays.",
    ),
    COVER_FLOW(
        "Cover flow",
        "The queue's covers in a row with the one playing in the middle, to swipe through.",
    ),
    SING_ALONG(
        "Sing along",
        "The lyrics fill the screen, with a small cover and the controls beneath them.",
    ),
    BIG_TYPE(
        "Big type",
        "No cover: the title and the artist set large, like a poster.",
    ),
    /** The Playlist layout for a phone: a small cover and the track over the queue as a table, and a visualiser. */
    PLAYLIST(
        "Playlist",
        "A small cover and the title over the queue as a list with columns, and a visualiser beside the title.",
    ),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
    private val descriptionInEnglish = description
    val description: String get() = t(descriptionInEnglish)
}

/** How a song's menu opens on the phone. A new setting, so everyone gets the sheet with the update. */
@Serializable
enum class TrackMenuStyle(displayName: String, description: String) {
    SHEET("Sheet", "Up from the bottom, with the song at the top and its main actions as big buttons."),
    MENU("Old menu", "A small drop-down list beside the button, as before 0.42."),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
    private val descriptionInEnglish = description
    val description: String get() = t(descriptionInEnglish)
}

/** The shape of the cover on the now playing screen. */
@Serializable
enum class ArtworkShape(displayName: String, val cornerPercent: Int) {
    ROUNDED("Rounded", 6),
    SQUARE("Square", 0),
    CIRCLE("Circle", 50),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
}

/**
 * Settings a desktop has no use for.
 *
 * Every one is about something a phone has and a window does not: a touch screen, a battery, a metered
 * connection, a screen that turns itself off.
 */
@Serializable
data class PhonePreferences(
    val artworkShape: ArtworkShape = ArtworkShape.ROUNDED,
    /** Whether the tabs along the bottom are captioned, or icons alone. */
    val navigationLabels: Boolean = true,
    /**
     * Holds the screen awake while something is playing.
     *
     * Off by default. It is genuinely wanted while a phone sits on a desk showing lyrics, and it is a
     * straightforward way to flatten a battery the rest of the time.
     */
    val keepScreenOn: Boolean = false,
    /**
     * Refuses downloads on mobile data.
     *
     * On by default: a full album over a metered connection costs real money, and the only thing worse
     * than a download that will not start is one that will not stop.
     */
    val downloadOnWifiOnly: Boolean = true,
    /** Lower-quality audio to use less data: never, only on a metered connection, or always. */
    val dataSaver: DataSaver = DataSaver.OFF,
    /** A short tick under the finger when a control does something. */
    val haptics: Boolean = true,
    /** Swiping the player bar sideways moves through the queue. */
    val swipeToChangeTrack: Boolean = true,
    /** Buttons left off the phone's player, the bar and the full screen both. */
    @Serializable(with = PlayerButtonSetSerializer::class)
    val hiddenPlayerButtons: Set<PlayerButton> = emptySet(),
    /** Opt-in buttons the listener asked for ([PlayerButton.optIn]); every other button is shown unless hidden. */
    @Serializable(with = PlayerButtonSetSerializer::class)
    val shownPlayerButtons: Set<PlayerButton> = emptySet(),
    /** Tabs left off the bar along the bottom. Home and Settings are always reachable whatever is here. */
    val hiddenDestinations: Set<Destination> = emptySet(),
    /** How the player bar above the tabs is laid out. */
    val playerBarStyle: PhonePlayerBarStyle = PhonePlayerBarStyle.CLASSIC,
    /** How the now playing screen is arranged. */
    val nowPlayingLayout: PhoneNowPlayingLayout = PhoneNowPlayingLayout.CLASSIC,
    /** How a song's menu opens: the sheet up from the bottom, or the old drop-down. */
    val trackMenuStyle: TrackMenuStyle = TrackMenuStyle.SHEET,
    /**
     * How far a double tap on the cover jumps, in seconds.
     *
     * A phone has no arrow keys, and the seek bar is a poor way to move ten seconds on a screen where
     * the whole track is three hundred pixels wide.
     */
    val seekStepSeconds: Int = 10,
    /**
     * Playback rate.
     *
     * Worth having because a phone is where long uploads and sets get listened to, and kept out of the
     * desktop settings until mpv is taught the same thing.
     */
    val playbackSpeed: Float = 1f,
    /** Drops the silence out of gaps and long intros. */
    val skipSilence: Boolean = false,
    /** Superseded by [NoctoriumPreferences.sleepTimerMinutes]; read once so an old choice is kept. */
    val sleepTimerMinutes: Int = 30,
    /**
     * Whether the listener has been asked, once, to let Noctorium run in the background.
     *
     * Asked the first time something plays on a phone that could stop it at the lock screen, and not again:
     * the choice is theirs, and Settings keeps the way to change it.
     */
    val askedAboutBackground: Boolean = false,
    /**
     * Keeps Noctorium running in the background, with a quiet notification, and brings it back when the phone stops
     * it anyway: after a restart, and after its power manager closes it, picking up a song that was playing.
     *
     * Off by default. Most phones leave a music app alone; this is for the ones whose power managers do not, and a
     * notification that is always there is not something to hand everybody else.
     */
    val keepAlive: Boolean = false,
)

/**
 * Settings a phone has no use for.
 *
 * Whether Noctorium starts when the computer does is not among them: that lives with the operating system,
 * which is where the listener can also switch it off, so it is read from there rather than remembered here
 * and left to disagree.
 */
@Serializable
data class DesktopPreferences(
    /**
     * Closing the window leaves Noctorium playing in the system tray instead of quitting it.
     *
     * Off by default, because the close button has always quit and somebody who never asked for a tray
     * should not find the music still going after they closed the window.
     */
    val closeToTray: Boolean = false,
    /** The one-time note from the tray that Noctorium is still running, so it is said once and not nagged. */
    val trayHintShown: Boolean = false,
    /** Where the mini player was last left on the screen, its top-left corner; null until it has been moved. */
    val miniPlayerX: Int? = null,
    val miniPlayerY: Int? = null,
    /** How the now playing screen is laid out and dressed. */
    val nowPlaying: NowPlayingPreferences = NowPlayingPreferences(),
    /** Buttons left off the player bar. */
    @Serializable(with = PlayerButtonSetSerializer::class)
    val hiddenPlayerButtons: Set<PlayerButton> = emptySet(),
    /** Opt-in buttons the listener asked for ([PlayerButton.optIn]); every other button is shown unless hidden. */
    @Serializable(with = PlayerButtonSetSerializer::class)
    val shownPlayerButtons: Set<PlayerButton> = emptySet(),
    /** Items left off the sidebar. Home and Settings are always there whatever is here. */
    val hiddenDestinations: Set<Destination> = emptySet(),
    /** The library's playlists listed in the sidebar too, scrolling under its pages. Off unless asked for. */
    val sidebarPlaylists: Boolean = false,
    /** A note from the tray, or the system's notifications, each time a new track starts. Off unless asked for. */
    val announceTracks: Boolean = false,
    /** On Linux, the title bar the desktop puts on windows, rather than Noctorium's own. */
    val systemTitleBar: Boolean = false,
    /** The listener's keyboard shortcuts: the in-app ones changed, and the global ones. See [ShortcutPreferences]. */
    val shortcuts: ShortcutPreferences = ShortcutPreferences(),
)

/**
 * The desktop's now playing screen, arranged the listener's way.
 *
 * Everything here is about where things sit and how they look; nothing changes what plays. The defaults are
 * the screen as it was before any of it was a choice, so an older settings file opens on the same screen.
 */
@Serializable
data class NowPlayingPreferences(
    val layout: NowPlayingLayout = NowPlayingLayout.SIDE_BY_SIDE,
    /** How much of the window the queue and lyrics panel takes, in the layouts that put it at the side. */
    val panelWidth: NowPlayingPanelWidth = NowPlayingPanelWidth.NORMAL,
    /** Which of the panel's tabs is showing when the screen opens. */
    val openOn: NowPlayingTab = NowPlayingTab.UP_NEXT,
    val cover: CoverStyle = CoverStyle.ROUNDED,
    val coverSize: CoverSize = CoverSize.STANDARD,
    /**
     * What is behind it all. Read through [nowPlayingBackdrop] rather than directly: whether there is a
     * backdrop at all is still [NoctoriumPreferences.ambientBackdrop], which the phone shares.
     */
    val backdrop: NowPlayingBackdrop = NowPlayingBackdrop.WASH,
    /** The line being sung, under the cover. Off shows the album there instead. */
    val lyricLine: Boolean = true,
    /** The button to follow the artist, under their name. */
    val followButton: Boolean = true,
    /** The panel tucked away, from the button on the screen itself, so the record has the room. */
    val panelHidden: Boolean = false,
)

/** Where the cover, the controls and the panel go on the now playing screen. */
@Serializable
enum class NowPlayingLayout(displayName: String, description: String, val hasPanel: Boolean) {
    SIDE_BY_SIDE(
        "Side by side",
        "The track, the controls and the cover on the left, with the queue and lyrics beside them.",
        hasPanel = true,
    ),
    PANEL_LEFT(
        "Panel left",
        "The same, turned round: the queue and lyrics on the left and the record on the right.",
        hasPanel = true,
    ),
    STAGE(
        "Centre stage",
        "A large cover in the middle of the screen with the track and controls beside it, and nothing else.",
        hasPanel = false,
    ),
    FOCUS(
        "Focus",
        "The cover, the track and the controls stacked down the middle, like a record on a shelf.",
        hasPanel = false,
    ),
    BANNER(
        "Banner",
        "The track in one band across the top, and the queue and lyrics the full width beneath it.",
        hasPanel = true,
    ),
    SING_ALONG(
        "Sing along",
        "The lyrics large across most of the screen, with the cover and controls in a column beside them.",
        hasPanel = true,
    ),
    IMMERSIVE(
        "Full cover",
        "The cover fills the screen, and the track and the controls sit over its foot.",
        hasPanel = false,
    ),
    SPLIT(
        "Split",
        "The cover fills the left half from top to bottom, and the track, the controls and the panel share the right.",
        hasPanel = true,
    ),
    COVER_FLOW(
        "Cover flow",
        "The queue as a row of covers turned towards the one playing, with the track and the controls beneath.",
        hasPanel = false,
    ),
    TURNTABLE(
        "Turntable",
        "The record on a turntable whose arm crosses it as the song plays, with the queue and lyrics beside it.",
        hasPanel = true,
    ),
    POSTER(
        "Big type",
        "No cover: the title and the artist set large, like a poster, with the controls under them.",
        hasPanel = false,
    ),
    /**
     * A desktop music player's window: the cover in a panel of its own on the left, the queue as a table with
     * columns ([QueueColumn]) in tabs, an info bar with the cover, the title set large and a visualiser, and a
     * status bar ([NoctoriumPreferences.statusBar]). No panel in the sense of [hasPanel]: the queue's table is
     * the screen itself rather than a panel beside the record, so there is nothing to put away or to widen.
     */
    PLAYLIST(
        "Playlist",
        "The cover in a panel on the left, the queue as a table with columns, and an info bar with the title large and a visualiser.",
        hasPanel = false,
    ),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
    private val descriptionInEnglish = description
    val description: String get() = t(descriptionInEnglish)
}

/** Width of the panel beside the record. */
@Serializable
enum class NowPlayingPanelWidth(displayName: String, val widthDp: Int) {
    NARROW("Narrow", 360),
    NORMAL("Normal", 430),
    WIDE("Wide", 520),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
}

/** The panel's tabs. */
@Serializable
enum class NowPlayingTab(displayName: String) {
    UP_NEXT("Up next"),
    LYRICS("Lyrics"),
    RELATED("Related"),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
}

/** How the cover is drawn on the now playing screen. */
@Serializable
enum class CoverStyle(displayName: String, description: String) {
    ROUNDED("Rounded", "Softened corners and a shadow, as it has always been."),
    SQUARE("Square", "Sharp corners, the way the sleeve was printed."),
    CIRCLE("Circle", "Cut round, like a badge."),
    RECORD("Record", "Set into a vinyl disc that turns while the music plays."),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
    private val descriptionInEnglish = description
    val description: String get() = t(descriptionInEnglish)
}

/** How large the cover is drawn, against what the layout would give it. */
@Serializable
enum class CoverSize(displayName: String, val scale: Float) {
    SMALLER("Smaller", .8f),
    STANDARD("Standard", 1f),
    LARGER("Larger", 1.18f),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
}

/** What is behind the now playing screen. */
@Serializable
enum class NowPlayingBackdrop(displayName: String, description: String) {
    WASH("Colour wash", "A gradient of two colours taken from the cover."),
    COVER("Blurred cover", "The cover itself, enlarged and blurred behind everything."),
    PLAIN("Plain", "The theme's own background, and nothing else."),
    VISUALISER("Visualiser", "The visualiser, large and faint, behind everything."),
    PARTICLES("Particles", "Specks in the cover's colours, drifting."),
    DRIFT("Slow zoom", "The cover, large and blurred, slowly moving."),
    AURA("Aura", "A soft glow from the cover's colour, breathing with the music."),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
    private val descriptionInEnglish = description
    val description: String get() = t(descriptionInEnglish)

    /** One that moves, chosen on purpose: drawn whatever the theme. */
    val moving: Boolean get() = this == VISUALISER || this == PARTICLES || this == DRIFT || this == AURA
}

/**
 * The backdrop the now playing screen actually draws.
 *
 * Plain whenever the ambient backdrop is switched off, which is how settings saved before there was a choice
 * of backdrop said they wanted none; otherwise the chosen one, with a stored Plain read as the wash because
 * the switch says there should be something.
 *
 * A theme with a [ThemeGlow] has a light of its own under everything, and on the now playing screen that light
 * is the point of it -- Afterglow's is the colour of the cover already. The wash laid over it would hide it, so
 * on such a theme the wash gives way to the page itself, glow and all. A blurred cover, chosen on purpose, is
 * still drawn.
 */
val NoctoriumPreferences.nowPlayingBackdrop: NowPlayingBackdrop
    get() = when {
        !ambientBackdrop -> NowPlayingBackdrop.PLAIN
        desktop.nowPlaying.backdrop == NowPlayingBackdrop.COVER || desktop.nowPlaying.backdrop.moving -> desktop.nowPlaying.backdrop
        themeGlow != null -> NowPlayingBackdrop.PLAIN
        else -> NowPlayingBackdrop.WASH
    }

enum class ScrobbleConnectionStatus { DISCONNECTED, CONNECTING, AWAITING_APPROVAL, CONNECTED, ERROR }

data class ScrobbleServiceState(
    val status: ScrobbleConnectionStatus = ScrobbleConnectionStatus.DISCONNECTED,
    val username: String? = null,
    val message: String? = null,
    /**
     * The page where Noctorium is allowed on the account, while that is awaited: kept, so that when no browser opened
     * -- as happened on Linux -- or the page was closed, it can be copied into one or opened again.
     */
    val approvalUrl: String? = null,
)

data class ScrobbleState(
    val lastFm: ScrobbleServiceState = ScrobbleServiceState(),
    val listenBrainz: ScrobbleServiceState = ScrobbleServiceState(),
    /** Libre.fm, which speaks Last.fm's protocol: see [app.noctorium.scrobble.AudioscrobblerSite]. */
    val libreFm: ScrobbleServiceState = ScrobbleServiceState(),
    val lastFmConfigured: Boolean = false,
    val lastEvent: String? = null,
    val scrobblesThisSession: Int = 0,
    val pendingScrobbles: Int = 0,
)

enum class DiagnosticLevel { PASS, WARNING, FAIL }

data class DiagnosticResult(
    val name: String,
    val detail: String,
    val level: DiagnosticLevel,
)

data class SettingsState(
    val preferences: NoctoriumPreferences = NoctoriumPreferences(),
    val diagnostics: List<DiagnosticResult> = emptyList(),
    val diagnosticsRunning: Boolean = false,
    val message: String? = null,
    val scrobbling: ScrobbleState = ScrobbleState(),
    val youtubeAccount: AccountConnectionState = AccountConnectionState(),
    val soundCloudAccount: AccountConnectionState = AccountConnectionState(),
    val spotify: SpotifyConnectionState = SpotifyConnectionState(),
    val bandcamp: BandcampConnectionState = BandcampConnectionState(),

    val deezer: DeezerConnectionState = DeezerConnectionState(),
    val tidal: TidalConnectionState = TidalConnectionState(),
    val appleMusic: AppleMusicConnectionState = AppleMusicConnectionState(),
)

/**
 * The Apple Music sign-in, and how the last one went.
 *
 * The catalogue -- search, albums, artists, playlists -- works with nobody signed in. Signing in, on Apple's own page
 * in the embedded browser (see [app.noctorium.auth.APPLE_MUSIC_SIGN_IN]), adds the library and Home's rows.
 */
data class AppleMusicConnectionState(
    /** A sign-in is kept. Apple may still refuse it, which shows up as a message when it does. */
    val connected: Boolean = false,
    /** True while a sign-in is being checked with Apple. */
    val checking: Boolean = false,
    /** The storefront the catalogue is read in: the account's once signed in, and this device's country before. */
    val storefront: String = "",
    /** A developer token of the listener's own is in use, rather than the one Apple's web player is served. */
    val ownDeveloperToken: Boolean = false,
    val message: String? = null,
)

/**
 * How far along Tidal's setup is: whether there is a Tidal app to go through, whether the catalogue can be read,
 * and whose collection is showing.
 *
 * Noctorium has a Tidal app of its own to sign in through ([app.noctorium.tidal.TidalApplication]); a listener can
 * register one instead -- free, at developer.tidal.com -- whose secret also reads the catalogue without signing in.
 */
data class TidalConnectionState(
    /** A Tidal app is in force, so signing in is possible. */
    val configured: Boolean = false,
    /** It is the listener's own app, from developer.tidal.com, rather than Noctorium's. */
    val ownApp: Boolean = false,
    /** Tidal's catalogue can be read: somebody is signed in, or the app's secret is known. */
    val readsCatalogue: Boolean = false,
    /** A sign-in is stored. Tidal may still refuse it, which shows up as a message when it does. */
    val connected: Boolean = false,
    /** True while the browser is open on Tidal's sign-in page and the reply has not arrived. */
    val connecting: Boolean = false,
    val accountName: String = "",
    /** The address Tidal sends its reply to, which has to be registered for the app exactly as it is. */
    val redirectUri: String = app.noctorium.tidal.TidalAuth.redirectUri(),
    val message: String? = null,
)

/** The Deezer profile the library shows, and how the last look for it went. */
data class DeezerConnectionState(
    /** The profile's number, as kept in the settings. Blank when none has been given. */
    val profileId: String = "",
    /** Whether Deezer has confirmed a profile with that number. */
    val found: Boolean = false,
    /** The profile's own name, once Deezer has confirmed it. Blank until then. */
    val name: String = "",
    /** True while Deezer is being asked about the profile. */
    val checking: Boolean = false,
    val message: String? = null,
)


/** The Bandcamp collection the library shows, and how the last look for it went. */
data class BandcampConnectionState(
    /** The fan's own name for themselves, once Bandcamp has confirmed the address. Blank until then. */
    val fanName: String = "",
    /** True while Bandcamp is being asked whether the name is a fan. */
    val checking: Boolean = false,
    val message: String? = null,
)

/**
 * How far along Spotify's one-time setup is, and whether a library can be read.
 *
 * Kept apart from [AccountConnectionState] because Spotify is connected differently and for a different
 * purpose: there are no cookies to export and nothing to probe with yt-dlp, and a connection here grants
 * reading and nothing else.
 */
data class SpotifyConnectionState(
    /** A client id is in force, so connecting is possible. Always, now that Noctorium brings its own. */
    val configured: Boolean = true,
    /** The sign-in goes through a Spotify app the listener registered, rather than Noctorium's. */
    val ownApp: Boolean = false,
    /** A sign-in is stored. Spotify may still refuse it, which shows up as a message when it does. */
    val connected: Boolean = false,
    /** True while the browser is open on Spotify's consent page and the reply has not arrived. */
    val connecting: Boolean = false,
    val accountName: String = "",
    val message: String? = null,
    /** The sign-in was the Premium one, so songs can be played on Spotify itself. */
    val canPlay: Boolean = false,
    /** Spotify songs go to the account's Spotify app rather than being matched elsewhere. */
    val playsOnSpotify: Boolean = false,
    /** Where the account's Spotify is open, as last asked. Empty until asked. */
    val devices: List<app.noctorium.spotify.SpotifyDevice> = emptyList(),
    /** The chosen device's id; blank for whichever one Spotify has active. */
    val device: String = "",
    /**
     * The public playlists the library follows without a sign-in, in the order they were added, each as it was last
     * read and with what went wrong the last time, if anything did. See [app.noctorium.core.AppState.addSpotifyPublicPlaylist].
     */
    val publicPlaylists: List<app.noctorium.spotify.SpotifyPublicPlaylistState> = emptyList(),
    /** True while a public playlist is being read, before it is added. */
    val addingPublicPlaylist: Boolean = false,
    /** What the last addition or removal of a public playlist said. Apart from [message], which is the sign-in's. */
    val publicMessage: String? = null,
    /** The import of Spotify's data download, while it runs and once it has. */
    val dataImport: SpotifyDataImportState = SpotifyDataImportState(),
)

/**
 * The import of Spotify's "Download your data" file: whether one is under way, how far it has got, and what came of
 * the last one. See [app.noctorium.core.AppState.importSpotifyData].
 */
data class SpotifyDataImportState(
    val importing: Boolean = false,
    /** What it is doing now -- "Reading the playlists in Playlist1.json…" -- while it runs. */
    val progress: String? = null,
    /** What came of the last import, or why it did not happen. */
    val message: String? = null,
    /** The last import that worked: how many playlists and songs, and what was left out. */
    val summary: app.noctorium.spotify.SpotifyImportSummary? = null,
    /** Whether [message] says the import did not happen, rather than what it made. */
    val failed: Boolean = false,
)

/**
 * The services a fresh install's Hybrid search asks: every one it can ask, but Apple Music, Deezer and Tidal.
 *
 * Those three can only ever be matched on YouTube Music to be played, so each of their results would be a slower,
 * less certain copy of the YouTube Music result beside it -- the reason Spotify answers only while its songs play
 * on Spotify. They are there to be chosen, in [HYBRID_SEARCH_SERVICES], by anybody who wants them all the same.
 * Leaving them out of the default also keeps their names out of a settings file until somebody chooses them, so an
 * older Noctorium reading the file is not handed names it has never heard of.
 */
val DEFAULT_HYBRID_SEARCH: Set<app.noctorium.domain.ProviderType> = setOf(
    app.noctorium.domain.ProviderType.YOUTUBE_MUSIC,
    app.noctorium.domain.ProviderType.YOUTUBE_VIDEO,
    app.noctorium.domain.ProviderType.SOUNDCLOUD,
    app.noctorium.domain.ProviderType.BANDCAMP,
    app.noctorium.domain.ProviderType.SPOTIFY,
)

/** Every service a Hybrid search can ask, in the order a choice of them is shown. See [DEFAULT_HYBRID_SEARCH]. */
val HYBRID_SEARCH_SERVICES: List<app.noctorium.domain.ProviderType> = DEFAULT_HYBRID_SEARCH.toList() + listOf(
    app.noctorium.domain.ProviderType.APPLE_MUSIC,
    app.noctorium.domain.ProviderType.DEEZER,
    app.noctorium.domain.ProviderType.TIDAL,
)

/** Where autoplay finds what comes after the queue. */
@Serializable
enum class AutoplaySource(displayName: String, description: String) {
    SAME_SERVICE(
        "The same service",
        "YouTube Music's radio after a YouTube song, SoundCloud's related tracks after a SoundCloud one, " +
            "more from the artist after a Bandcamp or Spotify song -- or Spotify's own autoplay, while Spotify " +
            "plays its songs itself -- and Deezer's radio after a Deezer one.",
    ),
    YOUTUBE_MUSIC("YouTube Music radio", "YouTube Music's radio after every song, whatever service it came from."),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
    private val descriptionInEnglish = description
    val description: String get() = t(descriptionInEnglish)
}

/**
 * What playing a song picked on Home or from a search plays after it. The names are kept from when this was only
 * about Home, so a settings file from then still reads: SHELF is the rest of the shelf, or of the results.
 */
@Serializable
/**
 * How Home is laid out: the same rows in every one of them, drawn as cards, as lists or as tiles. A name from a later
 * version reads as Classic.
 */
enum class HomeLayout(displayName: String, description: String) {
    CLASSIC("Classic", "The greeting, then your pinned songs, what you played last and each service's rows of cards."),
    COMPACT("Compact list", "The same rows as short lists of songs, so more fits without scrolling."),
    TILES("Big tiles", "The same rows as large covers, a few to a row."),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
    private val descriptionInEnglish = description
    val description: String get() = t(descriptionInEnglish)
}

enum class HomePlay(displayName: String, description: String) {
    AUTOPLAY("Autoplay after it", "The song, then songs like it, as a radio started from it."),
    SHELF("The songs around it", "The song, then the rest of the shelf on Home, or of the results it was picked from."),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
    private val descriptionInEnglish = description
    val description: String get() = t(descriptionInEnglish)
}

/** When the phone plays lower-quality audio to use less data. */
@Serializable
enum class DataSaver(displayName: String, description: String) {
    OFF("Off", "The best audio every service offers."),
    ON_MOBILE_DATA("On mobile data", "Smaller audio on a metered connection, the best on Wi-Fi."),
    ALWAYS("Always", "Smaller audio everywhere."),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
    private val descriptionInEnglish = description
    val description: String get() = t(descriptionInEnglish)
}

/** Where Spotify songs are played. */
@Serializable
enum class SpotifyPlayback(displayName: String) {
    /** Matched to the same recording on YouTube Music, which works for every Spotify account. */
    MATCHED("Matched on YouTube Music"),

    /** In the account's own Spotify app, wherever it is open. Needs Premium. */
    ON_SPOTIFY("On Spotify"),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
}

class SettingsRepository(
    private val settingsPath: Path? = defaultSettingsPath(),
) {
    /**
     * Forgiving about what it does not know, in both directions.
     *
     * Unknown keys are skipped, and so, since [coerceInputValues], are unknown values: a choice this build
     * has never heard of -- a player bar layout added in a later version, read by an earlier one -- falls
     * back to that one setting's default. Without it the whole file failed to parse, and failing to parse
     * means starting from defaults: every setting gone because of one.
     */
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; prettyPrint = true }

    fun load(): NoctoriumPreferences = runCatching {
        val path = settingsPath ?: return@runCatching NoctoriumPreferences()
        // No settings file at all is a first start: the one time the setup is offered. See setupDone.
        if (!Files.isRegularFile(path)) NoctoriumPreferences(setupDone = false)
        else json.decodeFromString<NoctoriumPreferences>(TextFiles.read(path).orEmpty()).migrated()
    }.getOrDefault(NoctoriumPreferences())

    @Synchronized
    fun save(preferences: NoctoriumPreferences) {
        val path = settingsPath ?: return
        Files.createDirectories(path.parent)
        val temporary = path.resolveSibling("${path.fileName}.tmp")
        TextFiles.write(temporary, json.encodeToString(preferences))
        // Never a moment with no settings file, even while something else is reading it: see moveIntoPlace.
        TextFiles.moveIntoPlace(temporary, path)
    }

    companion object {
        fun defaultSettingsPath(): Path? = AppDirectories.resolve("settings.json")
    }
}
