package app.noctorium.settings

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VolumeLookTest {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    @Test
    fun `a settings file from before it opens as it always did`() {
        val older = json.decodeFromString<NoctoriumPreferences>("""{"profileName":"Kept"}""")
        assertEquals(VolumeLook(), older.volumeLook)
        assertEquals(VolumeShape.CARD, older.volumeLook.shape)
        assertEquals(VolumeStyle.THEME, older.volumeLook.style)
        assertEquals(VolumeOpens.CLICK, older.volumeLook.opens)
    }

    @Test
    fun `every choice survives being written and read back, and a later version's costs only itself`() {
        val chosen = NoctoriumPreferences(volumeLook = VolumeLook(VolumeShape.DIAL, VolumeStyle.GLASS, VolumeOpens.HOVER, percentage = false, mute = false, boost = false, speed = true, quickLevels = true, scroll = false, step = 2))
        assertEquals(chosen, json.decodeFromString<NoctoriumPreferences>(json.encodeToString(NoctoriumPreferences.serializer(), chosen)))
        val later = json.decodeFromString<NoctoriumPreferences>("""{"volumeLook":{"shape":"HOLOGRAM","style":"NEON","step":7}}""").volumeLook
        assertEquals(VolumeShape.CARD, later.shape)
        assertEquals(VolumeStyle.NEON, later.style)
        assertEquals(.55f, later.stepped(.5f, 1), "a step it does not know is five")
    }

    @Test
    fun `what is put away comes back while it is on`() {
        val bare = VolumeLook(mute = false, boost = false)
        assertFalse(bare.showsMute(muted = false))
        assertTrue(bare.showsMute(muted = true))
        assertFalse(bare.showsBoost(boosted = false))
        assertTrue(bare.showsBoost(boosted = true))
    }

    @Test
    fun `a step lands on whole percentages and stays within them`() {
        val look = VolumeLook(step = 10)
        assertEquals(.82f, look.stepped(.72f, 1))
        assertEquals(1f, look.stepped(.95f, 1))
        assertEquals(0f, look.stepped(.04f, -1))
        assertEquals(.5f, look.stepped(.8f, -3))
        var volume = 0f
        repeat(100) { volume = VolumeLook(step = 1).stepped(volume, 1) }
        assertEquals(1f, volume)
    }

    @Test
    fun `every style reads in every theme, whatever the cover`() {
        val covers = listOf(null, 0xFF000000, 0xFFFFFFFF, 0xFF101010, 0xFFFFFF00, 0xFF0000FF, 0xFF808080)
        ThemePreset.entries.mapNotNull { it.colours }.forEach { theme ->
            VolumeStyle.entries.forEach { style ->
                covers.forEach { cover ->
                    val c = style.colours(theme, theme.accent, cover)
                    assertTrue(contrastRatio(c.text, c.face) >= 4.5, "$style text on ${c.face.toHexColour()}: ${contrastRatio(c.text, c.face)}")
                    assertTrue(contrastRatio(c.quiet, c.face) >= 3.0, "$style quiet on ${c.face.toHexColour()}: ${contrastRatio(c.quiet, c.face)}")
                    if (style != VolumeStyle.THEME && style != VolumeStyle.GLASS) {
                        assertTrue(contrastRatio(c.lit, c.face) >= 3.0, "$style lit ${c.lit.toHexColour()} on ${c.face.toHexColour()}")
                    }
                }
            }
        }
    }
}