package app.noctorium.core

import app.noctorium.account.NoctoriumAccountClient
import app.noctorium.domain.Artist
import app.noctorium.domain.HomeSection
import app.noctorium.domain.PlaybackContext
import app.noctorium.domain.Playlist
import app.noctorium.domain.ProviderType
import app.noctorium.domain.SearchResults
import app.noctorium.domain.Track
import app.noctorium.history.HistoryEntry
import app.noctorium.history.PlayHistory
import app.noctorium.history.PlayHistoryRepository
import app.noctorium.playback.MusicBackend
import app.noctorium.playback.PlaybackEngine
import app.noctorium.playback.PlaybackState
import app.noctorium.playback.PlaybackStatus
import app.noctorium.playback.QueueStore
import app.noctorium.platform.SystemBridge
import app.noctorium.providers.MusicProvider
import app.noctorium.radio.ReleaseBookRepository
import app.noctorium.settings.ConnectPreferences
import app.noctorium.settings.CookieSource
import app.noctorium.settings.InMemorySecretStore
import app.noctorium.settings.NoctoriumPreferences
import app.noctorium.settings.SettingsRepository
import app.noctorium.net.BrowserReply
import app.noctorium.social.LikeHttpClient
import app.noctorium.social.LikeHttpResponse
import app.noctorium.social.SoundCloudAccountClient
import app.noctorium.social.SoundCloudClientIdProvider
import app.noctorium.social.SoundCloudLikeClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Following, as the whole app does it, against a SoundCloud that lives in this file. */
class FollowingTest {
    private val folder = Files.createTempDirectory("noctorium-following")
    private val open = mutableListOf<AppState>()

    @AfterTest
    fun cleanUp() {
        open.forEach(AppState::close)
        folder.toFile().deleteRecursively()
    }

    /** SoundCloud, with one profile, numbered 5: who is followed, what they have posted, and how it answers a follow. */
    private class SoundCloud : LikeHttpClient {
        val followed = MutableStateFlow(setOf("77"))
        val songs = CopyOnWriteArrayList(listOf("two", "one"))
        val writes = CopyOnWriteArrayList<String>()
        @Volatile var answer = 200
        @Volatile var down = false
        /** Takes a follow and never says so. */
        @Volatile var silent = false

        override suspend fun send(method: String, url: String, token: String, cookies: String?, body: String?, headers: Map<String, String>): LikeHttpResponse {
            if (down) return LikeHttpResponse(503, "")
            fun ok(body: String) = LikeHttpResponse(200, body)
            return when {
                "/me/followings/" in url -> {
                    writes += method
                    if (answer != 200) return LikeHttpResponse(answer, "")
                    val id = url.substringAfter("/me/followings/").substringBefore('?')
                    followed.value = if (method == "DELETE") followed.value - id else followed.value + id
                    if (silent) return LikeHttpResponse(BrowserReply.UNANSWERED, "")
                    ok("")
                }
                "/followings?" in url -> ok(followed.value.joinToString(",", """{"collection":[""", "]}") { """{"kind":"user","id":$it}""" })
                "/resolve?" in url -> ok("""{"kind":"user","id":5,"username":"Somebody","permalink_url":"https://soundcloud.com/somebody"}""")
                "/users/5/tracks?" in url -> ok(
                    songs.joinToString(",", """{"collection":[""", "]}") {
                        """{"kind":"track","id":${it.hashCode().toUInt()},"title":"$it","duration":1000,"permalink_url":"https://soundcloud.com/somebody/$it","user":{"id":5,"username":"Somebody"}}"""
                    },
                )
                else -> LikeHttpResponse(404, "")
            }
        }
    }

    private val song = Track(
        ProviderType.SOUNDCLOUD, "1", "One", listOf(Artist("SOUNDCLOUD:Somebody", "Somebody", ProviderType.SOUNDCLOUD)),
        sourceUrl = "https://soundcloud.com/somebody/one",
    )

    private fun state(service: SoundCloud, signedIn: Boolean, history: PlayHistory = PlayHistory(PlayHistoryRepository(null))): Pair<AppState, Engine> {
        val settings = Files.createTempDirectory(folder, "state").resolve("settings.json")
        SettingsRepository(settings).save(NoctoriumPreferences(autoplay = false, connect = ConnectPreferences(enabled = false), youtubeCookies = CookieSource()))
        val engine = Engine()
        val state = AppState(
            ytDlp = Backend,
            credentials = InMemorySecretStore().apply { if (signedIn) put("soundcloud.oauth_token", "2-294451-770077-secret") },
            system = Bridge,
            playbackEngine = engine,
            injectedProviders = listOf(ProviderType.SOUNDCLOUD, ProviderType.DEEZER).map(::Silent),
            settingsRepository = SettingsRepository(settings),
            queueStore = QueueStore(null),
            playHistory = history,
            releaseBooks = ReleaseBookRepository(settings.resolveSibling("new-releases.json")),
            checkForUpdatesAtLaunch = false,
            refreshAtLaunch = false,
            likeClient = SoundCloudLikeClient(service),
            soundCloudAccount = SoundCloudAccountClient(service),
            soundCloudClientIds = SoundCloudClientIdProvider(null) { page ->
                if (page.endsWith(".js")) "client_id:\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\"" else "<script src=\"https://a-v2.sndcdn.com/assets/1.js\"></script>"
            },
            accountClient = NoctoriumAccountClient(baseUrl = "http://127.0.0.1:9"),
        )
        open += state
        return state to engine
    }

    private suspend fun <T> kotlinx.coroutines.flow.Flow<T>.until(what: (T) -> Boolean): T = withTimeout(10_000) { first(what) }

    private suspend fun AppState.playing(engine: Engine, signedIn: Boolean): AppState = apply {
        likes.until { it.soundCloudReady == signedIn }
        engine.state.value = PlaybackState(status = PlaybackStatus.PLAYING, track = song)
        artistFollow.until { it?.artist?.name == "Somebody" && (!signedIn || it.artist.id == "5") }
    }

    @Test
    fun `signed out, a follow is Noctorium's own and nothing is sent`() = runBlocking<Unit> {
        val service = SoundCloud()
        val (state, engine) = state(service, signedIn = false)
        state.playing(engine, signedIn = false)
        assertFalse(state.artistFollow.value!!.reachesAccount)
        state.toggleFollowArtist()
        val shown = state.artistFollow.until { it?.note != null }!!
        assertTrue(shown.following)
        assertEquals("Following Somebody in Noctorium.", shown.note)
        assertTrue(service.writes.isEmpty())
        state.toggleFollowArtist()
        state.artistFollow.until { it?.following == false }
        assertTrue(state.settings.value.preferences.followedArtists.isEmpty())
    }

    @Test
    fun `signed in, it reaches the account, and stopping does too`() = runBlocking<Unit> {
        val service = SoundCloud()
        val (state, engine) = state(service, signedIn = true)
        state.playing(engine, signedIn = true)
        assertTrue(state.artistFollow.value!!.reachesAccount)
        assertFalse(state.artistFollow.value!!.following)
        state.toggleFollowArtist()
        assertEquals("Following Somebody on SoundCloud.", state.artistFollow.until { it?.note != null }!!.note)
        assertTrue("5" in service.followed.value)
        state.toggleFollowArtist()
        state.artistFollow.until { it?.note == "Stopped following Somebody." }
        assertEquals(setOf("77"), service.followed.value)
        assertEquals(listOf("POST", "DELETE"), service.writes)
    }

    @Test
    fun `someone already followed on the account is shown as followed`() = runBlocking<Unit> {
        val service = SoundCloud().apply { followed.value = setOf("5") }
        val (state, engine) = state(service, signedIn = true)
        state.playing(engine, signedIn = true)
        state.artistFollow.until { it?.following == true }
    }

    @Test
    fun `refused, the follow stays in Noctorium and says so, and a refused stop changes nothing`() = runBlocking<Unit> {
        val service = SoundCloud().apply { answer = 403 }
        val (state, engine) = state(service, signedIn = true)
        state.playing(engine, signedIn = true)
        state.toggleFollowArtist()
        val shown = state.artistFollow.until { it?.note != null }!!
        assertTrue(shown.following)
        assertTrue(shown.note!!.startsWith("SoundCloud did not take it, so you follow Somebody in Noctorium only."), shown.note)

        service.answer = 200
        service.followed.value = setOf("5")
        val (other, otherEngine) = state(service, signedIn = true)
        other.playing(otherEngine, signedIn = true)
        other.artistFollow.until { it?.following == true }
        service.answer = 403
        other.toggleFollowArtist()
        assertTrue(other.artistFollow.until { it?.note != null }!!.following)
    }

    @Test
    fun `a follow SoundCloud took without saying so is looked up rather than called a failure`() = runBlocking<Unit> {
        val service = SoundCloud().apply { silent = true }
        val (state, engine) = state(service, signedIn = true)
        state.playing(engine, signedIn = true)
        state.toggleFollowArtist()
        assertEquals("Following Somebody on SoundCloud.", state.artistFollow.until { it?.note != null }!!.note)
    }

    @Test
    fun `what comes out after the follow is on Home, and what was there before is not`() = runBlocking<Unit> {
        val service = SoundCloud()
        val (state, engine) = state(service, signedIn = false)
        state.playing(engine, signedIn = false)
        state.toggleFollowArtist()
        state.artistFollow.until { it?.note != null }
        val look = AppState::class.java.declaredMethods.first { it.name.startsWith("lookForNewReleases") }.apply { isAccessible = true }
        suspend fun lookAgain() = kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn<Any?> { look.invoke(state, it) }
        lookAgain()
        assertTrue(state.ui.value.homeSections.none { it.id.startsWith("noctorium:new") })

        service.songs.add(0, "three")
        val field = AppState::class.java.getDeclaredField("releaseBook").apply { isAccessible = true }
        val book = field.get(state) as app.noctorium.radio.ReleaseBook
        field.set(state, book.copy(artists = book.artists.map { it.copy(checkedAt = 0) }))
        lookAgain()
        val row = state.ui.value.homeSections.single { it.id == "noctorium:new:songs" }
        assertEquals(listOf("three"), row.tracks.map { it.title })

        state.toggleFollowArtist()
        state.ui.until { ui -> ui.homeSections.none { it.id.startsWith("noctorium:new") } }
    }

    @Test
    fun `an artist's page has its button, though the service has no accounts to follow on`() = runBlocking<Unit> {
        val (state, _) = state(SoundCloud(), signedIn = false)
        state.openPlaylist(Playlist("artist:9", "Odesza", ProviderType.DEEZER))
        val button = state.openArtistFollow.until { it != null }!!
        assertFalse(button.reachesAccount)
        state.toggleFollowOpenArtist()
        assertTrue(state.openArtistFollow.until { it?.note != null }!!.following)
        assertEquals(listOf("Odesza"), state.settings.value.preferences.followedArtists.map { it.name })
    }

    @Test
    fun `Home says what was played a month and a year ago today`() = runBlocking<Unit> {
        val today = java.time.LocalDate.now()
        fun at(date: java.time.LocalDate) = date.atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val (month, year) = app.noctorium.history.onThisDayDates(today)
        val file = PlayHistoryRepository(folder.resolve("history.json"))
        file.save(listOfNotNull(month, year).map { HistoryEntry(song.copy(id = "$it", title = "$it"), at(it)) })
        val history = PlayHistory(file)
        val (state, _) = state(SoundCloud(), signedIn = false, history = history)
        state.refreshHome()
        state.ui.until { !it.homeLoading }
        val rows = state.ui.value.homeSections.filter { it.id.startsWith("noctorium:day") }
        assertEquals(listOfNotNull(month, year).map { listOf("$it") }, rows.map { row -> row.tracks.map { it.title } })
        state.clearHistory()
        state.ui.until { ui -> ui.homeSections.none { it.id.startsWith("noctorium:day") } }
    }

    private class Silent(override val type: ProviderType) : MusicProvider {
        override suspend fun getHome(): List<HomeSection> = emptyList()
        override suspend fun search(query: String): SearchResults = SearchResults()
        override suspend fun getTrack(id: String): Track? = null
        override suspend fun getRecommendations(context: PlaybackContext): List<Track> = emptyList()
    }

    private class Engine : PlaybackEngine {
        override val state = MutableStateFlow(PlaybackState())
        override suspend fun play(track: Track) = Unit
        override suspend fun pause() = Unit
        override suspend fun resume() = Unit
        override suspend fun setVolume(value: Float) = Unit
        override suspend fun setVolumeBoost(enabled: Boolean) = Unit
        override suspend fun setMuted(muted: Boolean) = Unit
        override suspend fun seekTo(positionMs: Long) = Unit
        override suspend fun stop() = Unit
        override fun close() = Unit
    }

    private object Backend : MusicBackend {
        override fun useSession(provider: ProviderType, source: CookieSource) = Unit
        override fun useSoundCloudProfile(username: String) = Unit
        override val soundCloudProfile: String = ""
        override suspend fun search(provider: ProviderType, query: String, limit: Int): List<Track> = emptyList()
        override suspend fun listPlaylists(provider: ProviderType, url: String, limit: Int): List<Playlist> = emptyList()
        override suspend fun listTracks(provider: ProviderType, url: String, limit: Int): List<Track> = emptyList()
        override suspend fun resolveTracks(provider: ProviderType, url: String, from: Int, to: Int): List<Track> = emptyList()
        override suspend fun enrichMetadata(track: Track): Track = track
        override suspend fun resolveAudio(sourceUrl: String): String = sourceUrl
        override suspend fun resolveSoundCloudPermalink(userId: String): String? = null
        override suspend fun downloadAudio(sourceUrl: String, outputTemplate: String, onProgress: (Float) -> Unit) = Unit
        override suspend fun exportAudio(sourceUrl: String, outputTemplate: String, onProgress: (Float) -> Unit) = Unit
        override suspend fun describe(): String = "nothing"
    }

    private object Bridge : SystemBridge {
        override fun openUrl(url: String) = Unit
        override fun copyToClipboard(text: String) = Unit
        override fun defaultExportFolder(): Path? = null
    }
}
