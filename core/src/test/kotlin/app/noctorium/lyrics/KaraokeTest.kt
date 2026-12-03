package app.noctorium.lyrics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KaraokeTest {
    @Test
    fun spreadsTheLineOverItsWords() {
        val line = LyricLine("ab cd", 1_000)
        assertEquals(0, Karaoke.sung(line, 3_000, 500))
        assertEquals(0, Karaoke.sung(line, 3_000, 1_000))
        // "ab" and "cd" weigh the same, so "ab" ends halfway through the 1.5 s the line may take.
        assertEquals(1, Karaoke.sung(line, 3_000, 1_400))
        assertEquals(3, Karaoke.sung(line, 3_000, 1_760))
        assertEquals(5, Karaoke.sung(line, 3_000, 2_600))
        assertEquals(5, Karaoke.sung(line, null, 60_000))
        assertEquals(0, Karaoke.sung(LyricLine("unsynced"), null, 5_000))
    }

    @Test
    fun takesWordTimesFromEnhancedLrc() {
        val (lines, synced) = LyricsParser.fromLrc("[00:10.00]<00:10.00>Hello <00:11.00>bright <00:13.50>world\n[00:15.00]Next", null)
        assertTrue(synced)
        assertEquals("Hello bright world", lines[0].text)
        assertEquals(listOf(10_000L, 11_000L, 13_500L), lines[0].wordStartsMs)
        assertEquals(emptyList(), lines[1].wordStartsMs)
        assertEquals(2, Karaoke.sung(lines[0], 15_000, 10_500))
        assertEquals(6, Karaoke.sung(lines[0], 15_000, 11_000))
        assertEquals(11, Karaoke.sung(lines[0], 15_000, 13_499))
        // "world" takes 900 ms, 180 for each of its letters, so it is whole by 14.4 s.
        assertEquals(15, Karaoke.sung(lines[0], 15_000, 13_950))
        assertEquals(18, Karaoke.sung(lines[0], 15_000, 14_400))
    }
}
