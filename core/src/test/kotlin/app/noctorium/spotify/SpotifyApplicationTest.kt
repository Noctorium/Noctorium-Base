package app.noctorium.spotify

import app.noctorium.core.AppStateHarness
import app.noctorium.core.canListLibrary
import app.noctorium.domain.ProviderType
import app.noctorium.settings.NoctoriumPreferences
import app.noctorium.settings.SpotifyPlayback
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SpotifyApplicationTest {
    @Test
    fun `there is no Spotify app until the listener names one`() {
        // Only meaningful where the variable that points a build elsewhere is not set, which is everywhere
        // this runs; skipped rather than failed on a machine that has it.
        if (System.getenv("NOCTORIUM_SPOTIFY_CLIENT_ID") != null) return
        assertEquals("", SpotifyApplication.clientId(""))
        assertEquals("", SpotifyApplication.clientId("   "))
        assertEquals("0123456789abcdef0123456789abcdef", SpotifyApplication.clientId(" 0123456789abcdef0123456789abcdef "))
    }

    @Test
    fun `a Spotify library can be listed without anybody setting anything up`() {
        val fresh = NoctoriumPreferences()
        assertTrue(fresh.canListLibrary(ProviderType.SPOTIFY))
        assertFalse(fresh.usesOwnSpotifyApp)
        assertTrue(fresh.copy(spotifyClientId = "0123456789abcdef0123456789abcdef").usesOwnSpotifyApp)
    }

    @Test
    fun `connecting with no Spotify app says what to do, and opens nothing`() {
        if (System.getenv("NOCTORIUM_SPOTIFY_CLIENT_ID") != null) return
        val canPlay = NoctoriumPreferences(autoplay = false, spotifyCanPlay = true, spotifyPlayback = SpotifyPlayback.ON_SPOTIFY)
        AppStateHarness.state(preferences = canPlay).use { state ->
            state.connectSpotify()
            val spotify = state.settings.value.spotify
            assertEquals(SpotifyAuth.NO_APP, spotify.message)
            assertFalse(spotify.connecting)
            assertFalse(spotify.configured)
            assertFalse(spotify.playsOnSpotify, "its songs are matched, with no app to tell Spotify through")
        }
    }
}
