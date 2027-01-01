package app.noctorium.lyrics

import app.noctorium.core.AppStateHarness
import app.noctorium.core.AppStateHarness.waitFor
import app.noctorium.domain.Artist
import app.noctorium.domain.ProviderType
import app.noctorium.domain.Track
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GeniusPageTest {
    private val query = LyricsQuery("Midnight City", "M83", null, 243)
    private val asked = java.util.Collections.synchronizedList(mutableListOf<String>())

    private fun track(title: String) = Track(ProviderType.YOUTUBE_MUSIC, title, title, listOf(Artist("m", "M83", ProviderType.YOUTUBE_MUSIC)), sourceUrl = "https://music.youtube.com/watch?v=x")

    private fun http(status: Int = 200, body: (String) -> String) = object : LyricsHttpClient {
        override suspend fun get(url: String, headers: Map<String, String>): LyricsHttpResponse {
            asked += url
            return LyricsHttpResponse(status, body(url))
        }

        override suspend fun post(url: String, json: String): LyricsHttpResponse {
            asked += "$url $json"
            return LyricsHttpResponse(status, body(url))
        }
    }

    private fun hit(title: String, artist: String) =
        """{"result":{"title":"$title","artist_names":"$artist","primary_artist":{"name":"$artist"},"url":"https://genius.com/$artist"}}"""

    private fun own(vararg hits: String) = runBlocking {
        GeniusProvider(http { """{"response":{"hits":[${hits.joinToString(",")}]}}""" }, token = "k").fetch(query).result!!
    }

    @Test
    fun `with a key of one's own the song itself is taken, and the search when there is none`() {
        assertEquals("https://genius.com/M83", own(hit("Midnight City", "Cover"), hit("Midnight City (Live)", "Else"), hit("Midnight City (Ft. Someone)", "M83")).sourceUrl)
        assertTrue(own(hit("Midnight City", "Cover"), hit("Midnight City Lights", "M83")).sourceUrl!!.startsWith("https://genius.com/search?q="))
    }

    @Test
    fun `a name in another script is the same song with its Latin twin, and a guest is not searched for`() {
        fun found(title: String, artist: String, hit: String) = runBlocking {
            GeniusProvider(http { """{"response":{"hits":[$hit]}}""" }, token = "k").fetch(LyricsQuery(title, artist, null, 200)).result!!.sourceUrl!!.startsWith("https://genius.com/search").not()
        }
        assertTrue(found("Группа крови", "Кино", hit("Группа крови (Blood Type)", "КИНО")))
        assertFalse(found("Группа крови", "Кино", hit("Группа крови (Live)", "КИНО")))
        assertTrue(found("Get Lucky (feat. Pharrell Williams)", "Daft Punk", hit("Get Lucky", "DaftPunk").replace("DaftPunk", "Daft Punk").replace("com/Daft Punk", "com/x")))
        assertTrue(asked.last().endsWith("q=Daft+Punk+Get+Lucky"), asked.last())
    }

    @Test
    fun `without a key nobody is asked until the page is wanted`() = runBlocking {
        val provider = GeniusProvider(http { """{"page":{"url":"https://genius.com/M83-midnight-city-lyrics"}}""" }, token = null, address = "http://server")
        assertFalse(provider.fetch(query).result!!.pageSought)
        assertTrue(asked.isEmpty())
        assertEquals("https://genius.com/M83-midnight-city-lyrics", provider.findPage(query))
        assertEquals("""http://server/api/genius {"title":"Midnight City","artist":"M83"}""", asked.single())
    }

    @Test
    fun `no page, a server in trouble and an address elsewhere all mean no page`() = runBlocking {
        suspend fun found(status: Int, body: String) = GeniusProvider(http(status) { body }, token = null, address = "http://server").findPage(query)
        assertEquals(null, found(200, """{"page":null}"""))
        assertEquals(null, found(502, """{"error":"x"}"""))
        assertEquals(null, found(200, """{"page":{"url":"https://evil.invalid/genius.com"}}"""))
    }

    @Test
    fun `a found page is kept, a server that failed is asked again`() = runBlocking {
        val track = track("Midnight City")
        var up = false
        val repository = LyricsRepository(http { url -> if ("/api/genius" !in url) "{}" else if (up) """{"page":{"url":"https://genius.com/M83-x"}}""" else error("down") })
        suspend fun genius() = repository.findAll(track).first { it.provider == LyricsProviderId.GENIUS }
        val first = repository.withPage(track, genius())
        assertTrue(first.result!!.pageSought && first.result!!.sourceUrl!!.startsWith("https://genius.com/search"))
        assertFalse(genius().result!!.pageSought)
        up = true
        assertEquals("https://genius.com/M83-x", repository.withPage(track, genius()).result!!.sourceUrl)
        assertTrue(genius().result!!.pageSought)
    }

    @Test
    fun `the server hears of a song only when Genius is the source shown, and the open page goes along to the next song`() {
        val words = "First full line here\\nSecond full line here\\nThird full line here\\nFourth full line here"
        val repository = LyricsRepository(http { url ->
            when {
                "lrclib.net/api/get" in url -> """{"id":1,"plainLyrics":"$words"}"""
                "/api/genius" in url -> """{"page":{"url":"https://genius.com/M83-x"}}"""
                else -> "{}"
            }
        })
        fun sentOut() = asked.toList().filter { "/api/genius" in it }
        AppStateHarness.state(lyrics = repository).use { state ->
            fun shown() = state.lyrics.value.outcomes.firstOrNull { it.provider == state.lyrics.value.selectedProvider }?.result
            state.loadLyrics(track("One"))
            waitFor("the lyrics") { !state.lyrics.value.loading && shown()?.provider == LyricsProviderId.LRCLIB }
            Thread.sleep(200)
            assertEquals(emptyList(), sentOut())

            state.selectLyricsProvider(LyricsProviderId.GENIUS)
            waitFor("the page") { shown()?.sourceUrl == "https://genius.com/M83-x" }
            assertEquals(1, sentOut().size)

            state.showLyricsPageHere(true)
            state.loadLyrics(track("Two"))
            waitFor("the next page") { shown()?.provider == LyricsProviderId.GENIUS && shown()?.pageSought == true }
            assertEquals(2, sentOut().size)

            state.selectLyricsProvider(LyricsProviderId.LRCLIB)
            assertFalse(state.lyricsPageHere.value)
        }
    }

    @Test
    fun `the page loads what it is made of and no ads`() {
        listOf(
            "https://genius.com/a", "https://assets.genius.com/x.js?y=1", "https://s3.amazonaws.com/a b|c.png", "https://audio-ssl.itunes.apple.com/p.m4a",
            "https://cookie-cdn.cookiepro.com/x.js", "data:image/png;base64,AA", "blob:https://genius.com/1",
        ).forEach { assertTrue(isPartOfLyricsPage(it), it) }
        listOf(
            "https://securepubads.g.doubleclick.net/tag/js/gpt.js", "https://c.amazon-adsystem.com/aax2/apstag.js", "https://ads.genius.app/x",
            "https://widgets.outbrain.com/outbrain.js", "https://notgenius.com/", "https://ads.invalid/?u=https://genius.com/", "https://genius.com@ads.invalid/", "https://ads.invalid#.genius.com",
        ).forEach { assertFalse(isPartOfLyricsPage(it), it) }
    }

    @Test
    fun `only Genius opens in the panel`() {
        assertTrue(isLyricsPage("https://genius.com/a") && isLyricsPage("https://accounts.genius.com/"))
        listOf("http://genius.com/a", "https://notgenius.com/", "https://genius.com.evil.invalid/", "javascript:1", "https://genius.com@evil.invalid/").forEach { assertFalse(isLyricsPage(it), it) }
    }
}