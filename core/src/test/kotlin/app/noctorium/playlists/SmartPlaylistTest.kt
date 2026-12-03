package app.noctorium.playlists

import app.noctorium.domain.Artist
import app.noctorium.domain.ProviderType
import app.noctorium.domain.Track
import app.noctorium.history.HistoryEntry
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

class SmartPlaylistTest {
    private val now = 1_000L * 86_400_000L
    private fun daysAgo(days: Int) = now - days * 86_400_000L

    private fun song(id: String, artist: String = "Saltmarsh", seconds: Long = 200, provider: ProviderType = ProviderType.SOUNDCLOUD) =
        Track(provider, id, "Song $id", listOf(Artist(artist, artist, provider)), durationMs = seconds * 1000, sourceUrl = "https://example.com/$id")

    private val a = song("a")
    private val b = song("b", artist = "Odile Brandt", seconds = 120)
    private val c = song("c", provider = ProviderType.YOUTUBE_VIDEO)
    private val d = song("d")

    // a: three listens this week; b: once, long ago; c: once, yesterday, its first; d: only in a playlist.
    private val history = listOf(
        HistoryEntry(a, daysAgo(1)), HistoryEntry(a, daysAgo(2)), HistoryEntry(a, daysAgo(3)),
        HistoryEntry(b, daysAgo(200)),
        HistoryEntry(c, daysAgo(1)),
    )
    private val playlists = listOf(LocalPlaylist("p", "Mine", tracks = listOf(d, a)))
    private val liked = setOf(b.queueKey, d.queueKey)

    private fun pick(vararg rules: SmartRule, all: Boolean = true, order: SmartOrder = SmartOrder.MOST_PLAYED, limit: Int = 50) =
        SmartPlaylists.tracks(SmartRules(rules.toList(), all, limit, order), history, playlists, { it.queueKey in liked }, now, Random(1)).map { it.id }

    @Test
    fun `every song known is a candidate, most played first`() = assertEquals(listOf("a", "b", "c", "d"), pick())

    @Test
    fun `on repeat is played lately and often`() =
        assertEquals(listOf("a"), pick(SmartRule(SmartRuleKind.PLAYED_WITHIN_DAYS, 30), SmartRule(SmartRuleKind.PLAYED_AT_LEAST, 3)))

    @Test
    fun `forgotten likes include liked songs never played here`() =
        assertEquals(setOf("b", "d"), pick(SmartRule(SmartRuleKind.LIKED), SmartRule(SmartRuleKind.NOT_PLAYED_WITHIN_DAYS, 90)).toSet())

    @Test
    fun `new to you is first heard lately`() = assertEquals(listOf("c"), pick(SmartRule(SmartRuleKind.NEW_WITHIN_DAYS, 2)))

    @Test
    fun `any rule matching is enough when asked`() =
        assertEquals(setOf("b", "c"), pick(SmartRule(SmartRuleKind.ARTIST, text = "odile brandt"), SmartRule(SmartRuleKind.SERVICE, text = "YOUTUBE_MUSIC"), all = false).toSet())

    @Test
    fun `length rules leave out songs of no known length`() {
        assertEquals(listOf("b"), pick(SmartRule(SmartRuleKind.SHORTER_THAN_SECONDS, 150)))
        assertEquals(listOf("a", "c", "d"), pick(SmartRule(SmartRuleKind.LONGER_THAN_SECONDS, 150)))
    }

    @Test
    fun `orders and the limit`() {
        assertEquals(listOf("a", "c"), pick(order = SmartOrder.LAST_PLAYED, limit = 2))
        assertEquals(listOf("d", "b"), pick(order = SmartOrder.LONGEST_AGO, limit = 2))
    }

    @Test
    fun `another smart playlist adds no songs`() {
        val smart = LocalPlaylist("s", "Smart", tracks = listOf(song("z")), smart = SmartRules())
        val ids = SmartPlaylists.tracks(SmartRules(), history, playlists + smart, { false }, now).map { it.id }
        assertEquals(false, "z" in ids)
    }
}
