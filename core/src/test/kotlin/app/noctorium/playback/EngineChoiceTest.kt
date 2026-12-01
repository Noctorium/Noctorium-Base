package app.noctorium.playback

import app.noctorium.domain.ProviderType
import app.noctorium.domain.Track
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EngineChoiceTest {
    private class Finder(var answer: suspend () -> FoundAudio = { FoundAudio("https://audio") }) : SongFinder {
        @Volatile var closed = false
        var songs: List<Track> = emptyList()
        override suspend fun search(provider: ProviderType, query: String, limit: Int) = songs
        override suspend fun audio(sourceUrl: String) = answer()
        override suspend fun forget(sourceUrl: String?) = Unit
        override fun close() { closed = true }
    }

    @Test
    fun `nothing is started or asked until it is chosen`() = runBlocking {
        var started = 0
        val choice = EngineChoice { started++; Finder() }
        assertNull(choice.audio("https://song"))
        assertNull(choice.search(ProviderType.YOUTUBE_MUSIC, "x", 5))
        assertFalse(choice.choose(false))
        assertEquals(0, started)
        assertTrue(choice.choose(true))
        assertFalse(choice.choose(true))
        assertEquals("https://audio", choice.audio("https://song")?.address)
        assertEquals(1, started)
    }

    @Test
    fun `put back to the original, it is closed and asked no more`() = runBlocking {
        val finder = Finder()
        val choice = EngineChoice { finder }
        choice.choose(true)
        choice.audio("https://song")
        choice.choose(false)
        assertNull(choice.audio("https://song"))
        withTimeout(5_000) { while (!finder.closed) delay(10) }
    }

    @Test
    fun `an engine that cannot start, fails or finds nothing leaves it to the original`() = runBlocking {
        val missing = EngineChoice { throw UnsatisfiedLinkError("not for this computer") }
        missing.choose(true)
        assertNull(missing.audio("https://song"))
        val failing = EngineChoice { Finder { error("refused") } }
        failing.choose(true)
        assertNull(failing.audio("https://song"))
        assertNull(failing.search(ProviderType.YOUTUBE_MUSIC, "x", 5))
    }

    @Test
    fun `a song the player was refused is the original's next time, and the engine's after that`() = runBlocking {
        val choice = EngineChoice { Finder() }
        choice.choose(true)
        assertEquals("https://audio", choice.audio("https://song")?.address)
        choice.forget("https://song")
        assertNull(choice.audio("https://song"))
        assertEquals("https://audio", choice.audio("https://song")?.address)
        // Nothing of the engine's to forget.
        choice.forget("https://another")
        assertEquals("https://audio", choice.audio("https://another")?.address)
    }

    @Test
    fun `being called off is not a failure`() = runBlocking {
        val choice = EngineChoice { Finder { awaitCancellation() } }
        choice.choose(true)
        val asked = async { choice.audio("https://song") }
        yield()
        asked.cancel()
        asked.join()
        assertTrue(asked.isCancelled)
    }

    @Test
    fun `its songs are known by the ids and addresses the original engine gives them`() {
        val music = trackFrom(ProviderType.YOUTUBE_MUSIC, "https://www.youtube.com/watch?v=dwDns8x3Jb4", "Around the World", "Daft Punk - Topic", 429_000, null)!!
        assertEquals("YOUTUBE_MUSIC:dwDns8x3Jb4", music.queueKey)
        assertEquals("https://music.youtube.com/watch?v=dwDns8x3Jb4", music.sourceUrl)
        assertEquals("Daft Punk", music.artistLine)
        assertEquals("https://i.ytimg.com/vi/dwDns8x3Jb4/hqdefault.jpg", music.artworkUrl)
        val cloud = trackFrom(ProviderType.SOUNDCLOUD, "https://soundcloud.com/forss/flickermood", "Flickermood", "", null, null)!!
        assertEquals("forss/flickermood", cloud.id)
        assertEquals(emptyList(), cloud.artists)
        assertNull(cloud.artworkUrl)
        assertNull(trackFrom(ProviderType.YOUTUBE_VIDEO, "https://www.youtube.com/playlist?list=x", "Not a song", "", null, null))
    }
}
