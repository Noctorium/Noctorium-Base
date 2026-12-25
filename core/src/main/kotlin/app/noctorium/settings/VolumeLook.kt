package app.noctorium.settings

import app.noctorium.language.t
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/**
 * How the volume is shown and changed: what the speaker in the player opens, what is in it, and how it is drawn.
 * The defaults are how it has always been. Each player draws what it can of it: a phone has no pointer to hover with,
 * and a terminal no glass.
 */
@Serializable
data class VolumeLook(
    val shape: VolumeShape = VolumeShape.CARD,
    val style: VolumeStyle = VolumeStyle.THEME,
    val opens: VolumeOpens = VolumeOpens.CLICK,
    val percentage: Boolean = true,
    val mute: Boolean = true,
    val boost: Boolean = true,
    /** The playback speed, beside the volume as well as on its own button. */
    val speed: Boolean = false,
    /** [QUICK_LEVELS], as buttons. */
    val quickLevels: Boolean = false,
    /** Scrolling over the speaker changes the volume. */
    val scroll: Boolean = true,
    /** How far one notch of a wheel, or one press of a key on the volume, moves it: a percentage, of [STEPS]. */
    val step: Int = 5,
) {
    /** Muted, the way back is always there, whatever was put away. */
    fun showsMute(muted: Boolean): Boolean = mute || muted

    /** Boosted, the way to turn it down is always there, whatever was put away. */
    fun showsBoost(boosted: Boolean): Boolean = boost || boosted

    /** [volume] -- 0 to 1 -- moved by [notches], up or down, landing on whole steps rather than drifting between them. */
    fun stepped(volume: Float, notches: Int): Float {
        val by = step.takeIf { it in STEPS } ?: 5
        val percent = (volume.coerceIn(0f, 1f) * 100).roundToInt()
        return ((percent + notches * by).coerceIn(0, 100)) / 100f
    }

    companion object {
        val STEPS = listOf(1, 2, 5, 10)
        val QUICK_LEVELS = listOf(25, 50, 75, 100)
    }
}

/** What the volume is drawn as. */
@Serializable
enum class VolumeShape(displayName: String, description: String) {
    CARD("Card", "A slider lying across a small card, as it has always been."),
    VERTICAL("Vertical", "A tall slider, up for louder."),
    DIAL("Dial", "A round dial, turned like a stereo's."),
    STEPS("Steps", "Ten bars rising from quiet to loud."),
    PILL("Pill", "One thick pill that fills as it gets louder."),
    NUMBER("Big number", "The percentage, large, between a minus and a plus."),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
    private val descriptionInEnglish = description
    val description: String get() = t(descriptionInEnglish)
}

/** What the volume is drawn in: the pop-out's own theme, whatever the rest of Noctorium is in. */
@Serializable
enum class VolumeStyle(displayName: String, description: String) {
    THEME("Follow the theme", "In the theme's own colours."),
    GLASS("Liquid glass", "Clear glass with a bright rim and the page showing through it."),
    NEON("Neon", "A lit tube on black, glowing in the accent."),
    RETRO("Retro", "Bevelled grey, like a nineties mixer."),
    STUDIO("Studio", "A mixing desk's fader in brushed metal, with green, amber and red."),
    PAPER("Paper", "Ink on cream paper."),
    COVER("Cover colours", "In the colour of the cover that is playing."),
    TERMINAL("Terminal", "Green letters on black."),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
    private val descriptionInEnglish = description
    val description: String get() = t(descriptionInEnglish)
}

/** What it takes to see it. */
@Serializable
enum class VolumeOpens(displayName: String, description: String) {
    CLICK("On click", "The speaker opens it."),
    HOVER("On pointing", "It opens while you point at the speaker, and the speaker itself mutes."),
    INLINE("Always beside the speaker", "No pop-out: a slider in the player, and the speaker mutes."),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
    private val descriptionInEnglish = description
    val description: String get() = t(descriptionInEnglish)
}

/**
 * A style's colours: what it lies on, what is written on it, and what is lit. From the [theme] in force, its [accent],
 * and the [cover]'s colour for the style that follows it -- the accent where there is no cover to follow.
 */
data class VolumeColours(
    val face: Long,
    val edge: Long,
    val text: Long,
    val quiet: Long,
    val lit: Long,
    val track: Long,
)

fun VolumeStyle.colours(theme: ThemeColours, accent: Long, cover: Long? = null): VolumeColours = when (this) {
    VolumeStyle.THEME, VolumeStyle.GLASS ->
        VolumeColours(theme.panel, theme.card, theme.text, theme.subtext, accent, theme.card)
    VolumeStyle.NEON -> readable(VolumeColours(0xFF050507, accent, 0xFFF6F4FF, 0xFFA9A4B8, accent, 0xFF1C1A24))
    VolumeStyle.RETRO -> VolumeColours(0xFFC0C0C0, 0xFF808080, 0xFF000000, 0xFF3A3A3A, 0xFF000080, 0xFFFFFFFF)
    VolumeStyle.STUDIO -> VolumeColours(0xFF2A2D31, 0xFF4A4F55, 0xFFF1F3F5, 0xFFB5BBC2, 0xFF4ADE80, 0xFF15171A)
    VolumeStyle.PAPER -> VolumeColours(0xFFF7F3EA, 0xFFD8CFBC, 0xFF2B2620, 0xFF6B6156, 0xFF8A4B2A, 0xFFE3DAC7)
    VolumeStyle.COVER -> readable(VolumeColours(theme.panel, theme.card, theme.text, theme.subtext, cover ?: accent, theme.card))
    VolumeStyle.TERMINAL -> VolumeColours(0xFF020602, 0xFF1B5E20, 0xFFB9F6CA, 0xFF69C77D, 0xFF00E676, 0xFF0B2A12)
}

/** A level that cannot be told from what it lies on is no use: it is moved towards the writing until it can. */
private fun readable(colours: VolumeColours): VolumeColours {
    var lit = colours.lit
    repeat(10) {
        if (contrastRatio(lit, colours.face) >= 3.0) return colours.copy(lit = lit)
        lit = mix(lit, colours.text, .15f)
    }
    return colours.copy(lit = colours.text)
}

private fun mix(from: Long, to: Long, share: Float): Long {
    fun part(shift: Int): Long {
        val a = (from shr shift) and 0xFF
        val b = (to shr shift) and 0xFF
        return (a + (b - a) * share).toLong().coerceIn(0, 255) shl shift
    }
    return 0xFF000000 or part(16) or part(8) or part(0)
}

/** A Studio fader's colour at [level], 0 to 1: green, then amber, then red at the top. */
fun studioColour(level: Float): Long = when {
    level > .9f -> 0xFFFF5252
    level > .7f -> 0xFFFFC53D
    else -> 0xFF4ADE80
}