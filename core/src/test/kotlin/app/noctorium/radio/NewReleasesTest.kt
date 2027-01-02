package app.noctorium.radio

import app.noctorium.domain.Artist
import app.noctorium.domain.Playlist
import app.noctorium.domain.ProviderType
import app.noctorium.domain.Track
import app.noctorium.social.FollowedArtist
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class NewReleasesTest {
    private val day = 24L * 60 * 60 * 1000
    private val artist = FollowedArtist(ProviderType.SOUNDCLOUD, "Somebody", page = "https://soundcloud.com/somebody")
    private val other = FollowedArtist(ProviderType.DEEZER, "Else", id = "artist:5")

    private fun song(id: String) = Release(
        track = Track(
            ProviderType.SOUNDCLOUD, id, "Song $id", listOf(Artist("a", "Somebody", ProviderType.SOUNDCLOUD)),
            sourceUrl = "https://soundcloud.com/somebody/$id",
        ),
    )

    private fun album(id: String) = Release(album = Playlist("album:$id", "Album $id", ProviderType.DEEZER))
    private fun ReleaseBook.titles() = found.map { it.release.title }
    private fun look(book: ReleaseBook, vararg ids: String, at: Long = 10 * day) = NewReleases.look(book, artist, listOf(ids.map(::song)), at)

    @Test
    fun `the first look finds nothing new, and the next only what came since`() {
        val first = look(ReleaseBook(), "3", "2", "1")
        assertEquals(emptyList(), first.found)
        val second = look(first, "5", "4", "3", "2", "1")
        assertEquals(listOf("Song 5", "Song 4"), second.titles())
        assertEquals(second.found, look(second, "5", "4", "3", "2", "1").found, "nothing is new twice")
    }

    @Test
    fun `an old song that moves into view is not new`() {
        val first = look(ReleaseBook(), "5", "4", "3")
        assertEquals(emptyList(), look(first, "5", "3", "2").found)
        assertEquals(listOf("Song 6"), look(first, "6", "5", "3", "2").titles())
    }

    @Test
    fun `a list with nothing known on it says nothing, whether it was empty before or changed whole`() {
        assertEquals(emptyList(), look(look(ReleaseBook()), "2", "1").found)
        assertEquals(emptyList(), look(look(ReleaseBook(), "2", "1"), "9", "8").found)
    }

    @Test
    fun `a new single is found though albums stand in a row of their own`() {
        val albums = listOf(album("2"), album("1"))
        val first = NewReleases.look(ReleaseBook(), other, listOf(albums, listOf(album("s1"))), 0)
        assertEquals(listOf("Album s2"), NewReleases.look(first, other, listOf(albums, listOf(album("s2"), album("s1"))), day).titles())
    }

    @Test
    fun `a service that is down costs nothing, and is asked again sooner than tomorrow`() {
        val first = look(ReleaseBook(), "1", at = 10 * day)
        val down = NewReleases.look(first, artist, null, 11 * day)
        assertEquals(emptyList(), NewReleases.due(down, listOf(artist), 11 * day + 60_000, 9))
        assertEquals(listOf(artist), NewReleases.due(down, listOf(artist), 11 * day + day / 4, 9))
        assertEquals(listOf("Song 2"), look(down, "2", "1").titles())
    }

    @Test
    fun `each is asked once a day, the longest waiting first`() {
        val book = look(ReleaseBook(), "1", at = 10 * day)
        assertEquals(listOf(other), NewReleases.due(book, listOf(artist, other), 10 * day + 1, 9))
        assertEquals(listOf(other), NewReleases.due(book, listOf(artist, other), 11 * day, 1))
        assertEquals(listOf(other, artist), NewReleases.due(book, listOf(artist, other), 11 * day, 9))
        assertEquals(listOf(artist), NewReleases.due(book, listOf(artist), 9 * day, 9), "a clock put back")
    }

    @Test
    fun `an artist let go and a release a month old are forgotten`() {
        val book = look(look(ReleaseBook(), "1"), "2", "1")
        assertEquals(1, NewReleases.tidied(book, listOf(artist), 11 * day).found.size)
        assertEquals(ReleaseBook(), NewReleases.tidied(book, listOf(other), 11 * day))
        assertEquals(emptyList(), NewReleases.tidied(book, listOf(artist), 41 * day).found)
    }

    @Test
    fun `the book is read back as it was written, and a broken one is an empty one`() {
        val folder = Files.createTempDirectory("noctorium-releases")
        try {
            val file = folder.resolve("new-releases.json")
            val book = look(look(ReleaseBook(), "1"), "2", "1")
            ReleaseBookRepository(file).save(book)
            assertEquals(book, ReleaseBookRepository(file).load())
            Files.writeString(file, "not json")
            assertEquals(ReleaseBook(), ReleaseBookRepository(file).load())
        } finally {
            folder.toFile().deleteRecursively()
        }
    }

    @Test
    fun `a notification names the artist, or says there are several`() {
        val one = FoundRelease(artist, song("1"), 0)
        assertEquals("New from Somebody", releaseNewsTitle(listOf(one, FoundRelease(artist, song("2"), 0))))
        assertEquals("New from artists you follow", releaseNewsTitle(listOf(one, FoundRelease(other, album("2"), 0))))
        assertEquals("Song 1, Album 2", releaseNewsText(listOf(one, FoundRelease(other, album("2"), 0))))
    }
}
