package app.noctorium.core

import app.noctorium.core.AppStateHarness.song
import app.noctorium.core.AppStateHarness.waitFor
import app.noctorium.domain.ProviderType
import app.noctorium.playback.PlaybackStatus
import app.noctorium.settings.InMemorySecretStore
import app.noctorium.settings.NoctoriumPreferences
import app.noctorium.together.Room
import app.noctorium.together.RoomMember
import app.noctorium.together.RoomSong
import app.noctorium.together.RoomView
import app.noctorium.together.roomCodeIn
import app.noctorium.together.toRoomSong
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Being in a room, against a server that is whatever the test says and a player that only remembers what it was told. */
class TogetherTest {
    private val acts = CopyOnWriteArrayList<JsonObject>()
    private val streams = CopyOnWriteArrayList<HttpExchange>()
    private val left = CopyOnWriteArrayList<String>()
    @Volatile private var view = RoomView("ABCDEF", 1, 0, Room(hostId = 7), listOf(RoomMember(7, "Ada", host = true)))

    /** The server's clock is an hour off this one's, as any two clocks are by something. */
    private fun serverNow() = System.currentTimeMillis() + 3_600_000

    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        executor = Executors.newCachedThreadPool()
        createContext("/") { x ->
            val signedIn = x.requestHeaders.getFirst("Authorization") == "Bearer good"
            val path = x.requestURI.path
            val body = x.requestBody.readBytes().decodeToString()
            when {
                path == "/api/time" -> x.say(200, """{"now":${serverNow()}}""")
                !signedIn -> x.say(401, """{"error":"Sign in with your Noctorium account to listen together"}""")
                path == "/api/me" -> x.say(200, """{"user":{"id":7,"name":"Ada"}}""")
                path == "/api/rooms" -> x.say(201, """{"code":"ABCDEF"}""")
                path.endsWith("/events") && "ABCDEF" !in path -> x.say(404, """{"error":"There is no room with that code"}""")
                path.endsWith("/events") -> {
                    x.sendResponseHeaders(200, 0)
                    streams += x
                    x.tell(view)
                }
                x.requestMethod == "DELETE" -> {
                    left += path
                    x.say(200, """{"left":true}""")
                }
                else -> {
                    acts += Json.parseToJsonElement(body).jsonObject
                    x.say(200, Json.encodeToString(RoomView.serializer(), view))
                }
            }
        }
        start()
    }

    @AfterTest
    fun close() = server.stop(0)

    private fun HttpExchange.say(status: Int, text: String) {
        sendResponseHeaders(status, text.toByteArray().size.toLong())
        responseBody.use { it.write(text.toByteArray()) }
    }

    private fun HttpExchange.tell(view: RoomView) = runCatching {
        responseBody.write("data: ${Json.encodeToString(RoomView.serializer(), view)}\n\n".toByteArray())
        responseBody.flush()
    }

    private fun tell(room: Room) {
        view = view.copy(version = view.version + 1, room = room)
        streams.forEach { it.tell(view) }
    }

    private fun roomSong(n: Int) = RoomSong("YOUTUBE_MUSIC", "video$n".padEnd(11, 'x'), "Song $n", "Artist", 200_000, null, "https://music.youtube.com/watch?v=$n", "item$n", "Bo")

    private fun playing(at: Int = 0, positionMs: Long = 0, everyone: Boolean = true, host: Long = 7, songs: List<RoomSong> = listOf(roomSong(1), roomSong(2))) =
        Room(host, everyone, songs, at, true, positionMs, serverNow())

    private fun together(engine: AppStateHarness.Engine = AppStateHarness.Engine(), token: String? = "good", autoplay: Boolean = false, check: (AppState, AppStateHarness.Engine) -> Unit) {
        val secrets = InMemorySecretStore().apply { token?.let { put("noctorium.session_token", it) } }
        AppStateHarness.state(engine, NoctoriumPreferences(autoplay = autoplay), credentials = secrets, listenUrl = "http://127.0.0.1:${server.address.port}").use { check(it, engine) }
    }

    private fun AppState.joined() {
        joinRoom("abc-def")
        waitFor("the room") { together.value.inRoom }
    }

    private fun types() = acts.map { it["type"]?.jsonPrimitive?.contentOrNull }

    @Test
    fun `joining plays the room's song from where the room is`() = together { state, engine ->
        view = view.copy(room = playing(at = 1, positionMs = 60_000))
        state.joined()
        waitFor("the song") { engine.state.value.track?.title == "Song 2" }
        waitFor("its place") { engine.calls.any { it.startsWith("seek 6") } }
        assertTrue(abs(engine.state.value.positionMs - 60_000) < 8_000, "${engine.state.value.positionMs}")
        assertEquals(listOf("Song 1", "Song 2"), state.queue.state.value.tracks.map { it.title })
        assertEquals(1, state.queue.state.value.currentIndex)
        assertTrue(state.together.value.isHost)
        assertEquals("http", state.together.value.link?.take(4))
    }

    @Test
    fun `a party is the host's to start, and has a page for its guests`() = together { state, _ ->
        view = view.copy(room = playing())
        state.joined()
        assertNull(state.together.value.partyLink, "no party yet")
        state.setRoomParty(true)
        waitFor("the party asked for") { acts.any { it["type"]?.jsonPrimitive?.contentOrNull == "party" } }
        assertEquals("true", acts.last { it["type"]?.jsonPrimitive?.contentOrNull == "party" }["on"]?.jsonPrimitive?.contentOrNull)
        tell(view.room.copy(party = true))
        waitFor("the party") { state.together.value.partyLink != null }
        assertTrue(state.together.value.partyLink!!.endsWith("/party/ABCDEF"))
        assertTrue("Party" in state.together.value.says)
    }

    @Test
    fun `the room's changes are this player's`() = together { state, engine ->
        view = view.copy(room = playing())
        state.joined()
        waitFor("the song") { engine.state.value.status == PlaybackStatus.PLAYING }
        tell(view.room.copy(playing = false, positionMs = 30_000))
        waitFor("the pause") { engine.state.value.status == PlaybackStatus.PAUSED }
        waitFor("the place") { engine.state.value.positionMs == 30_000L }
        tell(view.room.copy(playing = true, since = serverNow()))
        waitFor("playing again") { engine.state.value.status == PlaybackStatus.PLAYING }
        tell(playing(at = 1))
        waitFor("the next song") { engine.state.value.track?.title == "Song 2" }
        tell(view.room.copy(at = 2, playing = false))
        waitFor("the end of the queue") { engine.state.value.track == null }
    }

    @Test
    fun `an older word of the room does not undo a newer`() = together { state, engine ->
        view = view.copy(version = 5, room = playing(at = 1))
        state.joined()
        waitFor("the song") { engine.state.value.track?.title == "Song 2" }
        streams.forEach { it.tell(view.copy(version = 4, room = playing(at = 0))) }
        Thread.sleep(900)
        assertEquals("Song 2", engine.state.value.track?.title)
    }

    @Test
    fun `the buttons are the room's, in order`() = together { state, engine ->
        view = view.copy(room = playing())
        state.joined()
        waitFor("the song") { state.playback.value.status == PlaybackStatus.PLAYING }
        state.togglePlayback()
        state.next()
        state.previous()
        state.seekTo(5_000)
        state.jumpToQueueItem(1)
        state.moveQueueItem(1, 0)
        state.removeQueueItem(0)
        state.stop()
        waitFor("all of them") { acts.size == 9 }
        assertEquals(listOf("pause", "next", "previous", "seek", "jump", "move", "remove", "pause", "seek"), types())
        assertEquals("item2", acts[4]["item"]?.jsonPrimitive?.contentOrNull)
        // None of it was done here: the room says so when it has.
        assertFalse("pause" in engine.calls)
        state.toggleShuffle()
        state.clearQueue()
        assertFalse(state.queue.state.value.shuffleEnabled)
        assertEquals(2, state.queue.state.value.tracks.size)
        assertTrue(state.together.value.message!!.contains("Leave the room"))
    }

    @Test
    fun `a song chosen in a room is added to it`() = together { state, _ ->
        view = view.copy(room = playing())
        state.joined()
        val chosen = song("dQw4w9WgXcQ", ProviderType.YOUTUBE_MUSIC)
        state.play(chosen, sourceQueue = listOf(chosen, song("other", ProviderType.YOUTUBE_MUSIC)))
        state.addToQueue(chosen)
        state.playNext(chosen)
        waitFor("three") { acts.size == 3 }
        assertEquals(setOf("true/false", "false/false", "false/true"), acts.map { "${it["now"]}/${it["next"]}" }.toSet())
        state.addToQueue(song("x", ProviderType.BANDCAMP))
        waitFor("a refusal") { state.together.value.message?.contains("Bandcamp") == true }
        assertEquals(3, acts.size)
    }

    @Test
    fun `without the controls only adding is the room's`() = together { state, engine ->
        view = view.copy(room = playing(everyone = false, host = 8))
        state.joined()
        waitFor("the song") { state.playback.value.status == PlaybackStatus.PLAYING }
        assertFalse(state.together.value.mayControl)
        state.next()
        state.seekTo(1)
        assertTrue(state.together.value.message!!.contains("host"))
        // A pause is this listener's own, and is left alone until they press play.
        state.togglePlayback()
        waitFor("their pause") { state.playback.value.status == PlaybackStatus.PAUSED }
        Thread.sleep(1_200)
        assertEquals(PlaybackStatus.PAUSED, engine.state.value.status)
        state.togglePlayback()
        waitFor("them back") { engine.state.value.status == PlaybackStatus.PLAYING }
        assertEquals(emptyList(), types())
    }

    @Test
    fun `a song's end is told to the room and nothing plays by itself`() = together(autoplay = true) { state, engine ->
        view = view.copy(room = playing())
        state.joined()
        waitFor("the song") { state.playback.value.status == PlaybackStatus.PLAYING && state.playback.value.track != null }
        engine.finish()
        waitFor("the word") { "ended" in types() }
        assertEquals("item1", acts.first { it["type"]?.jsonPrimitive?.contentOrNull == "ended" }["item"]?.jsonPrimitive?.contentOrNull)
        Thread.sleep(800)
        assertEquals(1, engine.calls.count { it.startsWith("play ") }, "${engine.calls}")
        assertEquals(emptyList(), state.queue.state.value.suggestions)
    }

    @Test
    fun `leaving keeps the music and tells the room`() = together { state, engine ->
        view = view.copy(room = playing())
        state.joined()
        waitFor("the song") { state.playback.value.status == PlaybackStatus.PLAYING }
        state.leaveRoom()
        waitFor("the word") { left.isNotEmpty() }
        assertFalse(state.together.value.inRoom)
        assertEquals(PlaybackStatus.PLAYING, engine.state.value.status)
        // The buttons are its own again.
        state.next()
        waitFor("the next song") { engine.state.value.track?.title == "Song 2" }
        assertEquals(emptyList(), types())
    }

    @Test
    fun `starting a room brings the song that is on, where it is`() = together { state, engine ->
        val mine = song("dQw4w9WgXcQ", ProviderType.YOUTUBE_MUSIC)
        state.play(mine)
        waitFor("it") { state.playback.value.status == PlaybackStatus.PLAYING }
        engine.reach(42_000)
        waitFor("its place") { state.playback.value.positionMs == 42_000L }
        state.startRoom()
        waitFor("it in the room") { acts.size == 2 }
        assertEquals(listOf("add", "seek"), types())
        assertEquals("42000", acts[1]["positionMs"]?.jsonPrimitive?.contentOrNull)
    }

    @Test
    fun `what stops a room is said`() {
        together(token = null) { state, _ ->
            state.joinRoom("ABCDEF")
            waitFor("why") { state.together.value.message?.contains("Sign in") == true }
            assertFalse(state.together.value.busy)
        }
        together { state, _ ->
            state.joinRoom("ZZZZZZ")
            waitFor("why") { state.together.value.message == "There is no room with that code" }
            state.joinRoom("nonsense")
            assertTrue(state.together.value.message!!.contains("six"))
        }
        together { state, engine ->
            view = view.copy(room = playing())
            state.joined()
            waitFor("the song") { engine.state.value.status == PlaybackStatus.PLAYING }
            streams.last().run {
                responseBody.write("event: ended\ndata: {}\n\n".toByteArray())
                responseBody.flush()
            }
            waitFor("the end") { !state.together.value.inRoom && state.together.value.message == "The room has ended." }
        }
    }

    @Test
    fun `a lost connection is made again`() = together { state, engine ->
        view = view.copy(room = playing())
        state.joined()
        waitFor("the song") { engine.state.value.status == PlaybackStatus.PLAYING }
        streams.last().close()
        waitFor("another") { streams.size >= 2 }
        tell(playing(at = 1))
        waitFor("what it says") { engine.state.value.track?.title == "Song 2" }
    }

    @Test
    fun `codes and songs`() {
        assertEquals("ABCDEF", roomCodeIn(" abc def "))
        assertEquals("ABCDEF", roomCodeIn("https://listen.noctorium.xyz/abcdef/"))
        assertNull(roomCodeIn("ABCDE0"))
        assertNull(roomCodeIn(""))
        val track = song("dQw4w9WgXcQ", ProviderType.YOUTUBE_MUSIC)
        assertEquals(track.id, track.toRoomSong()!!.toTrack()!!.id)
        assertNull(song("x", ProviderType.LOCAL).toRoomSong())
        assertNull(RoomSong("SOMETHING_NEW", "x", "t", url = "u").toTrack())
    }
}
