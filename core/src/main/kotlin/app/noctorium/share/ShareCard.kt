package app.noctorium.share

import app.noctorium.language.t
import app.noctorium.domain.Track
import app.noctorium.domain.pageUrl
import app.noctorium.lyrics.LyricsUiState
import app.noctorium.settings.contrastRatio

/**
 * A card for the song playing, to share as a picture -- a story on Instagram, say: its cover on the cover's own
 * colour, its title and artist, the lyric line being sung if there is one, and a QR code to the song.
 *
 * Every player draws it from this, so the card is the same on each: where each thing goes on a 1080 by 1920
 * picture, the words already broken into lines, and colours the words can be read on.
 */
object ShareCard {
    const val WIDTH = 1080
    const val HEIGHT = 1920
    const val MARGIN = 96
    const val COVER = 760
    const val QR = 220
    const val BRAND = "Noctorium"
    val QR_SAYS: String get() = t("Scan to listen")

    /** Night's own page, for a cover with no colour to it. */
    private const val NO_COLOUR = 0xFF1A1426L
    private const val WHITE = 0xFFFFFFFFL
    private const val BLACK = 0xFF000000L

    /** A rectangle on the card, in its pixels from the top left. */
    data class Box(val x: Int, val y: Int, val width: Int, val height: Int)

    /** Lines of writing: each line's baseline is [top] + (n + 1) × [lineHeight], less a fifth of [size]. */
    data class Words(val lines: List<String>, val size: Int, val top: Int, val bold: Boolean = false, val italic: Boolean = false) {
        val lineHeight: Int get() = size * 6 / 5
        val bottom: Int get() = top + lines.size * lineHeight
        fun baseline(line: Int): Int = top + (line + 1) * lineHeight - size / 5
    }

    data class Layout(
        /** The background, a gradient from [top] at the top to [bottom] at the bottom. */
        val top: Long,
        val bottom: Long,
        /** Writing that must be read, and writing that may be quieter. */
        val ink: Long,
        val quiet: Long,
        val cover: Box,
        val title: Words,
        val artist: Words,
        /** The lyric line, in quotes; no lines when there is none. */
        val lyric: Words,
        val qr: Box,
        /** What the QR code says: the song's own address. */
        val link: String,
        val brand: Words,
        val qrSays: Words,
    )

    fun layout(track: Track, lyric: String? = null, coverColour: Long? = null): Layout =
        layout(track.title, track.artistLine, lyric, track.pageUrl, coverColour)

    fun layout(title: String, artist: String, lyric: String?, link: String, coverColour: Long?): Layout {
        val (top, bottom) = background(coverColour)
        val width = WIDTH - 2 * MARGIN
        val cover = Box((WIDTH - COVER) / 2, 250, COVER, COVER)
        // Big while the title fits two lines, smaller for a long one rather than cut short.
        val titleSize = if (wrap(title, width, 76, Int.MAX_VALUE).size <= 2) 76 else 60
        val titleWords = Words(wrap(title.ifBlank { t("Untitled") }, width, titleSize, 3), titleSize, cover.y + COVER + 70, bold = true)
        val artistWords = Words(wrap(artist, width, 44, 2), 44, titleWords.bottom + 12)
        val qr = Box(WIDTH - MARGIN - QR, HEIGHT - MARGIN - QR, QR, QR)
        // The lyric has the room between the artist and the QR code, and is left out where there is too little.
        val lyricText = lyric?.trim()?.takeIf(String::isNotBlank)?.let { "“$it”" }
        val lyricTop = artistWords.bottom + 60
        val lyricRoom = (qr.y - 40 - lyricTop) / (46 * 6 / 5)
        val lyricWords = Words(if (lyricText == null || lyricRoom < 1) emptyList() else wrap(lyricText, width, 46, minOf(4, lyricRoom)), 46, lyricTop, italic = true)
        return Layout(
            top = top,
            bottom = bottom,
            ink = WHITE,
            quiet = mix(WHITE, top, .28),
            cover = cover,
            title = titleWords,
            artist = artistWords,
            lyric = lyricWords,
            qr = qr,
            link = link,
            brand = Words(listOf(BRAND), 52, qr.y + QR - 52 * 6 / 5 * 2, bold = true),
            qrSays = Words(listOf(QR_SAYS), 34, qr.y + QR - 34 * 6 / 5),
        )
    }

    /**
     * The background for a cover of [colour]: the colour, taken towards black until white writing reads on it
     * (WCAG's 4.5 to 1 and some), and darker still at the bottom.
     */
    fun background(colour: Long?): Pair<Long, Long> {
        var top = (colour ?: NO_COLOUR) or BLACK
        var steps = 0
        while (contrastRatio(WHITE, top) < 5.5 && steps++ < 20) top = mix(top, BLACK, .12)
        return top to mix(top, BLACK, .55)
    }

    /**
     * [text] in lines no wider than [width] at [size], at most [most] of them, the last ending in an ellipsis
     * when there was more.
     *
     * shortcut: widths are counted as 0.52 of the size a character, a sans serif's average, not measured with the
     * font; a title in wide capitals may come close to the edge. Measure with each player's font if one does.
     */
    fun wrap(text: String, width: Int, size: Int, most: Int): List<String> {
        val fits = maxOf(4, (width / (size * 0.52)).toInt())
        val lines = mutableListOf<String>()
        var line = ""
        for (word in text.trim().split(Regex("\\s+")).filter(String::isNotEmpty)) {
            var rest = word
            // A word longer than a line is broken where the line ends.
            while (rest.length > fits) {
                if (line.isNotEmpty()) { lines += line; line = "" }
                lines += rest.take(fits)
                rest = rest.drop(fits)
            }
            line = when {
                line.isEmpty() -> rest
                line.length + 1 + rest.length <= fits -> "$line $rest"
                else -> { lines += line; rest }
            }
        }
        if (line.isNotEmpty()) lines += line
        if (lines.size <= most) return lines
        val kept = lines.take(most).toMutableList()
        kept[most - 1] = kept[most - 1].take(fits - 1).trimEnd() + "…"
        return kept
    }

    /** The line being sung at [positionMs] in the lyrics shown, or null when they are not timed or none is. */
    fun lyricAt(lyrics: LyricsUiState, positionMs: Long): String? {
        val shown = lyrics.outcomes.firstOrNull { it.provider == lyrics.selectedProvider }?.result ?: return null
        if (!shown.synced) return null
        return shown.lines.lastOrNull { (it.startTimeMs ?: Long.MAX_VALUE) <= positionMs }?.text?.takeIf(String::isNotBlank)
    }

    /** [from] taken [ratio] of the way to [to], channel by channel. */
    private fun mix(from: Long, to: Long, ratio: Double): Long {
        fun channel(shift: Int): Long {
            val a = (from shr shift) and 0xFF
            val b = (to shr shift) and 0xFF
            return Math.round(a + (b - a) * ratio).coerceIn(0, 255) shl shift
        }
        return BLACK or channel(16) or channel(8) or channel(0)
    }
}
