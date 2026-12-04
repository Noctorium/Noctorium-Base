package app.noctorium.radio

import app.noctorium.domain.Artist
import app.noctorium.domain.ProviderType
import app.noctorium.domain.Track
import java.time.LocalDate
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DiscoveryTest {
    private fun song(id: String, artist: String) =
        Track(ProviderType.YOUTUBE_MUSIC, id, "Song $id", listOf(Artist(artist, artist, ProviderType.YOUTUBE_MUSIC)), sourceUrl = "https://example.com/$id")

    @Test
    fun `nothing heard, no seed's own songs, and at most two by anyone`() {
        val radio = listOf(song("a1", "Seed")) + (1..10).map { song("x$it", "Same One") } + (1..10).map { song("y$it", "Other $it") }
        val picked = Discovery.pick(listOf(radio), heard = setOf(song("y1", "Other 1").queueKey), seeds = listOf("seed"), random = Random(1))
        assertTrue(picked.none { it.artistLine == "Seed" })
        assertTrue(picked.none { it.id == "y1" })
        assertEquals(2, picked.count { it.artistLine == "Same One" })
        assertEquals(picked.size, picked.distinctBy { it.queueKey }.size)
    }

    @Test
    fun `every radio gets its turn, up to thirty`() {
        val radios = (1..3).map { r -> (1..40).map { song("r$r-$it", "Artist $r-$it") } }
        val picked = Discovery.pick(radios, emptySet(), emptyList(), Random(2))
        assertEquals(Discovery.SIZE, picked.size)
        (1..3).forEach { r -> assertEquals(10, picked.count { it.id.startsWith("r$r-") }) }
    }

    @Test
    fun `seeds are the most played first, then the liked, none twice`() {
        val seeds = Discovery.seeds(listOf("b", "a", "B", "c", "b"), liked = listOf("A", "d", "e", "f"))
        assertEquals(listOf("b", "a", "c", "d", "e"), seeds)
    }

    @Test
    fun `made again each Monday`() {
        val sunday = LocalDate.of(2026, 12, 6)
        val week = Discovery.week(sunday)
        assertFalse(Discovery.due(week, sunday))
        assertFalse(Discovery.due(week, sunday.minusDays(6)), "the Monday before is the same week")
        assertTrue(Discovery.due(week, sunday.plusDays(1)))
        assertTrue(Discovery.due(null, sunday))
    }

    @Test
    fun `interleaving takes each list in turn`() {
        val a = listOf(song("1", "A"), song("2", "A"))
        val b = listOf(song("3", "B"))
        assertEquals(listOf("1", "3", "2"), interleave(listOf(a, b)).map { it.id })
    }
}
