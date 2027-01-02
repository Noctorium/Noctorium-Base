package app.noctorium.social

import app.noctorium.domain.Playlist
import app.noctorium.domain.ProviderType
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ArtistFollowsTest {
    private val clientId = "Pb72ranhoyt6gw7hM7TkzUItXlMWSNSo"
    private val token = "2-294451-1234567890-secret"

    private class Answering(private val answer: (String) -> LikeHttpResponse) : LikeHttpClient {
        val calls = mutableListOf<String>()
        override suspend fun send(
            method: String,
            url: String,
            token: String,
            cookies: String?,
            body: String?,
            headers: Map<String, String>,
        ): LikeHttpResponse {
            calls += "$method $url"
            return answer(url)
        }
    }

    @Test
    fun `following and stopping are the calls SoundCloud's own page makes`() = runBlocking {
        val http = Answering { LikeHttpResponse(200, "") }
        val client = SoundCloudLikeClient(http)
        assertEquals(LikeOutcome.LIKED, client.setFollowing("193", token, clientId, follow = true).outcome)
        assertEquals(LikeOutcome.UNLIKED, client.setFollowing("193", token, clientId, follow = false).outcome)
        val url = "https://api-v2.soundcloud.com/me/followings/193?client_id=$clientId"
        assertEquals(listOf("POST $url", "DELETE $url"), http.calls)
    }

    @Test
    fun `nothing is sent signed out, without a profile or without the client id`() = runBlocking {
        val http = Answering { LikeHttpResponse(200, "") }
        val client = SoundCloudLikeClient(http)
        assertEquals(LikeOutcome.NEEDS_TOKEN, client.setFollowing("193", "", clientId, true).outcome)
        assertEquals(LikeOutcome.UNSUPPORTED_TRACK, client.setFollowing("19/me", token, clientId, true).outcome)
        assertEquals(LikeOutcome.FAILED, client.setFollowing("193", token, null, true).outcome)
        assertTrue(http.calls.isEmpty())
    }

    @Test
    fun `a refusal is a refusal, a token run out is told apart, and no network is said`() = runBlocking {
        suspend fun with(status: Int) =
            SoundCloudLikeClient(Answering { LikeHttpResponse(status, "") }).setFollowing("193", token, clientId, true)
        assertEquals(LikeOutcome.TOKEN_REJECTED, with(401).outcome)
        assertEquals(LikeOutcome.FAILED, with(403).outcome)
        assertEquals(LikeOutcome.FAILED, with(429).outcome)
        val offline = SoundCloudLikeClient(Answering { error("offline") })
        assertEquals(LikeOutcome.FAILED, offline.setFollowing("193", token, clientId, true).outcome)
    }

    @Test
    fun `every page of who is followed is read, and a part is no answer`() = runBlocking {
        val next = "https://api-v2.soundcloud.com/users/7/followings?offset=2&limit=200"
        fun page(id: Int, next: String?) =
            """{"collection":[{"kind":"user","id":$id,"permalink_url":"https://soundcloud.com/a$id"}],"next_href":${next?.let { "\"$it\"" }}}"""
        val whole = Answering { url -> LikeHttpResponse(200, if ("offset=" in url) page(2, null) else page(1, next)) }
        assertEquals(setOf("1", "2"), SoundCloudLikeClient(whole).followedIds("7", clientId))
        val cut = Answering { url -> if ("offset=" in url) LikeHttpResponse(503, "") else LikeHttpResponse(200, page(1, next)) }
        assertNull(SoundCloudLikeClient(cut).followedIds("7", clientId))
    }

    @Test
    fun `an artist is the same one by number, by profile, or by name when that is all there is`() {
        val page = followedArtistOf(
            Playlist("artist-named:ODESZA", "ODESZA", ProviderType.SOUNDCLOUD, sourceUrl = "https://soundcloud.com/odesza/tracks"),
        )!!
        assertEquals("https://soundcloud.com/odesza", page.page)
        assertTrue(page.isSameAs(page.copy(id = "18604897", name = "Renamed")))
        assertFalse(page.isSameAs(page.copy(page = "https://soundcloud.com/odesza-fans")))
        assertFalse(page.copy(id = "1").isSameAs(page.copy(id = "2")))
        val spotify = followedArtistOf(Playlist("artist:9", "Odesza", ProviderType.SPOTIFY))!!
        assertTrue(spotify.isSameAs(FollowedArtist(ProviderType.SPOTIFY, "ODESZA")))
        assertFalse(spotify.isSameAs(page))
        assertEquals(ProviderType.YOUTUBE_MUSIC, followedArtistOf(Playlist("artist-named:A", "A", ProviderType.YOUTUBE_VIDEO))!!.provider)
        assertNull(followedArtistOf(Playlist("x", "A", ProviderType.LOCAL)))
    }

    @Test
    fun `followed on the account or in Noctorium is followed`() {
        val artist = FollowedArtist(ProviderType.SOUNDCLOUD, "A", page = "https://soundcloud.com/a")
        assertFalse(KnownFollow(artist, true).shown(emptyList()).following)
        assertTrue(KnownFollow(artist, true, onAccount = true).shown(emptyList()).following)
        assertTrue(KnownFollow(artist, true, onAccount = false).shown(listOf(artist)).following)
    }

    @Test
    fun `an artist of a service this build does not know is left out, and the rest kept`() {
        val read = Json.decodeFromString(
            FollowedArtistsSerializer,
            """[{"provider":"SOME_LATER","name":"X"},{"provider":"DEEZER","name":"Y","id":"artist:1"}]""",
        )
        assertEquals(listOf("Y"), read.map { it.name })
    }
}
