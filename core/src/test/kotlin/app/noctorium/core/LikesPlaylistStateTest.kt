package app.noctorium.core

import app.noctorium.core.AppStateHarness.waitFor
import app.noctorium.domain.ProviderType
import app.noctorium.domain.Track
import app.noctorium.playlists.LIKES_ID
import app.noctorium.playlists.LocalPlaylist
import app.noctorium.playlists.isLikes
import app.noctorium.settings.AppDirectories
import app.noctorium.settings.CookieSource
import app.noctorium.settings.NoctoriumPreferences
import app.noctorium.social.InnertubeKeyProvider
import app.noctorium.social.LikeHttpClient
import app.noctorium.social.LikeHttpResponse
import app.noctorium.social.YouTubeMusicClient
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Likes in the whole application, with a made-up YouTube Music account behind it. */
class LikesPlaylistStateTest {
    private class MadeUpYouTube : LikeHttpClient {
        @Volatile var liked = listOf("first0000001", "second000002", "third0000003")
        @Volatile var broken = false
        @Volatile var more = false
        val asked = CopyOnWriteArrayList<String>()

        private fun row(id: String) = """{"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"$id"},"flexColumns":[
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Song $id","navigationEndpoint":{"watchEndpoint":{"videoId":"$id"}}}]}}},
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Ada"}]}}}]}}"""

        override suspend fun send(method: String, url: String, token: String, cookies: String?, body: String?, headers: Map<String, String>): LikeHttpResponse {
            val call = url.substringAfter("/v1/").substringBefore('?')
            asked += call
            if (broken) return LikeHttpResponse(500, "")
            return when {
                call == "like/like" || call == "like/removelike" -> LikeHttpResponse(200, "{}")
                call == "browse" && "\"VLLM\"" in body.orEmpty() -> LikeHttpResponse(
                    200,
                    """{"contents":{"musicPlaylistShelfRenderer":{"contents":[${liked.joinToString(",", transform = ::row)}${if (more) """,{"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"next"}}}}""" else ""}]}}}""",
                )
                else -> LikeHttpResponse(404, "{}")
            }
        }
    }

    private val youTube = MadeUpYouTube()
    private fun signedIn(): AppState {
        val folder = AppDirectories.resolve("harness-settings")!!
        Files.createDirectories(folder)
        val cookies = Files.createTempFile(folder, "youtube", ".cookies")
        Files.writeString(cookies, "# Netscape HTTP Cookie File\n.youtube.com\tTRUE\t/\tTRUE\t0\tSAPISID\tmadeUpSignature\n")
        return AppStateHarness.state(
            preferences = NoctoriumPreferences(autoplay = false, youtubeCookies = CookieSource(cookieFile = cookies.toString())),
            youTubeMusic = YouTubeMusicClient(youTube),
            innertubeKeys = InnertubeKeyProvider { """{"INNERTUBE_API_KEY":"AIzaSyTest","INNERTUBE_CLIENT_VERSION":"1.20260825.00.00"}""" },
        )
    }

    private fun song(provider: ProviderType, id: String) = Track(provider, id, "Song $id", emptyList(), sourceUrl = "https://example.test/$id")
    private val AppState.kept: LocalPlaylist? get() = library.value.localPlaylists.firstOrNull { it.isLikes }
    private val AppState.ids get() = kept?.tracks?.map { it.id }

    /** Files of their own, which the next test would otherwise open on. */
    @BeforeTest
    @AfterTest
    fun clean() {
        val folder = app.noctorium.settings.SettingsRepository.defaultSettingsPath()?.parent ?: return
        for (name in listOf("playlists.json", "likes.json", "likes-seen-youtube_music.json", "likes-seen-soundcloud.json")) Files.deleteIfExists(folder.resolve(name))
    }

    @Test
    fun `the heart on a song no service likes puts it in Likes, and off takes it out`() = AppStateHarness.state().use { state ->
        val song = song(ProviderType.BANDCAMP, "b1")
        assertNull(state.kept)
        state.toggleLike(song)
        waitFor("the song") { state.ids == listOf("b1") }
        waitFor("the heart") { state.likes.value.isLiked(song) && !state.likes.value.isBusy(song) }
        assertEquals("Added to Likes in Noctorium.", state.likes.value.message)
        assertTrue(state.kept!!.synced)
        // Taken out of the playlist is the heart off.
        state.removeTrackFromPlaylist(LIKES_ID, song.queueKey)
        waitFor("it out") { state.ids == emptyList<String>() }
        assertFalse(state.likes.value.isLiked(song))
        assertTrue(youTube.asked.isEmpty())
    }

    @Test
    fun `Likes cannot be renamed, deleted or moved about`() = AppStateHarness.state().use { state ->
        state.toggleLike(song(ProviderType.DEEZER, "d1"))
        waitFor("one") { state.ids == listOf("d1") }
        // Added from a song's menu is a heart as well.
        state.addTrackToPlaylist(LIKES_ID, song(ProviderType.DEEZER, "d2"))
        waitFor("two") { state.ids == listOf("d2", "d1") }
        state.renamePlaylist(LIKES_ID, "Mine")
        state.deletePlaylist(LIKES_ID)
        state.moveInLocalPlaylist(LIKES_ID, 0, 1)
        state.setPlaylistNoctorium(LIKES_ID, false)
        assertEquals("Likes" to listOf("d2", "d1"), state.kept!!.title to state.ids)
        assertTrue(state.kept!!.synced)
    }

    @Test
    fun `a service's likes come in, go out when unliked there, and survive a bad answer`() = signedIn().use { state ->
        val read = { all: Boolean -> runBlocking { state.readServiceLikes(all) } }
        read(true)
        assertEquals(youTube.liked, state.ids)
        youTube.liked = listOf("new000000000") + youTube.liked - "second000002"
        youTube.broken = true
        read(true)
        assertEquals(3, state.ids!!.size)
        youTube.broken = false
        // Not the whole list, as the page promises more that never comes: what is new in it, and nothing taken out.
        youTube.more = true
        read(true)
        assertEquals(listOf("new000000000", "first0000001", "second000002", "third0000003"), state.ids)
        youTube.more = false
        read(true)
        assertEquals(listOf("new000000000", "first0000001", "third0000003"), state.ids)
        // Nothing was ever liked there for being read there.
        assertTrue(youTube.asked.none { it.startsWith("like/") })
    }
}