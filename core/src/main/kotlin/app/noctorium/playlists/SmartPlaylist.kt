package app.noctorium.playlists

import app.noctorium.language.t
import app.noctorium.domain.ProviderType
import app.noctorium.domain.Track
import app.noctorium.domain.namesMatch
import app.noctorium.history.HistoryEntry
import kotlinx.serialization.Serializable
import kotlin.random.Random

/** What one rule of a smart playlist asks of a song. [SmartRule.number] and [SmartRule.text] are its one value. */
@Serializable
enum class SmartRuleKind(label: String) {
    LIKED("Liked"),
    NOT_LIKED("Not liked"),
    /** Played at least once in the last [SmartRule.number] days. */
    PLAYED_WITHIN_DAYS("Played in the last … days"),
    /** Not played in the last [SmartRule.number] days: played longer ago, or only in a playlist so far. */
    NOT_PLAYED_WITHIN_DAYS("Not played in the last … days"),
    /** First heard in the last [SmartRule.number] days. */
    NEW_WITHIN_DAYS("First played in the last … days"),
    /** Played at least [SmartRule.number] times, ever. */
    PLAYED_AT_LEAST("Played at least … times"),
    /** From the service named by its code in [SmartRule.text], YouTube Music and YouTube counted as one. */
    SERVICE("From the service"),
    ARTIST("By the artist"),
    SHORTER_THAN_SECONDS("Shorter than … seconds"),
    LONGER_THAN_SECONDS("Longer than … seconds"),
    ;

    private val labelInEnglish = label
    val label: String get() = t(labelInEnglish)
}

@Serializable
data class SmartRule(val kind: SmartRuleKind, val number: Int = 0, val text: String = "")

@Serializable
enum class SmartOrder(label: String) {
    MOST_PLAYED("Most played"),
    LAST_PLAYED("Played most lately"),
    LONGEST_AGO("Played longest ago"),
    RANDOM("Shuffled"),
    TITLE("By title"),
    ;

    private val labelInEnglish = label
    val label: String get() = t(labelInEnglish)
}

/** A smart playlist's rules: every one of them or any, at most [limit] songs, in [order]. */
@Serializable
data class SmartRules(
    val rules: List<SmartRule> = emptyList(),
    val matchAll: Boolean = true,
    val limit: Int = 50,
    val order: SmartOrder = SmartOrder.MOST_PLAYED,
)

object SmartPlaylists {
    const val MAX_LIMIT = 500
    private const val DAY_MS = 86_400_000L

    /** Six to start from, offered when a smart playlist is made. */
    val READY_MADE: List<Pair<String, SmartRules>> get() = listOf(
        t("On repeat") to SmartRules(listOf(SmartRule(SmartRuleKind.PLAYED_WITHIN_DAYS, 30), SmartRule(SmartRuleKind.PLAYED_AT_LEAST, 3)), limit = 50),
        t("Forgotten likes") to SmartRules(listOf(SmartRule(SmartRuleKind.LIKED), SmartRule(SmartRuleKind.NOT_PLAYED_WITHIN_DAYS, 90)), order = SmartOrder.RANDOM),
        t("New to you") to SmartRules(listOf(SmartRule(SmartRuleKind.NEW_WITHIN_DAYS, 7)), order = SmartOrder.LAST_PLAYED),
        t("Rediscover") to SmartRules(listOf(SmartRule(SmartRuleKind.PLAYED_AT_LEAST, 3), SmartRule(SmartRuleKind.NOT_PLAYED_WITHIN_DAYS, 60)), order = SmartOrder.RANDOM),
        t("Short songs") to SmartRules(listOf(SmartRule(SmartRuleKind.SHORTER_THAN_SECONDS, 150)), order = SmartOrder.RANDOM),
        t("Liked mix") to SmartRules(listOf(SmartRule(SmartRuleKind.LIKED)), limit = 100, order = SmartOrder.RANDOM),
    )

    /** One song Noctorium knows, with its listens, newest first. */
    private class Known(val track: Track, val plays: List<Long>)

    /**
     * The songs [rules] choose, from every song Noctorium knows on this device: the history's and the playlists'.
     * A song played on several services is several songs, as it is everywhere else in Noctorium.
     */
    fun tracks(
        rules: SmartRules,
        history: List<HistoryEntry>,
        playlists: List<LocalPlaylist>,
        isLiked: (Track) -> Boolean,
        now: Long = System.currentTimeMillis(),
        random: Random = Random.Default,
    ): List<Track> {
        val plays = history.groupBy { it.track.queueKey }
        val known = LinkedHashMap<String, Known>()
        plays.forEach { (key, listens) -> known[key] = Known(listens.first().track, listens.map { it.playedAt }.sortedDescending()) }
        playlists.filter { it.smart == null }.flatMap { it.tracks }.forEach { track -> known.getOrPut(track.queueKey) { Known(track, emptyList()) } }
        val chosen = known.values.filter { song ->
            val answers = rules.rules.map { matches(it, song, isLiked, now) }
            answers.isEmpty() || if (rules.matchAll) answers.all { it } else answers.any { it }
        }
        val ordered = when (rules.order) {
            SmartOrder.MOST_PLAYED -> chosen.sortedByDescending { it.plays.size }
            SmartOrder.LAST_PLAYED -> chosen.sortedByDescending { it.plays.firstOrNull() ?: 0 }
            SmartOrder.LONGEST_AGO -> chosen.sortedBy { it.plays.firstOrNull() ?: 0 }
            SmartOrder.RANDOM -> chosen.shuffled(random)
            SmartOrder.TITLE -> chosen.sortedBy { it.track.title.lowercase() }
        }
        return ordered.take(rules.limit.coerceIn(1, MAX_LIMIT)).map { it.track }
    }

    private fun matches(rule: SmartRule, song: Known, isLiked: (Track) -> Boolean, now: Long): Boolean {
        val since = now - rule.number * DAY_MS
        val length = song.track.durationMs
        return when (rule.kind) {
            SmartRuleKind.LIKED -> isLiked(song.track)
            SmartRuleKind.NOT_LIKED -> !isLiked(song.track)
            SmartRuleKind.PLAYED_WITHIN_DAYS -> song.plays.any { it >= since }
            SmartRuleKind.NOT_PLAYED_WITHIN_DAYS -> song.plays.none { it >= since }
            SmartRuleKind.NEW_WITHIN_DAYS -> song.plays.isNotEmpty() && song.plays.last() >= since
            SmartRuleKind.PLAYED_AT_LEAST -> song.plays.size >= rule.number
            SmartRuleKind.SERVICE -> sameService(song.track.provider, rule.text)
            SmartRuleKind.ARTIST -> rule.text.isNotBlank() && song.track.artists.any { namesMatch(it.name, rule.text) }
            SmartRuleKind.SHORTER_THAN_SECONDS -> length != null && length > 0 && length < rule.number * 1000L
            SmartRuleKind.LONGER_THAN_SECONDS -> length != null && length > rule.number * 1000L
        }
    }

    private fun sameService(provider: ProviderType, code: String): Boolean {
        val youTube = setOf(ProviderType.YOUTUBE_MUSIC.name, ProviderType.YOUTUBE_VIDEO.name)
        return provider.name == code || (provider.name in youTube && code in youTube)
    }
}
