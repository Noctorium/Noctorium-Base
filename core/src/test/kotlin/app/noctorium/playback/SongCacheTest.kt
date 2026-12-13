package app.noctorium.playback

import app.noctorium.domain.ProviderType
import app.noctorium.domain.Track
import java.nio.file.Files
import java.nio.file.attribute.FileTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SongCacheTest {
    private val folder = Files.createTempDirectory("song-cache")
    private val cache = SongCache { folder }

    private fun song(id: String) = Track(provider = ProviderType.YOUTUBE_MUSIC, id = id, title = id, artists = emptyList(), sourceUrl = "https://music.youtube.com/watch?v=$id")

    private fun save(id: String, kb: Int, playedAt: Long): Track {
        val track = song(id)
        val part = cache.partFor(track)!!
        Files.write(part, ByteArray(kb * 1024))
        assertTrue(cache.keep(track, part))
        Files.setLastModifiedTime(cache.file(track)!!, FileTime.fromMillis(playedAt))
        return track
    }

    @Test
    fun `a kept song is found again and a part is not`() {
        val track = song("a")
        val part = cache.partFor(track)!!
        Files.write(part, ByteArray(64 * 1024))
        assertNull(cache.file(track))
        assertTrue(cache.keep(track, part))
        assertNotNull(cache.file(track))
        assertFalse(Files.exists(part))
    }

    @Test
    fun `over its size the songs played longest ago go first`() {
        cache.maxBytes = 200 * 1024L
        val old = save("old", 100, 1_000)
        val middle = save("middle", 100, 2_000)
        val new = save("new", 100, 3_000)
        assertNull(cache.file(old))
        assertNotNull(cache.file(middle))
        assertNotNull(cache.file(new))
    }

    @Test
    fun `an empty save, a station and the cache off keep nothing`() {
        val track = song("b")
        val part = cache.partFor(track)!!
        Files.write(part, ByteArray(10))
        assertFalse(cache.keep(track, part))
        assertNull(cache.file(track))
        assertNull(cache.partFor(track.copy(provider = ProviderType.RADIO)))
        cache.on = false
        assertNull(cache.partFor(track))
    }

    @Test
    fun `clearing empties it`() {
        save("c", 64, 1_000)
        assertEquals(64 * 1024L, cache.bytes())
        cache.clear()
        assertEquals(0L, cache.bytes())
    }

    @Test
    fun `a song saved ahead is named for what it is`() {
        assertEquals("webm", SongCache.extensionOf("https://rr2.googlevideo.com/videoplayback?itag=251&mime=audio%2Fwebm&clen=1"))
        assertEquals("m4a", SongCache.extensionOf("https://rr2.googlevideo.com/videoplayback?itag=140&mime=audio%2Fmp4"))
        assertEquals("mp3", SongCache.extensionOf("https://cf-media.sndcdn.com/abc.128.mp3?Policy=x"))
        assertEquals("audio", SongCache.extensionOf("https://example.com/stream?id=4"))
        // Found again by its name whatever its type, as the player looks for it.
        val track = song("w")
        val part = cache.partFor(track, "webm")!!
        Files.write(part, ByteArray(32 * 1024))
        assertTrue(cache.keep(track, part))
        assertEquals("webm", cache.file(track)!!.fileName.toString().substringAfterLast('.'))
    }
}