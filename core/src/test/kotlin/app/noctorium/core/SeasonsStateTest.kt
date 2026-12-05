package app.noctorium.core

import app.noctorium.settings.ThemePreset
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SeasonsStateTest {
    @Test
    fun `a season puts its theme on and the listener's own back when it ends`() {
        AppStateHarness.state().use { state ->
            state.setTheme(ThemePreset.SMOKE)
            state.today = { LocalDate.of(2026, 12, 5) }
            state.setSeasons(true)
            assertEquals(ThemePreset.SEASON_WINTER, state.settings.value.preferences.theme)
            assertEquals("WINTER", state.settings.value.preferences.seasonApplied)

            state.today = { LocalDate.of(2027, 1, 7) }
            state.setSeasons(true)
            assertEquals(ThemePreset.SMOKE, state.settings.value.preferences.theme)
            assertNull(state.settings.value.preferences.seasonApplied)
        }
    }

    @Test
    fun `a theme chosen during a season stays after it`() {
        AppStateHarness.state().use { state ->
            state.setTheme(ThemePreset.SMOKE)
            state.today = { LocalDate.of(2026, 10, 25) }
            state.setSeasons(true)
            assertEquals(ThemePreset.SEASON_HALLOWEEN, state.settings.value.preferences.theme)
            state.setTheme(ThemePreset.SYNTHWAVE)

            state.today = { LocalDate.of(2026, 11, 1) }
            state.setSeasons(true)
            assertEquals(ThemePreset.SYNTHWAVE, state.settings.value.preferences.theme)
        }
    }

    @Test
    fun `turning seasons off puts the listener's theme back at once`() {
        AppStateHarness.state().use { state ->
            state.setTheme(ThemePreset.SMOKE)
            state.today = { LocalDate.of(2026, 4, 10) }
            state.setSeasons(true)
            assertEquals(ThemePreset.SEASON_SPRING, state.settings.value.preferences.theme)
            state.setSeasons(false)
            assertEquals(ThemePreset.SMOKE, state.settings.value.preferences.theme)
        }
    }
}
