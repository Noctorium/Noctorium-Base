package app.noctorium.core

import app.noctorium.core.AppStateHarness.waitFor
import app.noctorium.domain.Artist
import app.noctorium.domain.HomeSection
import app.noctorium.domain.PlaybackContext
import app.noctorium.domain.ProviderType
import app.noctorium.domain.SearchResults
import app.noctorium.domain.Track
import app.noctorium.providers.MusicProvider
import app.noctorium.social.InnertubeKeyProvider
import app.noctorium.social.LikeHttpClient
import app.noctorium.social.LikeHttpResponse
import app.noctorium.social.YouTubeMusicClient
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** A song that can only be played from YouTube Music, and is not there, is not among a search's results. */
class SearchFindableTest {
    private class Finds(override val type: ProviderType) : MusicProvider {
        fun song(title: String, artist: String, ms: Long) =
            Track(type, title, title, listOf(Artist(artist, artist, type)), durationMs = ms, sourceUrl = "https://example.invalid/$title")
        override suspend fun getHome(): List<HomeSection> = emptyList()
        override suspend fun search(query: String) =
            SearchResults(tracks = listOf(song("Nowhere Else", "Nobody At All", 200_000), song("Antarctica", "\$uicideboy\$", 127_000)))
        override suspend fun getTrack(id: String): Track? = null
        override suspend fun getRecommendations(context: PlaybackContext): List<Track> = emptyList()
    }

    private val fixture = checkNotNull(javaClass.getResourceAsStream("/youtube-music-search-antarctica.json")).bufferedReader().use { it.readText() }

    private fun answering(status: Int) = YouTubeMusicClient(object : LikeHttpClient {
        override suspend fun send(method: String, url: String, token: String, cookies: String?, body: String?, headers: Map<String, String>) =
            LikeHttpResponse(status, if (status == 200) fixture else "")
    })

    private val keys = InnertubeKeyProvider { """{"INNERTUBE_API_KEY":"AIzaSyTest","INNERTUBE_CLIENT_VERSION":"1.20260825.00.00"}""" }

    private fun found(bang: String, type: ProviderType, status: Int): List<String> =
        AppStateHarness.state(providers = listOf(Finds(type)), youTubeMusic = answering(status), innertubeKeys = keys).use { state ->
            state.search("antarctica $bang")
            waitFor("the search") { state.ui.value.run { !searchLoading && searchResults.tracks.isNotEmpty() } }
            val shown = state.ui.value.searchResults.tracks.map { it.title }
            assertEquals(shown, runBlocking { state.searchQuietly("antarctica $bang") }.map { it.title })
            shown
        }

    @Test
    fun `a song YouTube Music does not have is left out`() = assertEquals(listOf("Antarctica"), found("!dz", ProviderType.DEEZER, 200))

    @Test
    fun `a song with sound of its own stays`() =
        assertEquals(listOf("Nowhere Else", "Antarctica"), found("!sc", ProviderType.SOUNDCLOUD, 200))

    @Test
    fun `nothing is left out when YouTube Music does not answer`() =
        assertEquals(listOf("Nowhere Else", "Antarctica"), found("!dz", ProviderType.DEEZER, 500))
}
