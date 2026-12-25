package app.noctorium.radio

import app.noctorium.language.t
import app.noctorium.domain.Track
import app.noctorium.domain.namesMatch
import kotlin.random.Random

/**
 * A radio for a mood: YouTube Music's radio from a song its search finds for [search]. YouTube Music's own mood pages
 * need a browse call this player does not make yet, so a search stands in for them.
 */
enum class Mood(label: String, val search: String) {
    FOCUS("Focus", "focus instrumental"),
    GYM("Gym", "workout motivation songs"),
    CHILL("Chill", "chill vibes songs"),
    PARTY("Party", "party hits"),
    SLEEP("Sleep", "calm sleep music"),
    SAD("Sad", "sad songs"),
    HAPPY("Happy", "happy upbeat songs"),
    ;

    private val labelInEnglish = label
    val label: String get() = t(labelInEnglish)
}

/** A radio's songs: the new ones it found, with some of the listener's own mixed in. */
object RadioMix {
    /**
     * [new] with about [familiarPercent] in a hundred of the songs taken from [familiar] instead, spread evenly through
     * it. The listener's own songs by an artist the radio plays come first, then the rest of [familiar] in its order
     * (liked and most played first, as it is given). Nothing in [out] -- songs thumbed down in this radio -- and no
     * song twice. At 0, the radio as it always was; at 100, only the listener's own songs, as many as the radio had.
     */
    fun mix(new: List<Track>, familiar: List<Track>, familiarPercent: Int, out: Set<String> = emptySet(), random: Random = Random.Default): List<Track> {
        val share = familiarPercent.coerceIn(0, 100)
        val fresh = new.filterNot { it.queueKey in out }.distinctBy(Track::queueKey)
        if (share == 0) return fresh
        val freshKeys = fresh.mapTo(HashSet(), Track::queueKey)
        val artists = fresh.flatMap { it.artists }.map { it.name }
        val (near, far) = familiar.filterNot { it.queueKey in out || it.queueKey in freshKeys }.distinctBy(Track::queueKey)
            .partition { song -> song.artists.any { a -> artists.any { namesMatch(it, a.name) } } }
        val own = near.shuffled(random) + far
        val total = fresh.size.coerceAtLeast(MIN_SONGS)
        val ownCount = minOf(own.size, (total * share + 50) / 100)
        val freshCount = minOf(fresh.size, (total * (100 - share) + 50) / 100)
        val size = ownCount + freshCount
        val result = ArrayList<Track>(size)
        var placedOwn = 0
        var placedFresh = 0
        // Spread evenly: an own song once the songs so far are owed one, so none bunch at the start.
        while (placedOwn < ownCount || placedFresh < freshCount) {
            val step = placedOwn + placedFresh + 1
            val ownDue = placedOwn < ownCount && (placedFresh >= freshCount || step * ownCount / size > placedOwn)
            if (ownDue) result += own[placedOwn++] else result += fresh[placedFresh++]
        }
        return result
    }

    /** At least this many songs a radio starts with when the listener's own fill some of it. */
    const val MIN_SONGS = 25
}
