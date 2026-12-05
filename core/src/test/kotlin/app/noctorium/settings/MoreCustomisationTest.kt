package app.noctorium.settings

import app.noctorium.motion.Motion
import app.noctorium.sound.UiSound
import app.noctorium.sound.UiSounds
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MoreCustomisationTest {
    @Test
    fun `every built-in font has its files and licence`() {
        for (font in FontChoice.entries.filter { it.builtIn }) {
            for (file in listOfNotNull(font.regularFile, font.boldFile, font.licenceFile)) {
                assertNotNull(javaClass.classLoader.getResource(file), "$font: $file")
            }
            assertNotNull(font.family, "$font has no family")
        }
        assertEquals(15, FontChoice.entries.count { it.builtIn })
    }

    @Test
    fun `seasons start and end on their days`() {
        assertEquals(Season.WINTER, Seasons.seasonFor(LocalDate.of(2026, 12, 1)))
        assertEquals(Season.WINTER, Seasons.seasonFor(LocalDate.of(2027, 1, 6)))
        assertNull(Seasons.seasonFor(LocalDate.of(2027, 1, 7)))
        assertNull(Seasons.seasonFor(LocalDate.of(2026, 11, 30)))
        assertEquals(Season.HALLOWEEN, Seasons.seasonFor(LocalDate.of(2026, 10, 20)))
        assertNull(Seasons.seasonFor(LocalDate.of(2026, 10, 19)))
        assertEquals(Season.SPRING, Seasons.seasonFor(LocalDate.of(2026, 4, 30)))
        assertEquals(Season.SUMMER, Seasons.seasonFor(LocalDate.of(2026, 7, 1)))
        assertNull(Seasons.seasonFor(LocalDate.of(2026, 9, 1)))
        assertEquals(LocalDate.of(2027, 1, 6), Season.WINTER.lastDay(LocalDate.of(2026, 12, 5)))
        assertEquals(LocalDate.of(2027, 1, 6), Season.WINTER.lastDay(LocalDate.of(2027, 1, 2)))
    }

    @Test
    fun `the season's motion shows only while seasons are on and nothing else is chosen`() {
        val december = LocalDate.of(2026, 12, 5)
        assertEquals(PageMotion.NONE, NoctoriumPreferences().pageMotionNow(december))
        assertEquals(PageMotion.SNOW, NoctoriumPreferences(seasons = true).pageMotionNow(december))
        assertEquals(PageMotion.STARS, NoctoriumPreferences(seasons = true, pageMotion = PageMotion.STARS).pageMotionNow(december))
    }

    @Test
    fun `the sidebar keeps its order, Home cannot hide, and unknown names cost nothing`() {
        val look = SidebarLook(order = listOf("QUEUE", "GONE", "SEARCH"))
        assertEquals(listOf(SidebarItem.QUEUE, SidebarItem.SEARCH, SidebarItem.HOME), look.ordered().take(3))
        assertEquals(SidebarItem.entries.size, look.ordered().size)
        val moved = look.moved(SidebarItem.HOME, -1)
        assertEquals(listOf(SidebarItem.QUEUE, SidebarItem.HOME, SidebarItem.SEARCH), moved.ordered().take(3))
        assertEquals(moved, moved.moved(moved.ordered().last(), 1))
        assertTrue(SidebarItem.HOME in look.withHidden(SidebarItem.HOME, true).shown())
        assertTrue(look.withHidden(SidebarItem.QUEUE, true).isHidden(SidebarItem.QUEUE))
        assertFalse(SidebarItem.QUEUE in look.withHidden(SidebarItem.QUEUE, true).shown())
    }

    @Test
    fun `the motion is the same for the same moment, stays on the page, and is nothing when still`() {
        assertTrue(Motion.motes(PageMotion.NONE, 1234).isEmpty())
        for (motion in PageMotion.entries.filter { it != PageMotion.NONE }) {
            for (time in listOf(0L, 999L, 123_456_789L)) {
                val motes = Motion.motes(motion, time, seed = 7, beat = 1f)
                assertEquals(motes, Motion.motes(motion, time, seed = 7, beat = 1f))
                assertTrue(motes.isNotEmpty())
                for (mote in motes) {
                    assertTrue(mote.x in 0f..1f && mote.y in 0f..1f, "$motion $mote")
                    assertTrue(mote.alpha in 0f..1f && mote.radius > 0f, "$motion $mote")
                }
            }
            assertTrue(Motion.motes(motion, 0) != Motion.motes(motion, 2_000) || motion == PageMotion.NONE, "$motion moves")
        }
    }

    @Test
    fun `ui sounds are short, never clip, and none are quiet`() {
        for (pack in UiSoundPack.entries) for (sound in UiSound.entries) {
            val clip = UiSounds.clip(pack, sound)
            if (pack == UiSoundPack.NONE) {
                assertTrue(clip.isEmpty())
                continue
            }
            assertTrue(clip.isNotEmpty() && clip.size < UiSounds.SAMPLE_RATE * 2, "$pack $sound is ${clip.size}")
            assertTrue(clip.all { it in -1f..1f }, "$pack $sound clips")
            assertTrue(clip.any { kotlin.math.abs(it) > .05f }, "$pack $sound is silent")
            assertEquals(clip.size * 2, UiSounds.pcm16(clip, 50).size)
        }
        assertTrue(UiSounds.pcm16(UiSounds.clip(UiSoundPack.SOFT, UiSound.CLICK), 0).all { it == 0.toByte() })
    }
}
