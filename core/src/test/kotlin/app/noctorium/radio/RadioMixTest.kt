package app.noctorium.radio

import app.noctorium.domain.Artist
import app.noctorium.domain.ProviderType
import app.noctorium.domain.Track
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RadioMixTest {
    private fun song(id: String, artist: String) =
        Track(ProviderType.YOUTUBE_MUSIC, id, "Song $id", listOf(Artist(artist, artist, ProviderType.YOUTUBE_MUSIC)), sourceUrl = "https://example.com/$id")

    private val new = (1..30).map { song("n$it", "Stranger $it") } + song("n0", "Saltmarsh")
    private val own = listOf(song("o1", "Nobody"), song("o2", "Saltmarsh"), song("o3", "Nobody"), song("n1", "Stranger 1"))

    @Test
    fun `at 0 a radio is the new songs alone, as it always was`() {
        assertEquals(new, RadioMix.mix(new, own, 0))
    }

    @Test
    fun `the share asked for is spread through the radio, own songs by the radio's artists first`() {
        val mixed = RadioMix.mix(new, own, 10, random = Random(1))
        val ownIds = mixed.filter { it.id.startsWith("o") }.map { it.id }
        // A tenth of 31 is 3: Saltmarsh's song first, as the radio plays Saltmarsh, then the rest in their order.
        assertEquals(listOf("o2", "o1", "o3"), ownIds)
        assertEquals(31, mixed.size)
        assertEquals(mixed.size, mixed.distinctBy { it.queueKey }.size)
        // Not bunched at the start: the first own song comes after some new ones.
        assertTrue(mixed.indexOfFirst { it.id.startsWith("o") } > 3)
    }

    @Test
    fun `at 100 only the listener's own songs, and a thumbed-down song never`() {
        val mixed = RadioMix.mix(new, own, 100, out = setOf(own[0].queueKey))
        assertEquals(listOf("o2", "o3"), mixed.map { it.id })
        assertTrue(RadioMix.mix(new, own, 0, out = setOf(new[0].queueKey)).none { it.queueKey == new[0].queueKey })
    }
}
