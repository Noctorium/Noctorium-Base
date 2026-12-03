package app.noctorium.settings

import app.noctorium.domain.HomeSection
import app.noctorium.domain.ProviderType
import kotlinx.serialization.Serializable
import kotlin.math.ln

/*
 * The ways a listener can make Noctorium their own, beyond the theme: how it sounds, what typeface it reads
 * in, how the lyrics look, which buttons the player shows, what Home is made of and what the navigation
 * offers. Kept here, in the core, so the desktop and the phone mean the same thing by each one, and a
 * listener who sets one on either finds the same name for it on the other.
 */

/**
 * The equaliser: ten bands an octave apart, a preamp, and the presets people expect to find.
 *
 * Ten bands because that is what every equaliser people have used before shows, and because an octave per
 * band is fine enough to shape music without inviting anybody to carve notches in it. Each player builds
 * its own filter from these numbers: mpv on a computer, Android's own equaliser on the phone, which has
 * bands of its own and asks [Equalizer.gainAt] what the curve is at each of them.
 */
@Serializable
data class EqualizerSettings(
    val enabled: Boolean = false,
    val preset: EqualizerPreset = EqualizerPreset.FLAT,
    /** Decibels for each of [Equalizer.BANDS_HZ], used when [preset] is CUSTOM. */
    val customGains: List<Float> = Equalizer.FLAT,
    /** Decibels added before the bands, to make room for a boost or simply to turn everything down. */
    val preampDb: Float = 0f,
    /**
     * Voice down, for singing along: how much of what is the same in both channels -- most often the voice -- is
     * taken out, out of a hundred. Apart from [enabled], which is the curve's. Works on most songs, not all.
     */
    val voiceDownPercent: Int = 0,
) {
    /** Left's and right's share of themselves and of each other with [voiceDownPercent]: the centre taken down. */
    val voiceDown: VoiceDown? get() = voiceDownPercent.coerceIn(0, 100).takeIf { it > 0 }?.let { VoiceDown(1f - it / 200f, -it / 200f) }

    /** The curve in force: the preset's, or the listener's own, always ten values within range. */
    val gains: List<Float> get() = Equalizer.normalise(preset.gains ?: customGains)

    /** Whether it changes the sound at all; a flat or switched-off equaliser should cost nothing. */
    val shapesSound: Boolean get() = enabled && (gains.any { it != 0f } || preampDb != 0f)
}

/**
 * Each channel out is [own] of itself and [other] of the other channel in: the middle (what both share) scaled by
 * own+other, the sides (what differs) kept whole. At a hundred percent the middle is gone.
 */
data class VoiceDown(val own: Float, val other: Float)

object Equalizer {
    /** The centre of each band, an octave apart, as every ten-band equaliser has them. */
    val BANDS_HZ: List<Int> = listOf(31, 62, 125, 250, 500, 1_000, 2_000, 4_000, 8_000, 16_000)

    /** How far a band goes either way. Further than this is not shaping, it is breaking. */
    const val MAX_GAIN_DB = 12f

    val FLAT: List<Float> = List(BANDS_HZ.size) { 0f }

    /** Ten values, each within range, whatever was stored. */
    fun normalise(gains: List<Float>): List<Float> =
        List(BANDS_HZ.size) { i -> gains.getOrNull(i)?.takeIf { it.isFinite() }?.coerceIn(-MAX_GAIN_DB, MAX_GAIN_DB) ?: 0f }

    /** A band's label as an equaliser shows it: "31", "1k", "16k". */
    fun label(hz: Int): String = if (hz >= 1_000) "${hz / 1_000}k" else "$hz"

    /**
     * The curve's gain at any frequency, for a player whose bands are not these ten.
     *
     * Read between the two nearest bands on a logarithmic scale -- which is how hearing and every equaliser
     * lay frequency out -- and held flat beyond the ends.
     */
    fun gainAt(gains: List<Float>, hz: Double): Float {
        val curve = normalise(gains)
        if (hz <= BANDS_HZ.first()) return curve.first()
        if (hz >= BANDS_HZ.last()) return curve.last()
        val upper = BANDS_HZ.indexOfFirst { it >= hz }
        val lower = upper - 1
        val t = (ln(hz) - ln(BANDS_HZ[lower].toDouble())) / (ln(BANDS_HZ[upper].toDouble()) - ln(BANDS_HZ[lower].toDouble()))
        return (curve[lower] + (curve[upper] - curve[lower]) * t).toFloat()
    }
}

/**
 * The curves people expect to find, as decibels for 31 Hz up to 16 kHz.
 *
 * Gentle on purpose. A preset is somebody's first try at an equaliser, and one that pushes twelve decibels
 * into the bass sounds broken on half the headphones it is tried on; these move six at most, which is
 * plenty to hear and still sounds like the record.
 */
@Serializable
enum class EqualizerPreset(val displayName: String, val gains: List<Float>?) {
    FLAT("Flat", Equalizer.FLAT),
    BASS_BOOST("Bass boost", listOf(6f, 5f, 4f, 2f, 0f, 0f, 0f, 0f, 0f, 0f)),
    BASS_REDUCER("Less bass", listOf(-6f, -5f, -4f, -2f, 0f, 0f, 0f, 0f, 0f, 0f)),
    TREBLE_BOOST("Treble boost", listOf(0f, 0f, 0f, 0f, 0f, 1f, 2f, 4f, 5f, 6f)),
    VOCAL("Vocals", listOf(-2f, -2f, -1f, 1f, 3f, 4f, 3f, 1f, 0f, -1f)),
    ROCK("Rock", listOf(5f, 4f, 3f, 1f, -1f, -1f, 1f, 3f, 4f, 5f)),
    POP("Pop", listOf(-1f, 0f, 2f, 3f, 4f, 3f, 1f, 0f, -1f, -1f)),
    ELECTRONIC("Electronic", listOf(5f, 4f, 1f, 0f, -2f, 1f, 0f, 1f, 4f, 5f)),
    HIP_HOP("Hip-hop", listOf(5f, 4f, 2f, 3f, -1f, -1f, 1f, 0f, 2f, 3f)),
    JAZZ("Jazz", listOf(3f, 2f, 1f, 2f, -1f, -1f, 0f, 1f, 2f, 3f)),
    CLASSICAL("Classical", listOf(4f, 3f, 2f, 1f, -1f, -1f, 0f, 2f, 3f, 4f)),
    ACOUSTIC("Acoustic", listOf(3f, 3f, 2f, 1f, 1f, 1f, 2f, 2f, 2f, 1f)),
    /** The ends lifted for listening quietly, where the ear hears least of them. */
    QUIET("Quiet listening", listOf(5f, 3f, 1f, 0f, 0f, 0f, 0f, 1f, 3f, 4f)),
    SPOKEN("Spoken word", listOf(-3f, -2f, 0f, 1f, 3f, 4f, 3f, 1f, -1f, -3f)),
    CUSTOM("Your own", null),
}

/**
 * The typeface the whole interface is set in.
 *
 * The three every platform has without anything being downloaded: the system's own, a serif for a page that
 * reads like a sleeve note, and a monospace for anybody who would rather their music player looked like
 * their terminal.
 */
@Serializable
enum class FontChoice(val displayName: String, val description: String) {
    DEFAULT("Default", "The system's own typeface."),
    SERIF("Serif", "A book face, like the notes in a record sleeve."),
    MONO("Monospace", "Every letter the same width, like a terminal."),
}

/** How the lyrics are set, wherever they are shown. The defaults are how they have always looked. */
@Serializable
data class LyricsLook(
    val size: LyricsSize = LyricsSize.DEFAULT,
    val alignment: LyricsAlignment = LyricsAlignment.AUTO,
    /** Lines not being sung are dimmed, so the eye finds the one that is. */
    val dimOtherLines: Boolean = true,
    /** The lyrics' own typeface; null is the one everything else is in. */
    val font: FontChoice? = null,
    val spacing: LyricsSpacing = LyricsSpacing.DEFAULT,
    /** A soft light round the line being sung. */
    val glow: Boolean = false,
    val highlight: LyricsHighlight = LyricsHighlight.COLOUR,
)

@Serializable
enum class LyricsSize(val displayName: String, val scale: Float) {
    SMALL("Small", .85f),
    DEFAULT("Default", 1f),
    LARGE("Large", 1.2f),
    HUGE("Huge", 1.45f),
}

@Serializable
enum class LyricsAlignment(val displayName: String) {
    /** However each screen lays them out by itself. */
    AUTO("As laid out"),
    START("Left"),
    CENTRE("Centred"),
}

/**
 * The buttons a player can do without. Play, pause, next and previous are not here: a player without them is
 * not one. Each platform keeps its own set of hidden ones, because its player is a different shape.
 *
 * An [optIn] button is one that came after the bars were designed. It is offered rather than shown: a bar
 * draws it only once the listener asks for it -- see [isShown] -- so a bar somebody already has does not grow
 * a button overnight. A layout built around one, as the Toolbar is around Stop, shows it unless it is put away.
 */
@Serializable
enum class PlayerButton(val displayName: String, val optIn: Boolean = false) {
    SHUFFLE("Shuffle"),
    REPEAT("Repeat"),
    LIKE("Like"),
    LYRICS("Lyrics"),
    QUEUE("Queue"),
    SLEEP_TIMER("Sleep timer"),
    VOLUME("Volume"),
    /** The playback speed, a button of its own rather than a part of the volume's. */
    SPEED("Speed"),
    DEVICES("Devices and Connect"),
    /** Back to the start of the song, paused, the queue as it was: see [app.noctorium.core.AppState.stop]. */
    STOP("Stop", optIn = true),
    ;

    /**
     * Whether a bar shows this button, given the buttons put away ([hidden]) and the opt-in ones asked for
     * ([shown]). An ordinary button is shown unless it was put away; an opt-in one only once asked for, unless
     * [partOfLayout] -- the bar was designed around it, as the Toolbar is around Stop -- when it is shown unless
     * put away like any other.
     */
    fun isShown(hidden: Set<PlayerButton>, shown: Set<PlayerButton>, partOfLayout: Boolean = false): Boolean = when {
        this in hidden -> false
        optIn && !partOfLayout -> this in shown
        else -> true
    }
}

/** Whether the desktop's player bar shows [button]. See [PlayerButton.isShown]. */
fun DesktopPreferences.showsPlayerButton(button: PlayerButton, partOfLayout: Boolean = false): Boolean =
    button.isShown(hiddenPlayerButtons, shownPlayerButtons, partOfLayout)

/** The desktop's player bar with [button] shown or put away, whichever kind of button it is. */
fun DesktopPreferences.withPlayerButton(button: PlayerButton, shown: Boolean): DesktopPreferences = copy(
    hiddenPlayerButtons = if (shown) hiddenPlayerButtons - button else hiddenPlayerButtons + button,
    shownPlayerButtons = if (shown) shownPlayerButtons + button else shownPlayerButtons - button,
)

/** Whether the phone's player shows [button]. See [PlayerButton.isShown]. */
fun PhonePreferences.showsPlayerButton(button: PlayerButton, partOfLayout: Boolean = false): Boolean =
    button.isShown(hiddenPlayerButtons, shownPlayerButtons, partOfLayout)

/** The phone's player with [button] shown or put away, whichever kind of button it is. */
fun PhonePreferences.withPlayerButton(button: PlayerButton, shown: Boolean): PhonePreferences = copy(
    hiddenPlayerButtons = if (shown) hiddenPlayerButtons - button else hiddenPlayerButtons + button,
    shownPlayerButtons = if (shown) shownPlayerButtons + button else shownPlayerButtons - button,
)

/** What Home is made of, each of which can be put away. */
@Serializable
enum class HomePart(val displayName: String, val description: String) {
    GREETING("Greeting", "Good morning, and your name."),
    PINNED("Pinned", "What you pinned to Home."),
    RECENT("Played lately", "What you played last."),
    YOUTUBE_MUSIC("From YouTube Music", "Its mixes and suggestions for you."),
    SOUNDCLOUD("From SoundCloud", "Your stream and its suggestions."),
    BANDCAMP("From Bandcamp", "Best-sellers, new releases and the genres you picked."),
    SPOTIFY("From Spotify", "Your top songs, and what you played lately."),
    VK("From VK Music", "VK's suggestions for you, and what is popular there."),
    DEEZER("From Deezer", "Its charts and its editors' picks, and your loved tracks."),
    TIDAL("From Tidal", "The mixes Tidal makes for you."),
    APPLE_MUSIC("From Apple Music", "What you played lately, what it recommends, and what is most played where you are."),
}

/** Home's suggested rows, without the ones from a service the listener put away. */
fun List<HomeSection>.withoutHidden(hidden: Set<HomePart>): List<HomeSection> = filterNot { section ->
    when (section.provider) {
        ProviderType.YOUTUBE_MUSIC, ProviderType.YOUTUBE_VIDEO -> HomePart.YOUTUBE_MUSIC in hidden
        ProviderType.SOUNDCLOUD -> HomePart.SOUNDCLOUD in hidden
        ProviderType.BANDCAMP -> HomePart.BANDCAMP in hidden
        ProviderType.SPOTIFY -> HomePart.SPOTIFY in hidden
        ProviderType.VK -> HomePart.VK in hidden
        ProviderType.DEEZER -> HomePart.DEEZER in hidden
        ProviderType.TIDAL -> HomePart.TIDAL in hidden
        ProviderType.APPLE_MUSIC -> HomePart.APPLE_MUSIC in hidden
        else -> false
    }
}
