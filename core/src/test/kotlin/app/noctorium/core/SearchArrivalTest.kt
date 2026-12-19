package app.noctorium.core

import app.noctorium.core.AppStateHarness.waitFor
import app.noctorium.domain.Artist
import app.noctorium.domain.HomeSection
import app.noctorium.domain.PlaybackContext
import app.noctorium.domain.ProviderType
import app.noctorium.domain.SearchResults
import app.noctorium.domain.Track
import app.noctorium.providers.MusicProvider
import app.noctorium.settings.NoctoriumPreferences
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A search shows each service's songs as it answers, and the same words again are answered from memory. */
class SearchArrivalTest {
    private class Finds(override val type: ProviderType, private val gate: CompletableDeferred<Unit>? = null) : MusicProvider {
        var asked = 0
        override suspend fun getHome(): List<HomeSection> = emptyList()
        override suspend fun search(query: String): SearchResults {
            asked++
            gate?.await()
            val title = "$type song"
            return SearchResults(tracks = listOf(Track(type, title, title, listOf(Artist("a", "a", type)), durationMs = 1, sourceUrl = "https://example.invalid/$type")))
        }
        override suspend fun getTrack(id: String): Track? = null
        override suspend fun getRecommendations(context: PlaybackContext): List<Track> = emptyList()
    }

    @Test
    fun `the fast service is shown before the slow one answers`() {
        val gate = CompletableDeferred<Unit>()
        val fast = Finds(ProviderType.SOUNDCLOUD)
        val slow = Finds(ProviderType.BANDCAMP, gate)
        val preferences = NoctoriumPreferences(autoplay = false, hybridSearch = setOf(ProviderType.SOUNDCLOUD, ProviderType.BANDCAMP))
        AppStateHarness.state(providers = listOf(fast, slow), preferences = preferences).use { state ->
            state.search("words")
            waitFor("the fast service's song") { state.ui.value.searchResults.tracks.isNotEmpty() }
            assertTrue(state.ui.value.searchLoading, "still waiting for the slow one")
            assertEquals(listOf("SOUNDCLOUD song"), state.ui.value.searchResults.tracks.map { it.title })
            gate.complete(Unit)
            waitFor("both") { !state.ui.value.searchLoading && state.ui.value.searchResults.tracks.size == 2 }

            state.search("other")
            waitFor("the other search") { !state.ui.value.searchLoading && state.ui.value.searchResults.tracks.size == 2 && fast.asked == 2 }
            state.search("words")
            waitFor("the first words again") { !state.ui.value.searchLoading && state.ui.value.searchQuery == "words" && state.ui.value.searchResults.tracks.size == 2 }
            assertEquals(2, fast.asked, "the repeated words were not asked again")
        }
    }
}
