package app.noctorium.playlists

import app.noctorium.account.songJson
import app.noctorium.account.trackFrom
import app.noctorium.domain.Artist
import app.noctorium.domain.ProviderType
import app.noctorium.domain.Track
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SharedPlaylistsTest {
    private fun song(id: String) = Track(ProviderType.SOUNDCLOUD, id, "Song $id", listOf(Artist("", "Band", ProviderType.SOUNDCLOUD)), sourceUrl = "https://soundcloud.com/band/$id")

    /** One playlist, "p", as the account server keeps it; Ada owns it and Bo, whose app this is, is in it. */
    private inner class Server {
        var songs = mutableListOf(1L to "a", 2L to "b", 3L to "c")
        var next = 10L
        var version = 1
        var there = true
        var invited = false
        var down = false
        var refusal: String? = null
        /** Holds every answer until it is let go. */
        var hold: CompletableDeferred<Unit>? = null
        val asked = mutableListOf<String>()

        fun change(what: () -> Unit) { what(); version++ }

        fun whole() = buildJsonObject {
            put("id", "p"); put("name", "Ours"); put("version", "$version"); put("owned", false)
            put("members", buildJsonArray {
                add(buildJsonObject { put("username", "ada"); put("name", "Ada"); put("owner", true); put("joined", true) })
                add(buildJsonObject { put("username", "bo"); put("name", "Bo"); put("owner", false); put("joined", true) })
                add(buildJsonObject { put("username", "cy"); put("name", "Cy"); put("owner", false); put("joined", false) })
            })
            put("songs", JsonArray(songs.map { (key, id) -> JsonObject(songJson(song(id)) + mapOf("key" to JsonPrimitive(key), "addedBy" to JsonPrimitive(if (key < 10) "ada" else "bo"))) }))
        }

        suspend fun ask(path: String, body: JsonObject?): SharedReply {
            asked += path + (body?.get("action")?.jsonPrimitive?.content?.let { " $it" } ?: "")
            hold?.await()
            if (down) return SharedReply(0, error = "Out of reach")
            refusal?.let { return SharedReply(400, error = it) }
            if (path.isEmpty()) {
                val one = buildJsonObject { put("id", "p"); put("name", "Ours"); put("version", "$version"); put("owner", buildJsonObject { put("username", "ada"); put("name", "Ada") }) }
                return SharedReply(200, buildJsonObject {
                    put("playlists", buildJsonArray { if (there && !invited) add(one) })
                    put("invites", buildJsonArray { if (there && invited) add(one) })
                })
            }
            if (!there) return SharedReply(404, error = "Gone")
            if (body == null && path.endsWith("?since=$version")) return SharedReply(200, buildJsonObject { put("unchanged", true) })
            val key = body?.get("song")?.jsonPrimitive?.longOrNull
            when (body?.get("action")?.jsonPrimitive?.content) {
                "add" -> change { (body["songs"] as JsonArray).forEach { songs += next++ to trackFrom(it as JsonObject)!!.id } }
                "remove" -> change { songs.removeAll { it.first == key } }
                "move" -> change {
                    val moved = songs.first { it.first == key }
                    songs -= moved
                    val before = body["before"]?.jsonPrimitive?.long
                    songs.add(if (before == null) songs.size else songs.indexOfFirst { it.first == before }, moved)
                }
                "accept" -> change { invited = false }
                "leave" -> { there = false; return SharedReply(200, buildJsonObject { put("playlist", kotlinx.serialization.json.JsonNull) }) }
            }
            return SharedReply(200, buildJsonObject { put("playlist", whole()) })
        }
    }

    private val own = LocalPlaylist("own", "My own", listOf(song("z")))

    private inner class App(test: TestScope, val server: Server) {
        var playlists = listOf(own)
        var signedIn = true
        val said = mutableListOf<Pair<String, Boolean>>()
        val shared = SharedPlaylists(test.backgroundScope, server::ask, { playlists }, { playlists = it(playlists) }, { signedIn }, { text, problem -> said += text to problem })
        val ours get() = playlists.firstOrNull { it.id == "p" }
        val songs get() = ours?.tracks?.map { it.id }
    }

    @Test
    fun `a change shows at once and goes out in order, and the server's answer is the playlist`() = runTest {
        val server = Server()
        val app = App(this, server)
        app.shared.refresh()
        assertEquals(listOf("a", "b", "c"), app.songs)
        assertEquals(listOf("My own", "Ours"), app.playlists.map { it.title })
        val part = app.ours!!.shared!!
        assertEquals("Ada", part.addedBy(song("a")))
        assertEquals(listOf("Ada", "Bo"), part.joined.map { it.name })

        server.hold = CompletableDeferred()
        app.shared.add("p", song("d"))
        // Moved and removed before the server has even numbered it.
        app.shared.move("p", 3, 0)
        app.shared.remove("p", song("b").queueKey)
        app.shared.add("p", song("d"))
        assertEquals(listOf("d", "a", "c"), app.songs)
        // Meanwhile a friend added one too, and looking now waits its turn.
        server.change { server.songs += 4L to "e" }
        launch { app.shared.refresh() }
        runCurrent()
        assertEquals(listOf("d", "a", "c"), app.songs)
        server.hold!!.complete(Unit)
        runCurrent()
        assertEquals(listOf("p add", "p move", "p remove", "p add"), server.asked.filter { " " in it }.map { it.removePrefix("/") })
        assertEquals(server.songs.map { it.second }, app.songs)
        assertEquals("d", app.songs!!.first())
        assertEquals("Bo", app.ours!!.shared!!.addedBy(song("d")))
        assertEquals("${server.version}", app.ours!!.shared!!.version)
        assertEquals(listOf(own), app.playlists.filter { it.shared == null })
    }

    @Test
    fun `what cannot be sent is put back and said, and the last copy stays`() = runTest {
        val server = Server()
        val app = App(this, server)
        app.shared.refresh()
        server.down = true
        app.shared.remove("p", song("a").queueKey)
        // A copy closed on before the answer is known to be one: it asks for the playlist anew.
        assertEquals("", app.ours!!.shared!!.version)
        runCurrent()
        assertEquals(listOf("a", "b", "c"), app.songs)
        assertEquals("1", app.ours!!.shared!!.version)
        assertEquals(listOf("Out of reach" to true), app.said)
        app.shared.refresh()
        assertEquals(listOf("a", "b", "c"), app.songs)
        server.down = false
        server.refusal = "Only so many"
        app.shared.add("p", song("d"))
        runCurrent()
        assertEquals("Only so many" to true, app.said.last())
        assertEquals(listOf("a", "b", "c"), app.songs)
        // Leaving that did not happen brings it back.
        app.shared.quit("p", delete = false)
        assertNull(app.ours)
        runCurrent()
        assertNotNull(app.ours)
    }

    @Test
    fun `an open one is looked at every ten seconds, and goes when the listener is put out`() = runTest {
        val server = Server()
        val app = App(this, server)
        app.shared.refresh()
        val looking = backgroundScope.launch { app.shared.follow("p") }
        runCurrent()
        assertEquals("/p?since=1", server.asked.last())
        server.change { server.songs += 4L to "e" }
        advanceTimeBy(10_001)
        assertEquals(listOf("a", "b", "c", "e"), app.songs)
        server.there = false
        advanceTimeBy(10_001)
        assertNull(app.ours)
        assertEquals("\"Ours\" is not shared with you any more." to true, app.said.single())
        advanceTimeBy(30_000)
        assertTrue(looking.isCompleted)
        assertEquals(listOf(own), app.playlists)
    }

    @Test
    fun `an invite is joined or turned down`() = runTest {
        val server = Server().apply { invited = true }
        val app = App(this, server)
        app.shared.refresh()
        val invite = app.shared.invites.value.single()
        assertEquals(listOf("Ours", "Ada"), listOf(invite.title, invite.from.name))
        assertNull(app.ours)
        app.shared.answer(invite, join = true)
        assertEquals(listOf("a", "b", "c"), app.songs)
        assertTrue(app.shared.invites.value.isEmpty())
    }

    @Test
    fun `signing out takes the shared ones, and nothing on its way brings them back`() = runTest {
        val server = Server()
        val app = App(this, server)
        app.shared.refresh()
        server.hold = CompletableDeferred()
        app.shared.add("p", song("d"))
        runCurrent()
        app.signedIn = false
        app.shared.signedOut()
        assertEquals(listOf(own), app.playlists)
        server.hold!!.complete(Unit)
        runCurrent()
        assertEquals(listOf(own), app.playlists)
    }

    @Test
    fun `only what a friend could play is shared`() {
        assertTrue(song("a").canBeShared)
        assertFalse(song("a").copy(provider = ProviderType.LOCAL).canBeShared)
        assertFalse(song("a").copy(provider = ProviderType.RADIO).canBeShared)
        assertFalse(song("a").copy(sourceUrl = "C:\\Music\\a.mp3").canBeShared)
    }
}
