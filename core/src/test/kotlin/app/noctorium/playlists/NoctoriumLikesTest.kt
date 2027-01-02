package app.noctorium.playlists

import app.noctorium.domain.Artist
import app.noctorium.domain.ProviderType
import app.noctorium.domain.Track
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class NoctoriumLikesTest {
    private val day = 24 * 60 * 60_000L
    private val now = 1_800_000_000_000L

    private fun yt(id: String) = Track(ProviderType.YOUTUBE_MUSIC, id, id, listOf(Artist(id, id, ProviderType.YOUTUBE_MUSIC)), sourceUrl = "https://music.youtube.com/watch?v=$id")
    private fun sc(id: String, number: String = id) = Track(ProviderType.SOUNDCLOUD, number, id, emptyList(), sourceUrl = "https://soundcloud.com/ada/$id")
    private fun band(id: String) = Track(ProviderType.BANDCAMP, id, id, emptyList(), sourceUrl = "https://a.bandcamp.com/track/$id")
    private fun all(vararg tracks: Track) = ServiceLikes(tracks.toList(), complete = true)
    private val LocalPlaylist.names get() = tracks.map { it.title }

    /** Two hearts can land in one millisecond, and another device's clock can be ahead. */
    @Test
    fun `a song liked now goes on top, whatever the clocks say`() {
        val likes = emptyLikes().liked(yt("b"), now).liked(yt("z"), now).liked(yt("a"), now - 60_000)
        assertEquals(listOf("a", "z", "b"), likes.tracks.map { it.id })
    }

    @Test
    fun `the first time two services end up one in another, each in its own order`() {
        val (first) = emptyLikes().withService(all(yt("y1"), yt("y2"), yt("y3")), "me", null, now = now)
        val (both) = first.withService(all(sc("s1"), sc("s2")), "me", null, now = now + 5_000)
        assertEquals(listOf("s1", "y1", "s2", "y2", "y3"), both.names)
    }

    @Test
    fun `a new like goes on top, and an older one just read goes where the service has it`() {
        val (had, seen) = emptyLikes().withService(all(yt("b"), yt("d")), "me", null, now = now)
        val (after) = had.withService(all(yt("a"), yt("b"), yt("c"), yt("d")), "me", seen, now = now + day)
        assertEquals(listOf("a", "b", "c", "d"), after.names)
    }

    @Test
    fun `unliked there goes from here, only by a full list that had it before`() {
        val (had, seen) = emptyLikes().liked(band("only here"), now).withService(all(yt("a"), yt("b"), yt("c")), "me", null, now = now + 1)
        // A part of the list, an empty one and another account's take nothing out.
        assertEquals(4, had.withService(ServiceLikes(listOf(yt("a")), complete = false), "me", seen, now = now + day).first.trackCount)
        assertSame(had, had.withService(all(), "me", seen, now = now + day).first)
        assertEquals(4, had.withService(all(yt("a")), "somebody else", seen, now = now + day).first.trackCount)
        assertEquals(4, had.withService(all(yt("a")), "me", null, now = now + day).first.trackCount)
        val (after) = had.withService(all(yt("a"), yt("c")), "me", seen, now = now + day)
        assertEquals(setOf("only here", "a", "c"), after.names.toSet())
    }

    @Test
    fun `a list with most of it missing has to be read twice`() {
        val many = (1..40).map { yt("v$it") }
        val (had, seen) = emptyLikes().withService(ServiceLikes(many, true), "me", null, now = now)
        val (still, doubted) = had.withService(ServiceLikes(many.take(5), true), "me", seen, now = now + day)
        assertEquals(40, still.trackCount)
        assertEquals(5, still.withService(ServiceLikes(many.take(5), true), "me", doubted, now = now + 2 * day).first.trackCount)
        // And one that was only a slip changes nothing.
        assertEquals(40, still.withService(ServiceLikes(many, true), "me", doubted, now = now + 2 * day).first.trackCount)
    }

    @Test
    fun `a heart just given or taken is not undone by a list that is behind`() {
        val (had, seen) = emptyLikes().withService(all(yt("a"), yt("b")), "me", null, now = now)
        val given = had.liked(yt("new"), now + 1000)
        assertEquals("new", given.withService(all(yt("a"), yt("b")), "me", seen, mapOf("yt:new" to true), now + 2000).first.names.first())
        val taken = had.unliked(setOf("yt:a"), now + 1000)
        assertEquals(listOf("b"), taken.withService(all(yt("a"), yt("b")), "me", seen, mapOf("yt:a" to false), now + 2000).first.names)
        // Taken on another device: the same, for a while. Still listed long after, the service has it after all.
        assertEquals(listOf("b"), taken.withService(all(yt("a"), yt("b")), "me", seen, now = now + 60_000).first.names)
        assertTrue("a" in taken.withService(all(yt("a"), yt("b")), "me", seen, now = now + day).first.names)
    }

    @Test
    fun `SoundCloud is one song by address, whether numbered or not`() {
        val phone = emptyLikes().liked(sc("song", number = "ada/song"), now)
        assertEquals(1, phone.withService(all(sc("song", number = "123")), "me", null, now = now + 1).first.trackCount)
        assertEquals("sc:ada/song", likesKey(sc("song", "9").copy(sourceUrl = "https://soundcloud.com/Ada/Song?in=x")))
    }

    @Test
    fun `two devices that both changed it lose nothing, and settle`() {
        val start = emptyLikes().liked(yt("a"), now).liked(yt("b"), now + 1)
        val pc = start.liked(band("pc"), now + 10).unliked(setOf("yt:a"), now + 11)
        val phone = start.liked(band("phone"), now + 20)
        val one = mergeLikes(pc, phone, now + 30)!!
        val other = mergeLikes(phone, pc, now + 30)!!
        assertEquals(listOf("phone", "pc", "b"), one.names)
        assertEquals(one.tracks, other.tracks)
        assertEquals(one.likes, other.likes)
        // What has nothing new in it is taken as it is, and not written again.
        assertEquals(one, mergeLikes(pc, one, now + 40))
        assertEquals(one, mergeLikes(one, one.copy(updatedAtMillis = 5), now + 40))
        // Liked again after that is liked.
        assertTrue("a" in mergeLikes(one, one.liked(yt("a"), now + 50), now + 60)!!.names)
    }

    @Test
    fun `a device that only just read the same lists keeps the order there was`() {
        val (old) = emptyLikes().withService(all(yt("a"), yt("b")), "me", null, now = now)
        val (fresh) = emptyLikes().withService(all(yt("a"), yt("b")), "me", null, now = now + day)
        assertEquals(old.likes, mergeLikes(fresh, old.liked(band("x"), now + 5).unliked(setOf("bc:x"), now + 6), now + day)!!.likes!!.copy(gone = emptyMap()))
    }

    @Test
    fun `an older Noctorium's copy adds its songs and takes none away`() {
        val mine = emptyLikes().liked(yt("a"), now).liked(yt("b"), now + 1)
        val old = mine.copy(tracks = listOf(yt("b"), yt("c")), likes = null, updatedAtMillis = now + day)
        val merged = mergeLikes(mine, old, now + day + 1)!!
        assertEquals(listOf("c", "b", "a"), merged.names)
        assertEquals(now + 1, merged.likes!!.at["yt:b"])
    }

    /** A place that says what changed when, as the account does, and takes only what is newer. */
    private class Place : PlaylistCloud {
        val files = HashMap<String, NoctoriumPlaylistFile>()
        var writes = 0
        override val description = "a place"
        override suspend fun list() = files.keys.toList()
        override suspend fun index() = files.values.map { NoctoriumPlaylistFile(id = it.id, title = "", updatedAtMillis = it.updatedAtMillis, deleted = it.deleted) }
        override suspend fun read(name: String) = files[name]?.let(NoctoriumPlaylistFile::encode)
        override suspend fun write(name: String, text: String) {
            val file = NoctoriumPlaylistFile.decode(text)!!
            if (file.updatedAtMillis > (files[name]?.updatedAtMillis ?: 0)) { files[name] = file; writes++ }
        }
    }

    private fun Place.sync(local: List<LocalPlaylist>, stones: Map<String, Long> = emptyMap(), at: Long = now + day) =
        runBlocking { NoctoriumPlaylistSync(this@sync, "x").sync(local, stones, at) }.local

    @Test
    fun `two devices syncing end up the same, and then quiet`() {
        val place = Place()
        var pc = listOf(emptyLikes().liked(yt("a"), now))
        var phone = listOf(emptyLikes().liked(sc("b"), now + 5))
        repeat(3) { pc = place.sync(pc, at = now + day + it); phone = place.sync(phone, at = now + day + it) }
        assertEquals(listOf("b", "a"), pc.single().names)
        assertEquals(pc.single().likes, phone.single().likes)
        val writes = place.writes
        repeat(3) { pc = place.sync(pc, at = now + 2 * day + it); phone = place.sync(phone, at = now + 2 * day + it) }
        assertEquals(writes, place.writes)
        assertEquals(1, place.sync(emptyList()).size, "a new device gets it")
    }

    @Test
    fun `deleted by an older Noctorium, it is put back`() {
        val place = Place()
        val mine = emptyLikes().liked(yt("a"), now)
        place.sync(listOf(mine))
        place.files.replaceAll { _, file -> file.copy(deleted = true, tracks = emptyList(), likes = null, updatedAtMillis = now + day) }
        assertEquals(listOf("a"), place.sync(listOf(mine), mapOf(LIKES_ID to now + day)).single().names)
        assertEquals(listOf("a"), place.files.values.single().tracks.map { it.title })
        assertNull(place.sync(emptyList(), mapOf(LIKES_ID to now)).single().tracks.find { it.title != "a" })
    }

    @Test
    fun `ten thousand songs are kept, merged in good time and fit the account`() {
        val art = "https://lh3.googleusercontent.com/" + "k".repeat(110) + "=w544-h544-l90-rj"
        val many = (1..10_050).map { yt("video%06d".format(it)).copy(title = "A song with a name of usual length $it", durationMs = 215_000, artworkUrl = art) }
        val start = System.nanoTime()
        val (likes, seen) = emptyLikes().withService(ServiceLikes(many, true), "me", null, now = now)
        assertEquals(MOST_LIKES, likes.trackCount)
        assertEquals(likes, mergeLikes(likes, likes.copy(updatedAtMillis = 5), now + 1))
        assertSame(likes, likes.withService(ServiceLikes(many, true), "me", seen, now = now + 1).first)
        assertTrue((System.nanoTime() - start) / 1_000_000 < 3_000)
        val five = likes.copy(tracks = likes.tracks.take(5_000), likes = LikesPart(likes.likes!!.at.entries.take(5_000).associate { it.key to it.value }))
        val size = NoctoriumPlaylistFile.encodeSmall(five.toFile("PC")).toByteArray().size
        assertTrue(size < 3 * 1024 * 1024, "5,000 songs are $size bytes")
        // All of it is more than the account takes: it gets the latest that fit, and nothing is lost here by reading that.
        var sent = ""
        runBlocking { AccountPlaylistCloud { _, _, body -> sent = body!!; 200 to "{}" }.write(likes.toFile("PC").fileName, NoctoriumPlaylistFile.encode(likes.toFile("PC"))) }
        assertTrue(sent.toByteArray().size in 2_500_000..2_950_000 && "\"format\":\"noctorium-playlist\"" in sent, "${sent.toByteArray().size}")
        val there = NoctoriumPlaylistFile.decode(sent)!!
        assertEquals(likes.tracks.take(there.tracks.size), there.tracks)
        assertEquals(likes, mergeLikes(likes, there.toLocal(), now + 2))
        println("LIKES fit=${there.tracks.size}")
        println("LIKES 5000 small=$size pretty=${NoctoriumPlaylistFile.encode(five.toFile("PC")).toByteArray().size} 10000=${NoctoriumPlaylistFile.encodeSmall(likes.toFile("PC")).toByteArray().size}")
    }
}