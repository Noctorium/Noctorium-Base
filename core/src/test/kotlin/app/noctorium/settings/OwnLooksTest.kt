package app.noctorium.settings

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The listener's own themes and looks: day and night, codes from strangers, whole looks and the buttons' order. */
class OwnLooksTest {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val mine = SavedTheme("Møøn & sun", ThemeColours(0xFF101010, 0xFF181818, 0xFF202020, 0xFFEEEEEE, 0xFFAAAAAA, 0xFF00FF88))

    @Test
    fun `a settings file from before any of it opens as it always did`() {
        val older = json.decodeFromString<NoctoriumPreferences>("""{"theme":"NORD","lyrics":{"size":"LARGE"},"visualiser":"BARS","homeLayout":"CLASSIC"}""")
        assertEquals(ThemeMode.ONE, older.dayAndNight.mode)
        assertEquals(ThemePreset.NORD, older.theme)
        assertEquals(LyricsLook(size = LyricsSize.LARGE), older.lyrics)
        assertFalse(older.pageBackdrop.shown)
        assertEquals(LikeIcon.HEART, older.likeIcon)
        assertEquals(ButtonShape.ROUND, older.buttonShape)
        assertTrue(older.playerButtonOrder.isEmpty() && older.savedThemes.isEmpty() && older.savedLooks.isEmpty())
        val later = json.decodeFromString<NoctoriumPreferences>("""{"playerButtonOrder":["VOLUME","TELEPORT","LIKE"],"likeIcon":"FLAME","homeLayout":"CAROUSEL","visualiser":"LASER","dayAndNight":{"mode":"MOON"}}""")
        assertEquals(listOf(PlayerButton.VOLUME, PlayerButton.LIKE), later.playerButtonOrder)
        assertEquals(LikeIcon.HEART, later.likeIcon)
        assertEquals(HomeLayout.CLASSIC, later.homeLayout)
        assertEquals(ThemeMode.ONE, later.dayAndNight.mode)
    }

    @Test
    fun `the day turns by the clock, over midnight too, and with the system only where it says`() {
        val clock = DayAndNight(ThemeMode.CLOCK, ThemePreset.NOCTORIUM_PAPER, ThemePreset.NORD, dayStarts = 7 * 60, nightStarts = 20 * 60)
        assertEquals(ThemePreset.NORD, clock.due(6 * 60 + 59, null))
        assertEquals(ThemePreset.NOCTORIUM_PAPER, clock.due(7 * 60, null))
        assertEquals(ThemePreset.NOCTORIUM_PAPER, clock.due(20 * 60 - 1, null))
        assertEquals(ThemePreset.NORD, clock.due(20 * 60, null))
        val owl = clock.copy(dayStarts = 18 * 60, nightStarts = 4 * 60)
        assertTrue(owl.isDay(23 * 60) && owl.isDay(60) && !owl.isDay(12 * 60))
        val system = clock.copy(mode = ThemeMode.SYSTEM)
        assertNull(system.due(0, null), "a system that does not say changes nothing")
        assertEquals(ThemePreset.NORD, system.due(12 * 60, systemDark = true))
        assertNull(clock.copy(mode = ThemeMode.ONE).due(0, true))
        assertEquals(ThemePreset.DRACULA, clock.picked(ThemePreset.DRACULA, 23 * 60, null).night, "picked at night, it is the night's")
        assertEquals(ThemePreset.NORD, clock.picked(ThemePreset.DRACULA, 12 * 60, null).night)
    }

    @Test
    fun `a theme's code comes back as it was, however it was pasted`() {
        val code = ThemeCode.write(mine)
        assertTrue(code.startsWith("NOCT1-"))
        assertEquals(mine, ThemeCode.read(code))
        assertEquals(mine, ThemeCode.read("  " + code.chunked(20).joinToString("\n") + " "))
        // The web player's and Rust's tests hold the same line, so the three agree.
        assertEquals("NOCT1-ABAQEBgYGCAgIO7u7qqqqgD_iE1pbmW4pg", ThemeCode.write(SavedTheme("Mine", mine.colours)))
    }

    @Test
    fun `what is not a theme's code is nothing, and a code cannot lie about being light`() {
        val code = ThemeCode.write(mine)
        listOf("", "NOCT1-", "hello", code.dropLast(1), code.replace("NOCT1", "NOCT2"), code + "AAAA", "NOCT1-" + "A".repeat(500), "NOCT1-!!!!", code.lowercase())
            .forEach { assertNull(ThemeCode.read(it), "read '$it'") }
        // One letter wrong anywhere is noticed.
        for (i in ThemeCode.PREFIX.length until code.length) {
            val other = if (code[i] == 'A') 'B' else 'A'
            val read = ThemeCode.read(code.substring(0, i) + other + code.substring(i + 1))
            assertTrue(read == null || read == mine, "a wrong letter at $i was read as $read")
        }
        assertFalse(ThemeCode.read(ThemeCode.write(mine.copy(colours = mine.colours.copy(light = true))))!!.colours.light)
        val loud = ThemeCode.read(ThemeCode.write(SavedTheme("  two\n lines\u0007 and far too long a name for anything  ", mine.colours)))!!
        assertTrue(loud.name.length <= SavedTheme.LONGEST_NAME && loud.name.none { it.isISOControl() }, loud.name)
        assertEquals("My theme", ThemeCode.read(ThemeCode.write(SavedTheme(" ", mine.colours)))!!.name)
    }

    @Test
    fun `hard to read is said`() {
        assertTrue(mine.colours.hardToRead().isEmpty())
        assertEquals(5, ThemeColours(0xFF111111, 0xFF111111, 0xFF111111, 0xFF222222, 0xFF222222, 0xFF121212).hardToRead().size)
    }

    @Test
    fun `a picture is never so clear that the writing on it is lost`() {
        assertEquals(PageBackdrop("p", PageBackdrop.MOST_BLUR, PageBackdrop.LEAST_DIM), PageBackdrop("p", 400, 0).within())
        assertEquals(95, PageBackdrop("p", -3, 200).within().dim)
    }

    @Test
    fun `buttons keep the order they are given, and ones it says nothing of stay behind`() {
        val bar = listOf(PlayerButton.LIKE, PlayerButton.QUEUE, PlayerButton.VOLUME)
        assertEquals(bar, bar.inOrder(emptyList()))
        assertEquals(listOf(PlayerButton.VOLUME, PlayerButton.LIKE, PlayerButton.QUEUE), bar.inOrder(listOf(PlayerButton.VOLUME, PlayerButton.SPEED)))
        val moved = movedButton(emptyList(), PlayerButton.VOLUME, -1)
        assertEquals(PlayerButton.entries.toSet(), moved.toSet())
        assertEquals(PlayerButton.entries.indexOf(PlayerButton.VOLUME) - 1, moved.indexOf(PlayerButton.VOLUME))
        assertEquals(PlayerButton.SHUFFLE, movedButton(emptyList(), PlayerButton.SHUFFLE, -5).first())
    }

    @Test
    fun `a look is put on, undone to exactly what it was, and carries nothing of the listener's`() {
        val before = NoctoriumPreferences(
            profileName = "Somebody", theme = ThemePreset.CUSTOM, customTheme = mine.colours, exportFolder = "C:/secret", spotifyClientId = "key",
            dayAndNight = DayAndNight(ThemeMode.CLOCK), pageBackdrop = PageBackdrop("C:/me.png"),
        )
        WholeLook.BUILT_IN.forEach { look ->
            val wearing = before.wearing(look)
            assertEquals(look.theme, wearing.theme)
            assertEquals(ThemeMode.ONE, wearing.dayAndNight.mode, "nightfall does not take a look off")
            assertEquals(before, wearing.withoutLook(), look.name)
        }
        assertEquals(WholeLook.BUILT_IN.size, WholeLook.BUILT_IN.map { it.name }.distinct().size)
        val file = WholeLook.write(before.asLook("Mine"))
        listOf("Somebody", "secret", "key", "me.png").forEach { assertFalse(it in file, "$it is in the file") }
        assertEquals(before.asLook("Mine"), WholeLook.read(file))
        assertEquals(before, json.decodeFromString<NoctoriumPreferences>(json.encodeToString(NoctoriumPreferences.serializer(), before)))
        assertNotNull(json.decodeFromString<NoctoriumPreferences>(json.encodeToString(NoctoriumPreferences.serializer(), before.wearing(WholeLook.BUILT_IN[0]))).lookBefore)
    }

    @Test
    fun `a file that is not a look is nothing, and one that asks too much gives what it may`() {
        listOf("", "{}", "[]", "not json", """{"noctoriumLook":2,"look":{"name":"x"}}""", """{"noctoriumLook":1}""", "x".repeat(100_000))
            .forEach { assertNull(WholeLook.read(it), "read ${it.take(40)}") }
        val odd = WholeLook.read("""{"noctoriumLook":1,"look":{"name":"a\nb","theme":"SHADOW","seekBar":"LASER","customAccent":1,"future":{"x":1}}}""")!!
        assertEquals("ab", odd.name)
        assertNull(odd.theme, "a secret theme is not given away by a file")
        assertNull(odd.seekBar)
        assertEquals(0xFF000001, odd.customAccent)
        assertNull(WholeLook.read("""{"noctoriumLook":1,"look":{"name":"x","theme":"CUSTOM"}}""")!!.theme, "its own colours, without the colours")
    }

    @Test
    fun `every new visualiser is drawn from the sound or not at all`() {
        VisualiserStyle.entries.forEach { style ->
            assertEquals(VisualiserStyle.OFF, style.shownWith(app.noctorium.playback.AudioAnalysisKind.NONE))
            if (style != VisualiserStyle.OFF) {
                val levels = style.shownWith(app.noctorium.playback.AudioAnalysisKind.LEVELS)
                assertEquals(VisualiserStyle.LEVEL_METER, levels)
                assertEquals(style, style.shownWith(app.noctorium.playback.AudioAnalysisKind.SPECTRUM))
            }
        }
        assertEquals(SeekBar.CASSETTE_HUB_DP.toFloat(), SeekBar.reelRadius(0f))
        assertEquals(SeekBar.CASSETTE_REEL_DP.toFloat(), SeekBar.reelRadius(1f))
    }
}