package app.noctorium.radio

import app.noctorium.domain.Track
import java.time.LocalDate
import java.time.temporal.IsoFields
import kotlin.random.Random

/**
 * "Discover weekly": songs the listener has not heard, from radios of the artists they play most (or, new, the ones
 * they said they like), made again once a week. The picking is here; finding the radios is [app.noctorium.core.AppState]'s.
 */
object Discovery {
    const val TITLE = "Discover weekly"
    const val SIZE = 30
    const val PER_ARTIST = 2
    /** The artists whose radios it is made from. */
    const val SEEDS = 5

    /** The week [day] is in, Monday to Sunday, as "2026-W49": a new one is made when this changes. */
    fun week(day: LocalDate): String =
        "%d-W%02d".format(day.get(IsoFields.WEEK_BASED_YEAR), day.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))

    fun due(lastWeek: String?, today: LocalDate): Boolean = lastWeek != week(today)

    /**
     * The artists to make it from: those played most (by plays, given as [played] artist names, one a play), then the
     * [liked] ones to fill up, at most [SEEDS], none twice whatever its case.
     */
    fun seeds(played: List<String>, liked: List<String>): List<String> {
        val most = played.filter(String::isNotBlank).groupingBy { it.lowercase() }.eachCount()
            .entries.sortedByDescending { it.value }.map { entry -> played.first { it.lowercase() == entry.key } }
        return (most + liked).distinctBy { it.lowercase() }.take(SEEDS)
    }

    /**
     * Up to [SIZE] songs from [radios] -- each a seed's radio, in order -- leaving out every song in [heard] (queue keys
     * of history, likes and downloads) and the seeds' own songs, with at most [PER_ARTIST] by any one artist. Taken
     * from the radios in turn, so one long radio does not crowd out the rest, then shuffled.
     */
    fun pick(radios: List<List<Track>>, heard: Set<String>, seeds: List<String>, random: Random = Random.Default): List<Track> {
        val seedNames = seeds.map { it.lowercase() }.toSet()
        val fresh = radios.map { radio ->
            radio.filter { it.queueKey !in heard && it.artistLine.lowercase() !in seedNames && it.artists.none { a -> a.name.lowercase() in seedNames } }
                .distinctBy { it.queueKey }.iterator()
        }
        val perArtist = mutableMapOf<String, Int>()
        val chosen = LinkedHashMap<String, Track>()
        while (chosen.size < SIZE && fresh.any { it.hasNext() }) {
            for (radio in fresh) {
                while (radio.hasNext()) {
                    val track = radio.next()
                    val artist = track.artistLine.lowercase()
                    if (track.queueKey in chosen || (perArtist[artist] ?: 0) >= PER_ARTIST) continue
                    perArtist[artist] = (perArtist[artist] ?: 0) + 1
                    chosen[track.queueKey] = track
                    break
                }
                if (chosen.size >= SIZE) break
            }
        }
        return chosen.values.shuffled(random)
    }
}

/** The first of each list, then the second of each, and so on: no song twice. */
fun interleave(lists: List<List<Track>>): List<Track> =
    (0 until (lists.maxOfOrNull { it.size } ?: 0)).flatMap { at -> lists.mapNotNull { it.getOrNull(at) } }.distinctBy { it.queueKey }
