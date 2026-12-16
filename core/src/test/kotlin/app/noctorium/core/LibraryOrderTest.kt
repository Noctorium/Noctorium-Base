package app.noctorium.core

import app.noctorium.core.AppStateHarness.waitFor
import app.noctorium.domain.PlaybackOrigin
import app.noctorium.playlists.LocalPlaylistRepository
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The Library's order: pinned playlists first, then the one played last, then the rest as they came. */
class LibraryOrderTest {
    private val folder = Files.createTempDirectory("noctorium-library-order")

    @AfterTest
    fun cleanUp() {
        folder.toFile().deleteRecursively()
    }

    @Test
    fun `pinned first in pin order, then the latest played, then the rest as they came`() {
        val order = listOf("a", "b", "c", "d", "e").libraryOrder(
            pinned = listOf("d", "b"),
            played = mapOf("e" to 20L, "c" to 10L, "b" to 99L),
        ) { it }
        assertEquals(listOf("d", "b", "e", "c", "a"), order)
    }

    @Test
    fun `playing a playlist moves it up, and a pin keeps another above it`() {
        AppStateHarness.state(playlists = LocalPlaylistRepository(folder.resolve("playlists.json"))).use { state ->
            val first = state.createPlaylist("First", AppStateHarness.song("one"))!!
            val second = state.createPlaylist("Second", AppStateHarness.song("two"))!!
            fun titles() = state.library.value.ordered(state.settings.value.preferences).localPlaylists.map { it.title }
            val before = titles()

            val played = if (before.first() == "First") second else first
            state.playLocalPlaylist(played)
            waitFor("the play to be kept") { played.libraryKey in state.settings.value.preferences.playlistPlayedAt }
            assertEquals(played.title, titles().first())

            val other = if (played == first) second else first
            state.togglePin(other.libraryKey)
            assertEquals(listOf(other.title, played.title), titles())

            state.togglePin(other.libraryKey)
            assertEquals(played.title, titles().first())
        }
    }

    @Test
    fun `a song picked on an open playlist's page moves the playlist up`() {
        AppStateHarness.state(playlists = LocalPlaylistRepository(folder.resolve("playlists.json"))).use { state ->
            val song = AppStateHarness.song("one")
            val list = state.createPlaylist("Picked", song)!!
            state.openLocalPlaylist(list)
            // Desktop's song rows say SEARCH even on a playlist's page: the list played from is what counts.
            state.play(song, PlaybackOrigin.SEARCH, list.tracks)
            waitFor("the play to be kept") { list.libraryKey in state.settings.value.preferences.playlistPlayedAt }
        }
    }
}
