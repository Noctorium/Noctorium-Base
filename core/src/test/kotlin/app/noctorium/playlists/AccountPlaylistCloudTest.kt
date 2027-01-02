package app.noctorium.playlists

import app.noctorium.account.NoctoriumAccountClient
import app.noctorium.core.AppState
import app.noctorium.core.AppStateHarness
import app.noctorium.core.AppStateHarness.waitFor
import app.noctorium.settings.InMemorySecretStore
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Noctorium playlists kept with the account, against a small stand-in for the account server. */
class AccountPlaylistCloudTest {
    private val kept = ConcurrentHashMap<String, NoctoriumPlaylistFile>()
    private val asked = CopyOnWriteArrayList<String>()
    @Volatile private var refuse: String? = null
    @Volatile private var status: Int? = null

    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { x ->
            val body = x.requestBody.readBytes().decodeToString()
            val path = x.requestURI.path
            val id = path.substringAfter("/api/account/playlists/", "")
            val user = when (x.requestHeaders.getFirst("Authorization")) { "Bearer ada" -> 7; "Bearer bo" -> 8; else -> 0 }
            if (path.startsWith("/api/account/playlists")) asked += "$user ${x.requestMethod} $id".trim()
            val (code, said) = when {
                user == 0 -> 401 to "{}"
                path == "/api/auth/me" -> 200 to """{"user":{"id":$user,"email":"a@b.test","displayName":"Ada","username":"ada","findable":false}}"""
                "/api/account/playlists" !in path -> 404 to "{}"
                status != null -> status!! to "{}"
                id.isEmpty() && x.requestMethod == "DELETE" -> { kept.clear(); 204 to "" }
                id.isEmpty() -> 200 to kept.values.joinToString(",", """{"playlists":[""", "]}") { """{"id":"${it.id}","updatedAt":${it.updatedAtMillis},"deleted":${it.deleted}}""" }
                x.requestMethod == "PUT" -> {
                    val file = NoctoriumPlaylistFile.decode(body)!!
                    if (file.title == refuse) 400 to """{"error":"Your account is full."}"""
                    else {
                        val newer = (kept[id]?.updatedAtMillis ?: 0) < file.updatedAtMillis
                        if (newer) kept[id] = file
                        200 to """{"kept":$newer}"""
                    }
                }
                else -> kept[id]?.let { 200 to NoctoriumPlaylistFile.encode(it) } ?: (404 to "{}")
            }
            x.sendResponseHeaders(code, if (code == 204) -1 else said.toByteArray().size.toLong())
            x.responseBody.use { if (code != 204) it.write(said.toByteArray()) }
        }
        start()
    }

    @AfterTest
    fun close() = server.stop(0)

    private val client = NoctoriumAccountClient("http://127.0.0.1:${server.address.port}")
    private val cloud = client.playlistCloud("ada")
    private fun sync(device: String, local: List<LocalPlaylist>, stones: Map<String, Long> = emptyMap()) = runBlocking { NoctoriumPlaylistSync(cloud, device).sync(local, stones) }

    @Test
    fun `two devices share a playlist, and only what is newer there is fetched`() {
        val made = LocalPlaylist.create("Night drive", synced = true)
        sync("PC", listOf(made, LocalPlaylist.create("Only here")))
        assertEquals(listOf("Night drive"), kept.values.map { it.title })

        val phone = sync("Phone", emptyList()).local
        assertEquals(made.id, phone.single().id)
        asked.clear()
        sync("PC", listOf(made))
        assertEquals(listOf("7 GET"), asked.toList(), "nothing changed, so nothing but the list is asked for")

        kept[made.id] = kept.getValue(made.id).copy(title = "Dawn drive", updatedAtMillis = made.updatedAtMillisOrSeconds() + 5)
        assertEquals("Dawn drive", sync("PC", listOf(made)).local.single().title)
        assertTrue(asked.none { "PUT" in it })
    }

    @Test
    fun `a deletion reaches the other device, without being fetched`() {
        val made = LocalPlaylist.create("Gone", synced = true)
        sync("PC", listOf(made))
        sync("PC", emptyList(), mapOf(made.id to made.updatedAtMillisOrSeconds() + 1))
        assertTrue(kept.getValue(made.id).deleted)
        asked.clear()
        assertTrue(sync("Phone", listOf(made)).local.isEmpty())
        assertEquals(listOf("7 GET"), asked.toList())
    }

    @Test
    fun `one playlist refused does not hold up the others, and is said`() {
        refuse = "Too big"
        val merge = sync("PC", listOf(LocalPlaylist.create("Too big", synced = true), LocalPlaylist.create("Fine", synced = true)))
        assertEquals("Your account is full.", merge.refused)
        assertEquals(listOf("Fine"), kept.values.map { it.title })
        assertEquals(2, merge.local.size)
    }

    @Test
    fun `a server that fails changes nothing here`() {
        val mine = LocalPlaylist.create("Mine", synced = true)
        for (wrong in listOf(500, 401, 404)) {
            status = wrong
            assertFailsWith<IllegalStateException>("HTTP $wrong") { sync("PC", listOf(mine)) }
        }
        server.stop(0)
        assertFailsWith<IllegalStateException> { sync("PC", listOf(mine)) }
    }

    private fun signedIn(check: (AppState) -> Unit) {
        val secrets = InMemorySecretStore().apply { put("noctorium.session_token", "ada") }
        AppStateHarness.state(credentials = secrets, accountClient = client).use { state ->
            waitFor("signing in") { state.account.value.user != null }
            check(state)
        }
    }

    @Test
    fun `chosen in settings they go to the account, and signing out stops it and keeps them here`() = signedIn { state ->
        assertFalse(state.account.value.user!!.findable)
        state.setPlaylistCloud(PlaylistCloudKind.ACCOUNT)
        val made = state.createPlaylist("Kept", noctorium = true)!!
        waitFor("it on the account") { kept[made.id]?.title == "Kept" }
        waitFor("the state") { state.playlistSyncState.value.let { it.kind == PlaylistCloudKind.ACCOUNT && it.problem == null && it.lastSyncedAtMillis != null } }

        state.signOutOfNoctorium()
        waitFor("it off") { state.playlistSyncState.value.kind == PlaylistCloudKind.NONE }
        assertNotNull(state.library.value.localPlaylists.firstOrNull { it.id == made.id })
        // Somebody else signs in here: these playlists are not sent to them.
        asked.clear()
        state.useNoctoriumSession("bo")
        waitFor("the other account") { state.account.value.user?.id == 8L }
        state.syncPlaylistsNow()
        Thread.sleep(300)
        assertTrue(asked.none { it.startsWith("8") }, asked.toString())
    }

    @Test
    fun `another account signed in over this one switches it off`() = signedIn { state ->
        state.setPlaylistCloud(PlaylistCloudKind.ACCOUNT)
        waitFor("a sync") { asked.isNotEmpty() }
        state.useNoctoriumSession("bo")
        waitFor("it off") { state.settings.value.preferences.playlistCloud.kind == PlaylistCloudKind.NONE }
        assertTrue(asked.none { it.startsWith("8") }, asked.toString())
    }

    @Test
    fun `the copies on the account can be deleted, and a failure leaves it all as it was`() = signedIn { state ->
        state.setPlaylistCloud(PlaylistCloudKind.ACCOUNT)
        val made = state.createPlaylist("Kept", noctorium = true)!!
        waitFor("it on the account") { kept.containsKey(made.id) }
        status = 500
        state.deletePlaylistsFromAccount()
        waitFor("the reason") { state.playlistCloudProblem.value != null }
        assertEquals(PlaylistCloudKind.ACCOUNT, state.settings.value.preferences.playlistCloud.kind)
        status = null
        state.deletePlaylistsFromAccount()
        waitFor("it off") { state.settings.value.preferences.playlistCloud.kind == PlaylistCloudKind.NONE }
        assertNull(state.playlistCloudProblem.value)
        assertTrue(kept.isEmpty())
        assertNotNull(state.library.value.localPlaylists.firstOrNull { it.id == made.id })
    }

    /** A sign-in answered while the app is still being put together used to reach for parts of it not there yet. */
    @Test
    fun `opening signed in leaves no error behind`() {
        repeat(40) { signedIn { } }
        runTest { }
    }

    @Test
    fun `signed out, the account cannot be chosen`() {
        AppStateHarness.state(accountClient = client).use { state ->
            state.setPlaylistCloud(PlaylistCloudKind.ACCOUNT)
            assertEquals(PlaylistCloudKind.NONE, state.settings.value.preferences.playlistCloud.kind)
        }
    }
}
