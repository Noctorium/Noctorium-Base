package app.noctorium.settings

import kotlinx.serialization.json.Json
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ThemesTest {

    @Test
    fun `every shipped theme is readable`() {
        ThemePreset.entries.filter { it != ThemePreset.CUSTOM }.forEach { preset ->
            val colours = preset.colours ?: error("${preset.name} has no colours")
            val text = contrastRatio(colours.text, colours.background)
            val textOnCard = contrastRatio(colours.text, colours.card)
            val subtext = contrastRatio(colours.subtext, colours.background)
            // 4.5 is WCAG's floor for body text, 3 for larger or secondary writing.
            assertTrue(text >= 4.5, "${preset.name}: text on background is ${"%.1f".format(text)}")
            assertTrue(textOnCard >= 4.5, "${preset.name}: text on card is ${"%.1f".format(textOnCard)}")
            assertTrue(subtext >= 3.0, "${preset.name}: subtext on background is ${"%.1f".format(subtext)}")
            // A light theme has a bright page and a dark theme a dark one, whatever it says about itself.
            val brightPage = contrastRatio(0xFF000000, colours.background) > contrastRatio(0xFFFFFFFF, colours.background)
            assertEquals(colours.light, brightPage, "${preset.name} says light=${colours.light} but its page disagrees")
        }
    }

    @Test
    fun `High contrast is as much as there is, and a theme's accent can be told from its page`() {
        val most = ThemePreset.NOCTORIUM_CONTRAST.colours!!
        listOf(most.background, most.panel, most.card).forEach { page ->
            listOf(most.text, most.subtext, most.accent).forEach { assertTrue(contrastRatio(it, page) >= 7.0, "${it.toHexColour()} on ${page.toHexColour()}") }
        }
        // Newer themes than the rule keep it on the page; every one can be told from it.
        offeredThemes.mapNotNull { preset -> preset.colours?.let { preset to it } }.forEach { (preset, c) ->
            assertTrue(contrastRatio(c.accent, c.background) >= 3.0, "${preset.name}: accent on the page is ${contrastRatio(c.accent, c.background)}")
        }
    }

    @Test
    fun `the crimson themes are pure black pages with a red accent`() {
        val crimson = ThemePreset.entries.filter { it.family == "Crimson" }
        assertEquals(3, crimson.size)
        crimson.forEach { preset ->
            val colours = preset.colours ?: error("${preset.name} has no colours")
            assertEquals(0xFF000000, colours.background, "${preset.name}: an OLED page is black")
            val red = (colours.accent shr 16) and 0xFF
            val green = (colours.accent shr 8) and 0xFF
            val blue = colours.accent and 0xFF
            assertTrue(red > 2 * green && red > 2 * blue, "${preset.name}: ${colours.accent.toHexColour()} is not red")
        }
        assertEquals(3, crimson.map { it.colours }.distinct().size, "three reds, not one under three names")
    }

    @Test
    fun `the Windows themes have their system colours, and only Noctorium 98 is dark`() {
        val windows = ThemePreset.entries.filter { it.family == "Windows" }
        assertEquals(listOf(ThemePreset.WINDOWS_98, ThemePreset.WINDOWS_98_NOCTORIUM, ThemePreset.WINDOWS_XP), windows)
        assertEquals(0xFFC0C0C0, ThemePreset.WINDOWS_98.colours?.background, "98's window face")
        assertEquals(0xFF000080, ThemePreset.WINDOWS_98.colours?.accent, "98's title bar")
        assertEquals(0xFFECE9D8, ThemePreset.WINDOWS_XP.colours?.background, "Luna's window face")
        assertEquals(0xFFB47CFF, ThemePreset.WINDOWS_98_NOCTORIUM.colours?.accent, "Noctorium's own accent")
        assertEquals(
            listOf(ThemePreset.WINDOWS_98_NOCTORIUM),
            windows.filter { it.colours?.light == false },
        )
        // The accent is also a colour for links and highlights on the page, so it has to read there too.
        windows.forEach { preset ->
            val colours = preset.colours!!
            assertTrue(contrastRatio(colours.accent, colours.background) >= 4.5, "${preset.name}: accent on the page")
        }
    }

    @Test
    fun `Glass is an ordinary theme, offered with the others, and the only see-through one`() {
        assertTrue(ThemePreset.GLASS in offeredThemes, "Glass is in the list, not behind a code")
        assertEquals(false, ThemePreset.GLASS.hidden)
        assertEquals("Glass", ThemePreset.GLASS.family)
        assertEquals(ThemeSkin.STANDARD, ThemePreset.GLASS.skin)
        assertEquals(listOf(ThemePreset.GLASS), ThemePreset.entries.filter { it.seeThrough })
        // Where a window cannot be see-through it is these colours, so they make a whole dark theme of their own.
        val colours = ThemePreset.GLASS.colours!!
        assertEquals(false, colours.light)
        assertTrue(contrastRatio(colours.accent, colours.background) >= 4.5, "accent on the page")
        listOf(colours.background, colours.panel, colours.card).forEach { assertEquals(0xFF, (it ushr 24).toInt(), "opaque: the players glaze it") }
        assertTrue(NoctoriumPreferences(theme = ThemePreset.GLASS).seeThrough)
        assertEquals(false, NoctoriumPreferences(theme = ThemePreset.NOCTORIUM_NIGHT).seeThrough)
        assertEquals(false, NoctoriumPreferences(theme = ThemePreset.CUSTOM).seeThrough)
    }

    @Test
    fun `a saved Glass choice reads back as Glass`() {
        val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
        assertEquals(ThemePreset.GLASS, json.decodeFromString<NoctoriumPreferences>("""{"theme":"GLASS"}""").theme)
    }

    @Test
    fun `the accent in force follows the choice`() {
        val mocha = NoctoriumPreferences(theme = ThemePreset.CATPPUCCIN_MOCHA)
        assertEquals(0xFFCBA6F7, mocha.resolvedAccent(artworkArgb = null))
        assertEquals(0xFFB47CFF, mocha.copy(accent = AccentPreset.VIOLET).resolvedAccent(artworkArgb = 0xFF123456))
        assertEquals(0xFF123456, mocha.copy(accent = AccentPreset.ARTWORK).resolvedAccent(artworkArgb = 0xFF123456))
        assertEquals(0xFFCBA6F7, mocha.copy(accent = AccentPreset.ARTWORK).resolvedAccent(artworkArgb = null))
    }

    @Test
    fun `custom colours are the ones in force only when the theme is custom`() {
        val mine = ThemeColours(0xFF101010, 0xFF181818, 0xFF202020, 0xFFEEEEEE, 0xFFAAAAAA, 0xFF00FF88)
        assertEquals(mine, NoctoriumPreferences(theme = ThemePreset.CUSTOM, customTheme = mine).themeColours())
        assertEquals(ThemePreset.NORD.colours, NoctoriumPreferences(theme = ThemePreset.NORD, customTheme = mine).themeColours())
    }

    @Test
    fun `hex colours are read forgivingly and written back the same`() {
        assertEquals(0xFFB47CFF, parseHexColour("#b47cff"))
        assertEquals(0xFFB47CFF, parseHexColour("B47CFF"))
        assertEquals(0xFFB47CFF, parseHexColour(" #80B47CFF "), "an alpha in front is ignored: themes are opaque")
        assertNull(parseHexColour("#B47CF"))
        assertNull(parseHexColour("#GGGGGG"))
        assertNull(parseHexColour(""))
        assertEquals("#B47CFF", 0xFFB47CFF.toHexColour())
        assertEquals("#000000", 0xFF000000.toHexColour())
    }

    @Test
    fun `soft dark from before there were themes becomes Dusk, once`() {
        val old = NoctoriumPreferences(backgroundDepth = BackgroundDepth.DARK)
        val migrated = old.migrated()
        assertEquals(ThemePreset.NOCTORIUM_DUSK, migrated.theme)
        assertEquals(BackgroundDepth.AMOLED, migrated.backgroundDepth)
        // Somebody who then picks Night keeps Night on the next load.
        assertEquals(ThemePreset.NOCTORIUM_NIGHT, migrated.copy(theme = ThemePreset.NOCTORIUM_NIGHT).migrated().theme)
        // And a chosen theme is never overridden by the old field.
        assertEquals(ThemePreset.NORD, NoctoriumPreferences(theme = ThemePreset.NORD, backgroundDepth = BackgroundDepth.DARK).migrated().theme)
    }

    @Test
    fun `only the Windows themes are more than colours, and the listener's own are only colours`() {
        assertEquals(
            mapOf(
                ThemePreset.WINDOWS_98 to ThemeSkin.WINDOWS_98,
                ThemePreset.WINDOWS_98_NOCTORIUM to ThemeSkin.WINDOWS_98,
                ThemePreset.WINDOWS_XP to ThemeSkin.WINDOWS_XP,
            ),
            ThemePreset.entries.filter { it.skin != ThemeSkin.STANDARD }.associateWith { it.skin },
        )
        assertEquals(ThemeSkin.STANDARD, NoctoriumPreferences(theme = ThemePreset.CUSTOM).themeSkin)
        assertEquals(ThemeSkin.WINDOWS_98, NoctoriumPreferences(theme = ThemePreset.WINDOWS_98).themeSkin)
    }

    /** The skins and the six colours are two descriptions of one look, and must not drift apart. */
    @Test
    fun `the skins' system colours agree with the themes' own`() {
        val ninetyEight = ThemePreset.WINDOWS_98.colours!!
        assertEquals(Windows98Colours.FACE, ninetyEight.background)
        assertEquals(Windows98Colours.TITLE, ninetyEight.accent)
        assertEquals(Windows98Colours.WINDOW, ninetyEight.card)
        assertEquals(WindowsXpColours.FACE, ThemePreset.WINDOWS_XP.colours!!.background)
        // Each 98 theme's page is its palette's face and its cards are its palette's lists.
        listOf(ThemePreset.WINDOWS_98, ThemePreset.WINDOWS_98_NOCTORIUM).forEach { preset ->
            assertEquals(preset.windows98Palette.face, preset.colours!!.background, "${preset.name}: the page is the face")
            assertEquals(preset.windows98Palette.window, preset.colours!!.card, "${preset.name}: a card is a list")
        }
    }

    @Test
    fun `the 98 skin is drawn in Noctorium's colours only for Noctorium 98`() {
        assertEquals(Windows98Palette.NOCTORIUM, ThemePreset.WINDOWS_98_NOCTORIUM.windows98Palette)
        assertEquals(Windows98Palette.STANDARD, ThemePreset.WINDOWS_98.windows98Palette)
        assertEquals(Windows98Palette.STANDARD, NoctoriumPreferences(theme = ThemePreset.NORD).windows98Palette)
        assertEquals(Windows98Palette.NOCTORIUM, NoctoriumPreferences(theme = ThemePreset.WINDOWS_98_NOCTORIUM).windows98Palette)
        // The standard palette is 98's own numbers, not a copy that could drift from them.
        assertEquals(Windows98Colours.FACE, Windows98Palette.STANDARD.face)
        assertEquals(Windows98Colours.DESKTOP, Windows98Palette.STANDARD.desktop)
        assertEquals(false, Windows98Palette.STANDARD.dark)
        assertEquals(true, Windows98Palette.NOCTORIUM.dark)
    }

    /** How bright a colour is, as its contrast against black: rising with its luminance, so fine for comparing. */
    private fun luminance(argb: Long) = contrastRatio(argb, 0xFF000000)

    /** A bevel reads as raised only when its top-left edges are lighter than the face and its bottom-right darker. */
    @Test
    fun `both 98 palettes light their bevels from the top left`() {
        listOf(Windows98Palette.STANDARD, Windows98Palette.NOCTORIUM).forEach { palette ->
            val face = luminance(palette.face)
            assertTrue(luminance(palette.highlight) > luminance(palette.light), "highlight brighter than light")
            assertTrue(luminance(palette.light) >= face, "light no darker than the face")
            assertTrue(luminance(palette.shadow) < face, "shadow darker than the face")
            assertTrue(luminance(palette.darkShadow) <= luminance(palette.shadow), "dark shadow the darkest")
        }
    }

    @Test
    fun `writing on Noctorium 98 can be read`() {
        val night = Windows98Palette.NOCTORIUM
        listOf(
            night.titleText to night.title,
            night.titleText to night.titleEnd,
            night.selectionText to night.selection,
            night.text to night.face,
            night.text to night.window,
            night.text to night.tooltip,
        ).forEach { (text, behind) ->
            assertTrue(contrastRatio(text, behind) >= 3.0, "%08X on %08X".format(text, behind))
        }
        // Grey writing is meant to look unusable, but it should still be there.
        assertTrue(contrastRatio(night.greyText, night.face) >= 2.5)
    }

    @Test
    fun `writing on the skins' title bars, selections and buttons can be read`() {
        listOf(
            Windows98Colours.TITLE_TEXT to Windows98Colours.TITLE,
            Windows98Colours.TITLE_TEXT to Windows98Colours.TITLE_END,
            Windows98Colours.SELECTION_TEXT to Windows98Colours.SELECTION,
            Windows98Colours.TEXT to Windows98Colours.FACE,
            Windows98Colours.TEXT to Windows98Colours.TOOLTIP,
            WindowsXpColours.TITLE_TEXT to WindowsXpColours.TITLE,
            WindowsXpColours.SELECTION_TEXT to WindowsXpColours.SELECTION,
            WindowsXpColours.TEXT to WindowsXpColours.FACE,
            WindowsXpColours.TEXT to WindowsXpColours.BUTTON_FOOT,
            WindowsXpColours.TASK_PANEL_TITLE to WindowsXpColours.TASK_PANEL,
            WindowsXpColours.GROUP_TITLE to WindowsXpColours.FACE,
        ).forEach { (text, behind) ->
            assertTrue(contrastRatio(text, behind) >= 3.0, "%08X on %08X".format(text, behind))
        }
    }

    @Test
    fun `the Glow themes come after the palettes and before the Windows ones, each with its light`() {
        val glow = listOf(ThemePreset.AFTERGLOW, ThemePreset.CINDER, ThemePreset.VELVET, ThemePreset.SMOKE)
        val coloured = listOf(ThemePreset.AURORA, ThemePreset.EMBER, ThemePreset.LAGOON, ThemePreset.NEBULA)
        assertEquals(glow + coloured, ThemePreset.entries.filter { it.family == "Glow" })
        assertEquals(ThemePreset.SOLARIZED_LIGHT.ordinal + 1, ThemePreset.AFTERGLOW.ordinal)
        assertEquals(ThemePreset.SMOKE.ordinal + 1, ThemePreset.AURORA.ordinal)
        assertEquals(ThemePreset.NEBULA.ordinal + 1, ThemePreset.WINDOWS_98.ordinal)
        assertEquals(ThemePreset.CUSTOM, ThemePreset.entries.last())
        assertEquals(listOf("Afterglow", "Cinder", "Velvet", "Smoke"), glow.map { it.displayName })

        val afterglow = ThemePreset.AFTERGLOW.glow!!
        assertTrue(afterglow.followsArtwork, "Afterglow's light is the cover's")
        assertEquals(GlowPlacement.ARTWORK, afterglow.placement)
        val cinder = ThemePreset.CINDER.glow!!
        assertEquals(false, cinder.followsArtwork, "Cinder holds its red still")
        assertEquals(GlowPlacement.ARTWORK, cinder.placement)
        assertEquals(afterglow.colour, cinder.colour, "Cinder is Afterglow's fallback, held")
        listOf(ThemePreset.VELVET, ThemePreset.SMOKE).forEach { preset ->
            assertEquals(GlowPlacement.TOP, preset.glow?.placement, "${preset.name}: a band across the top")
            assertEquals(false, preset.glow?.followsArtwork)
        }
        // Velvet's light is plum and Smoke's has no colour in it at all.
        val plum = ThemePreset.VELVET.glow!!.colour
        assertTrue(((plum shr 16) and 0xFF) > (plum and 0xFF) && (plum and 0xFF) > ((plum shr 8) and 0xFF), "Velvet: ${plum.toHexColour()}")
        val smoke = ThemePreset.SMOKE.glow!!.colour
        assertEquals(setOf(smoke and 0xFF), setOf((smoke shr 16) and 0xFF, (smoke shr 8) and 0xFF, smoke and 0xFF), "Smoke is a grey")
        // Afterglow and Cinder are one page and Velvet and Smoke another; only the light and Cinder's accent differ.
        assertEquals(ThemePreset.AFTERGLOW.colours!!.copy(accent = 0), ThemePreset.CINDER.colours!!.copy(accent = 0))
        assertEquals(ThemePreset.VELVET.colours, ThemePreset.SMOKE.colours)
    }

    @Test
    fun `no theme but the Glow ones has a light, and the listener's own colours have none`() {
        assertEquals(
            ThemePreset.entries.filter { it.family == "Glow" },
            ThemePreset.entries.filter { it.glow != null && !it.hidden },
        )
        assertNull(NoctoriumPreferences(theme = ThemePreset.CUSTOM).themeGlow)
        assertNull(NoctoriumPreferences().themeGlow, "Night, the default, is as it was")
        assertEquals(ThemePreset.VELVET.glow, NoctoriumPreferences(theme = ThemePreset.VELVET).themeGlow)
    }

    @Test
    fun `the Glow themes' writing reads on the page, on a card and on the accent`() {
        ThemePreset.entries.filter { it.family == "Glow" }.forEach { preset ->
            val colours = preset.colours!!
            listOf(
                "text on the page" to contrastRatio(colours.text, colours.background),
                "text on a card" to contrastRatio(colours.text, colours.card),
                "text on a panel" to contrastRatio(colours.text, colours.panel),
                "subtext on the page" to contrastRatio(colours.subtext, colours.background),
                "subtext on a card" to contrastRatio(colours.subtext, colours.card),
                "writing on the accent" to contrastRatio(colours.onAccent, colours.accent),
            ).forEach { (what, ratio) -> assertTrue(ratio >= 4.5, "${preset.name}: $what is ${"%.2f".format(ratio)}") }
            // The accent is a slider's fill and a chosen tab's colour on the page as well as a button's face.
            assertTrue(contrastRatio(colours.accent, colours.background) >= 4.0, "${preset.name}: the accent on the page")
        }
    }

    @Test
    fun `writing on the accent is dark on a white one and white on a deep one`() {
        assertEquals(0xFF292929, onAccent(0xFFFFFFFF), "a white button's label is near-black")
        assertEquals(0xFFFFFFFF, onAccent(0xFFD93826), "Cinder's red keeps a white label")
        assertEquals(0xFFFFFFFF, onAccent(0xFF000080), "98's navy")
        // The sums the players already did, so a theme that was right before is the same now: the accent
        // taken 84% of the way to black on a bright one, white on the rest.
        assertEquals(0xFF0F241C, onAccent(AccentPreset.MINT.argb!!))
        assertEquals(0xFFFFFFFF, onAccent(ThemePreset.NOCTORIUM_NIGHT.colours!!.accent))
        assertEquals(onAccent(ThemePreset.VELVET.colours!!.accent), ThemePreset.VELVET.colours!!.onAccent)
        listOf(ThemePreset.AFTERGLOW, ThemePreset.VELVET, ThemePreset.SMOKE).forEach { preset ->
            val colours = preset.colours!!
            assertTrue(contrastRatio(colours.onAccent, colours.accent) >= 12.0, "${preset.name}: dark on white, plainly")
        }
    }

    @Test
    fun `a Glow theme is kept by name, and a theme from a later version costs that choice and nothing else`() {
        val directory = Files.createTempDirectory("noctorium-glow-themes")
        try {
            val file = directory.resolve("settings.json")
            val repository = SettingsRepository(file)
            ThemePreset.entries.filter { it.family == "Glow" }.forEach { preset ->
                repository.save(NoctoriumPreferences(profileName = "Kept", theme = preset, accent = AccentPreset.ARTWORK))
                assertTrue("\"${preset.name}\"" in Files.readString(file), "${preset.name} is written by its name")
                val reread = repository.load()
                assertEquals(preset, reread.theme)
                assertEquals(AccentPreset.ARTWORK, reread.accent)
            }

            // What an older build finds when a newer one has saved a theme it has never heard of.
            Files.writeString(file, """{"profileName":"Kept","theme":"NOT_YET_MADE","accent":"MINT","cardSize":"LARGE"}""")
            val older = repository.load()
            assertEquals("Kept", older.profileName, "the rest of the file was thrown away")
            assertEquals(ThemePreset.NOCTORIUM_NIGHT, older.theme)
            assertEquals(AccentPreset.MINT, older.accent)
            assertEquals(CardSize.LARGE, older.cardSize)
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun `a settings file from before themes still reads, with the default theme`() {
        val json = Json { ignoreUnknownKeys = true }
        val preferences = json.decodeFromString<NoctoriumPreferences>("""{"accent":"MAGENTA","backgroundDepth":"AMOLED"}""")
        assertEquals(ThemePreset.NOCTORIUM_NIGHT, preferences.theme)
        assertEquals(AccentPreset.MAGENTA, preferences.accent)
        val again = json.decodeFromString<NoctoriumPreferences>(json.encodeToString(preferences.copy(theme = ThemePreset.ROSE_PINE)))
        assertEquals(ThemePreset.ROSE_PINE, again.theme)
    }

    @Test
    fun `the secret theme is in no list of themes, but is kept like any once it is chosen`() {
        assertTrue(ThemePreset.SHADOW.hidden)
        // The seasons' own themes are hidden too: a season puts them on, no list offers them.
        assertEquals(listOf(ThemePreset.SHADOW, ThemePreset.SHADOW_CHAOS) + Seasons.THEMES, ThemePreset.entries.filter { it.hidden })
        assertTrue(ThemePreset.SHADOW !in offeredThemes)
        assertTrue(ThemePreset.SHADOW_CHAOS !in offeredThemes)
        assertEquals(ThemePreset.entries.count { !it.hidden }, offeredThemes.size)
        assertEquals(ThemePreset.CUSTOM, offeredThemes.last())

        val directory = Files.createTempDirectory("noctorium-secret-theme")
        try {
            val repository = SettingsRepository(directory.resolve("settings.json"))
            repository.save(NoctoriumPreferences(theme = ThemePreset.SHADOW_CHAOS, shadowPicture = "C:/somewhere/mine.png"))
            val reread = repository.load()
            assertEquals(ThemePreset.SHADOW_CHAOS, reread.theme)
            assertEquals("C:/somewhere/mine.png", reread.shadowPicture)
        } finally {
            directory.toFile().deleteRecursively()
        }
        assertEquals("", NoctoriumPreferences().shadowPicture, "no picture until one is given")
    }
}
