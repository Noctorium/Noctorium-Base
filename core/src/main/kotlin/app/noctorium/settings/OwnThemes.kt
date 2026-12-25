package app.noctorium.settings

import app.noctorium.language.t
import kotlinx.serialization.Serializable
import java.util.Base64

/** Which theme is on: the one chosen, or one for the day and another for the night. */
@Serializable
enum class ThemeMode(displayName: String, description: String) {
    ONE("One theme", "The theme you chose, day and night."),
    SYSTEM("With the system", "Your day theme while the system is light, and your night theme while it is dark."),
    CLOCK("By the clock", "Your day theme and your night theme, each from the time you say."),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
    private val descriptionInEnglish = description
    val description: String get() = t(descriptionInEnglish)
}

/** Two themes and when each is on. Times are minutes after midnight, this device's own time. */
@Serializable
data class DayAndNight(
    val mode: ThemeMode = ThemeMode.ONE,
    val day: ThemePreset = ThemePreset.NOCTORIUM_DAY,
    val night: ThemePreset = ThemePreset.NOCTORIUM_NIGHT,
    val dayStarts: Int = 7 * 60,
    val nightStarts: Int = 20 * 60,
) {
    /** Whether it is day at [minute] of the day, for the clock. Two equal times are a day with no night. */
    fun isDay(minute: Int): Boolean = when {
        dayStarts == nightStarts -> true
        dayStarts < nightStarts -> minute in dayStarts until nightStarts
        else -> minute >= dayStarts || minute < nightStarts
    }

    /** Whether it is day now, or null where that cannot be told: one theme, or a system that does not say. */
    fun dayNow(minute: Int, systemDark: Boolean?): Boolean? = when (mode) {
        ThemeMode.ONE -> null
        ThemeMode.SYSTEM -> systemDark?.not()
        ThemeMode.CLOCK -> isDay(minute)
    }

    /** The theme that is due now, or null to leave the one that is on. */
    fun due(minute: Int, systemDark: Boolean?): ThemePreset? = dayNow(minute, systemDark)?.let { if (it) day else night }

    /** These two with [theme] in the place of the one on now, for a theme picked by hand. */
    fun picked(theme: ThemePreset, minute: Int, systemDark: Boolean?): DayAndNight = when (dayNow(minute, systemDark)) {
        true -> copy(day = theme)
        false -> copy(night = theme)
        null -> this
    }
}

/** One of the listener's own themes, kept under a name. */
@Serializable
data class SavedTheme(val name: String, val colours: ThemeColours) {
    companion object {
        const val LONGEST_NAME = 24
        const val MOST = 40

        /** [name] as it is kept: one line, no control characters, not too long, and never empty. */
        fun cleanName(name: String): String =
            name.filterNot { it.isISOControl() }.trim().replace(Regex("\\s+"), " ").take(LONGEST_NAME).trim().ifEmpty { t("My theme") }
    }
}

/**
 * A theme as a short line of text to send to somebody: `NOCT1-` and base64url of one byte of flags, the six colours,
 * the name in UTF-8, and Fletcher-16 of all of it, so that a letter lost on the way is noticed. The web player and
 * Noctorium Rust read and write the same.
 */
object ThemeCode {
    const val PREFIX = "NOCT1-"
    private const val COLOURS = 1 + 6 * 3
    private const val LONGEST = 200

    fun write(theme: SavedTheme): String {
        val c = theme.colours
        val body = byteArrayOf(if (c.light) 1 else 0) +
            listOf(c.background, c.panel, c.card, c.text, c.subtext, c.accent).flatMap { argb -> listOf(16, 8, 0).map { ((argb shr it) and 0xFF).toByte() } } +
            utf8(SavedTheme.cleanName(theme.name))
        return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(body + fletcher(body))
    }

    /** The theme [text] holds, whatever spaces came with it, or null when it is not one. */
    fun read(text: String): SavedTheme? {
        val line = text.filterNot { it.isWhitespace() }
        if (!line.startsWith(PREFIX) || line.length > LONGEST) return null
        val bytes = runCatching { Base64.getUrlDecoder().decode(line.removePrefix(PREFIX)) }.getOrNull() ?: return null
        if (bytes.size < COLOURS + 2) return null
        val body = bytes.copyOf(bytes.size - 2)
        if (!fletcher(body).contentEquals(bytes.copyOfRange(bytes.size - 2, bytes.size))) return null
        if (body[0].toInt() and 0xFE != 0) return null
        fun colour(i: Int): Long = (0..2).fold(0xFFL) { all, part -> (all shl 8) or (body[1 + i * 3 + part].toLong() and 0xFF) }
        val name = body.copyOfRange(COLOURS, body.size).decodeToString()
        // Whether a page is a light one is seen from the page: a code that says otherwise would be drawn wrong.
        val background = colour(0)
        val light = contrastRatio(0xFF000000, background) > contrastRatio(0xFFFFFFFF, background)
        return SavedTheme(SavedTheme.cleanName(name), ThemeColours(background, colour(1), colour(2), colour(3), colour(4), colour(5), light))
    }

    private fun utf8(name: String): ByteArray = name.encodeToByteArray().let { bytes ->
        // Never half a character.
        if (bytes.size <= 96) bytes else name.take(SavedTheme.LONGEST_NAME / 2).encodeToByteArray()
    }

    private fun fletcher(bytes: ByteArray): ByteArray {
        var a = 0
        var b = 0
        bytes.forEach { a = (a + (it.toInt() and 0xFF)) % 255; b = (b + a) % 255 }
        return byteArrayOf(a.toByte(), b.toByte())
    }
}

/** What is hard to read in these colours, said plainly; empty when nothing is. */
fun ThemeColours.hardToRead(): List<String> = buildList {
    listOf("page" to background, "panels" to panel, "cards" to card).forEach { (where, on) ->
        if (contrastRatio(text, on) < 4.5) add(t("The writing is hard to read on the {0}.", where))
    }
    if (contrastRatio(subtext, background) < 3.0) add(t("The quieter writing is hard to read on the page."))
    if (contrastRatio(accent, background) < 2.0) add(t("The accent can hardly be told from the page."))
}

/**
 * The listener's own picture behind the pages, whatever the theme: a copy kept in Noctorium's own folder on this device
 * (see [ShadowPicture]), [blur] in density-independent pixels, and the page's own colour laid over it, [dim] percent.
 */
@Serializable
data class PageBackdrop(
    val picture: String = "",
    val blur: Int = 12,
    val dim: Int = 75,
    /** When the picture was chosen: its file keeps its name, so this is what says it is another one now. */
    val stamp: Long = 0,
) {
    val shown: Boolean get() = picture.isNotBlank()

    /** Within what can be drawn, and never so clear that writing on it is lost. */
    fun within(): PageBackdrop = copy(blur = blur.coerceIn(0, MOST_BLUR), dim = dim.coerceIn(LEAST_DIM, 95))

    companion object {
        const val MOST_BLUR = 40
        const val LEAST_DIM = 40

        /** The name its file is kept under. */
        const val FILE = "page-picture"
    }
}
