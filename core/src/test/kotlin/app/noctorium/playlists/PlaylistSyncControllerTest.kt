package app.noctorium.playlists

import app.noctorium.settings.InMemorySecretStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Playlists changed here at the very moment a sync puts its own list in place, which used to undo them. */
class PlaylistSyncControllerTest {
    private val home = Files.createTempDirectory("noctorium-sync-controller")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var playlists = listOf(LocalPlaylist.create("First", synced = true))
    private var version = 0L

    /** Done once, just before a sync's list would be put in place. */
    private var meanwhile: () -> Unit = {}

    private val sync = PlaylistSyncController(
        scope = scope,
        credentials = InMemorySecretStore(),
        openBrowser = {},
        device = { "Test" },
        current = { playlists },
        version = { version },
        apply = { list, from ->
            meanwhile.also { meanwhile = {} }()
            (version == from).also { unchanged -> if (unchanged) playlists = list }
        },
        tombstonePath = home.resolve("stones.json"),
    )

    private fun edit(list: List<LocalPlaylist>) {
        playlists = list
        version++
    }

    private fun synced(edit: () -> Unit) = runBlocking {
        sync.configure(PlaylistCloudPreferences(PlaylistCloudKind.FOLDER, home.toString()))
        scope.coroutineContext[kotlinx.coroutines.Job]!!.children.forEach { it.cancel() }
        sync.syncNow()
        meanwhile = edit
        sync.syncNow()
    }

    private fun there(id: String) = NoctoriumPlaylistFile.decode(
        Files.readString(home.resolve(NoctoriumPlaylistFile.FOLDER).resolve(NoctoriumPlaylistFile.fileNameFor(id))),
    )!!

    @AfterTest
    fun clean() {
        scope.cancel()
        home.toFile().deleteRecursively()
    }

    @Test
    fun `a playlist made meanwhile is kept, and goes out`() {
        val made = LocalPlaylist.create("Second", synced = true)
        synced { edit(playlists + made) }
        assertTrue(made.id in playlists.map { it.id })
        assertEquals("Second", there(made.id).title)
    }

    @Test
    fun `a playlist deleted meanwhile stays deleted, here and there`() {
        val first = playlists.single().id
        synced {
            edit(emptyList())
            sync.deleted(first, playlists.firstOrNull()?.updatedAtMillisOrSeconds() ?: 0)
        }
        assertEquals(emptyList(), playlists)
        assertTrue(there(first).deleted)
    }
}