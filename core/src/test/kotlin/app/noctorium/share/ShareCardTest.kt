package app.noctorium.share

import app.noctorium.lyrics.LyricLine
import app.noctorium.lyrics.LyricsProviderId
import app.noctorium.lyrics.LyricsProviderOutcome
import app.noctorium.lyrics.LyricsProviderStatus
import app.noctorium.lyrics.LyricsResult
import app.noctorium.lyrics.LyricsUiState
import app.noctorium.settings.contrastRatio
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShareCardTest {
    private val link = "https://music.youtube.com/watch?v=abcdefghijk"

    @Test
    fun `white writing reads on whatever colour the cover is`() {
        for (colour in listOf(0xFFFFFF00L, 0xFFFFFFFFL, 0xFF00FF88L, 0xFF101010L, 0xFF3355FFL, null)) {
            val card = ShareCard.layout("Song", "Artist", null, link, colour)
            assertTrue(contrastRatio(card.ink, card.top) >= 4.5, "ink on ${colour?.toString(16)}")
            assertTrue(contrastRatio(card.quiet, card.top) >= 3.0, "quiet on ${colour?.toString(16)}")
            assertTrue(contrastRatio(card.ink, card.bottom) >= contrastRatio(card.ink, card.top), "darker at the bottom")
        }
        // A cover dark already keeps its own colour.
        assertEquals(0xFF101010L, ShareCard.background(0xFF101010L).first)
    }

    @Test
    fun `everything is on the card and nothing overlaps`() {
        val long = "A Very Long Song Title That Goes On And On Well Past Two Lines Of The Card And Then Some More"
        val card = ShareCard.layout(long, "Someone, Someone Else", "and the line being sung now, which is a long one too, and goes on", link, null)
        assertTrue(card.title.lines.size <= 3 && card.title.size == 60, "${card.title}")
        assertTrue(card.title.lines.last().endsWith("…"))
        assertTrue(card.cover.y + card.cover.height < card.title.top)
        assertTrue(card.title.bottom <= card.artist.top)
        assertTrue(card.lyric.lines.isNotEmpty() && card.artist.bottom < card.lyric.top)
        assertTrue(card.lyric.bottom < card.qr.y, "the lyric ends above the code")
        assertTrue(card.qr.x + card.qr.width <= ShareCard.WIDTH && card.qr.y + card.qr.height <= ShareCard.HEIGHT)
        assertTrue(card.lyric.lines.first().startsWith("“"))
    }

    @Test
    fun `a short title is big, and no lyric means no lyric lines`() {
        val card = ShareCard.layout("Awake", "Tycho", "  ", link, 0xFF3355FFL)
        assertEquals(listOf("Awake"), card.title.lines)
        assertEquals(76, card.title.size)
        assertTrue(card.lyric.lines.isEmpty())
        assertEquals(link, card.link)
    }

    @Test
    fun `wrapping breaks at words, and a word too long for a line where it must`() {
        assertEquals(listOf("one two", "three"), ShareCard.wrap("one two three", 100, 20, 5))
        assertEquals(listOf("abcdefghij", "klm"), ShareCard.wrap("abcdefghijklm", 104, 20, 5))
        assertEquals(1, ShareCard.wrap("one two three four five six", 100, 20, 1).size)
    }

    @Test
    fun `the lyric is the line being sung, only from timed lyrics`() {
        val lines = listOf(LyricLine("first", 0), LyricLine("second", 10_000), LyricLine("third", 20_000))
        fun state(synced: Boolean) = LyricsUiState(
            outcomes = listOf(LyricsProviderOutcome(LyricsProviderId.entries.first(), LyricsProviderStatus.entries.first(), LyricsResult(LyricsProviderId.entries.first(), lines, synced))),
            selectedProvider = LyricsProviderId.entries.first(),
        )
        assertEquals("second", ShareCard.lyricAt(state(true), 15_000))
        assertNull(ShareCard.lyricAt(state(false), 15_000))
        assertNull(ShareCard.lyricAt(LyricsUiState(), 15_000))
    }
}
