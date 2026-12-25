package app.noctorium.language

import app.noctorium.domain.counted
import app.noctorium.domain.pluralTracks
import app.noctorium.settings.FontChoice
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LanguageTest {
    private val russian = Languages.read(Language.RUSSIAN)
    private val holes = Regex("""\{\d\}""")

    @AfterTest
    fun back() = Languages.use(Language.ENGLISH)

    @Test
    fun `every Russian text keeps what is put into the English one`() {
        assertTrue(russian.size > 4000, "only ${russian.size} texts were read")
        russian.forEach { (english, text) ->
            val wanted = holes.findAll(english).map { it.value }.toSet()
            text.split('¦').forEach { form ->
                val has = holes.findAll(form).map { it.value }.toSet()
                // Hours are written two ways, and each language keeps the one it uses.
                if (english != "{0} am" && english != "{0} pm") assertTrue(has == wanted || (has + "{0}") == wanted && "¦" in text, "\"$english\" -> \"$form\"")
            }
            assertTrue(text.isNotBlank() && text.split('¦').size in setOf(1, 3), english)
            assertEquals(english.takeLastWhile { it == ' ' }, text.takeLastWhile { it == ' ' }, english)
        }
    }

    @Test
    fun `Russian counts in its three forms`() {
        Languages.use(Language.RUSSIAN)
        assertEquals(
            listOf("1 песня", "2 песни", "5 песен", "11 песен", "14 песен", "21 песня", "104 песни", "111 песен", "0 песен"),
            listOf(1, 2, 5, 11, 14, 21, 104, 111, 0).map(::pluralTracks),
        )
        assertEquals("22 плейлиста", counted(22, "playlist"))
        Languages.use(Language.ENGLISH)
        assertEquals(listOf("1 track", "21 tracks"), listOf(1, 21).map(::pluralTracks))
        assertEquals("1 entry", counted(1, "entry", "entries"))
        assertEquals("3 entries", counted(3, "entry", "entries"))
    }

    @Test
    fun `a text without a translation stays in English, and a value is never read as one`() {
        Languages.use(Language.RUSSIAN)
        assertEquals("Nobody wrote this, 3", t("Nobody wrote this, {0}", 3))
        // A song may be called anything, holes and all.
        assertEquals("Играет: Home {0} ¦", t("Playing {0}", "Home {0} ¦"))
    }

    @Test
    fun `System is the machine's language where Noctorium has it, and English where not`() {
        assertEquals(Language.RUSSIAN, Language.SYSTEM.chosen(Locale.forLanguageTag("ru-RU")))
        assertEquals(Language.ENGLISH, Language.SYSTEM.chosen(Locale.FRANCE))
        assertEquals(Language.ENGLISH, Language.ENGLISH.chosen(Locale.forLanguageTag("ru")))
    }

    @Test
    fun `whatever typeface is chosen, Russian is drawn in one that has its letters`() {
        fun has(font: FontChoice) = javaClass.classLoader.getResourceAsStream(font.regularFile!!)!!
            .use { java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT, it) }.canDisplayUpTo("АБЯЁЖЩЪЫабяёжщъы«»—") < 0
        FontChoice.entries.filter { it.builtIn }.forEach { font ->
            assertTrue(has(font.inRussian), "$font")
            assertEquals(has(font), font.inRussian == font, "$font")
        }
        Languages.use(Language.RUSSIAN)
        assertEquals(FontChoice.MANROPE, FontChoice.POPPINS.drawn)
        Languages.use(Language.ENGLISH)
        assertEquals(FontChoice.POPPINS, FontChoice.POPPINS.drawn)
    }
}
