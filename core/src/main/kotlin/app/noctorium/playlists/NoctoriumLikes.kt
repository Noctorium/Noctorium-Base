package app.noctorium.playlists

import app.noctorium.core.likeKey
import app.noctorium.domain.ProviderType
import app.noctorium.domain.Track
import app.noctorium.language.t
import kotlinx.serialization.Serializable

/*
 * Likes: one playlist of every song the listener liked, on YouTube Music, on SoundCloud and with Noctorium's own heart.
 *
 * It is a Noctorium playlist under an id of its own, so the Library, playing it, downloads and syncing are what they
 * are for any other. What it has over them is when each song was liked and unliked: two devices that both changed it
 * are brought together song by song, where any other playlist is whichever copy is newer.
 */

const val LIKES_ID = "noctorium-likes"

/** As many songs as it keeps, the latest. */
const val MOST_LIKES = 10_000

/** By [likesKey], in milliseconds: when each song in it was liked, and when each one not in it any more was unliked. */
@Serializable
data class LikesPart(val at: Map<String, Long> = emptyMap(), val gone: Map<String, Long> = emptyMap())

val LocalPlaylist.isLikes: Boolean get() = id == LIKES_ID

private val Track.service get() = if (provider == ProviderType.YOUTUBE_VIDEO) ProviderType.YOUTUBE_MUSIC else provider

/** The services its songs are from, the two that fill it first: what it can be narrowed to with [shown]. */
fun LocalPlaylist.services(): List<ProviderType> =
    tracks.mapTo(LinkedHashSet()) { it.service }.sortedBy { listOf(ProviderType.YOUTUBE_MUSIC, ProviderType.SOUNDCLOUD).indexOf(it).mod(9) }

/** As a page shows it: with one [service]'s songs alone, where one is chosen, and Likes named in today's language. */
fun LocalPlaylist.shown(service: ProviderType? = null): LocalPlaylist = copy(
    title = if (isLikes) t("Likes") else title,
    tracks = if (service == null) tracks else tracks.filter { it.service == service },
)

/**
 * What a song is in Likes. The heart's own key, but for SoundCloud, where a phone knows a song by its address and the
 * account lists it by number: both carry the address.
 */
fun likesKey(track: Track): String {
    if (track.provider != ProviderType.SOUNDCLOUD) return likeKey(track)
    val path = track.sourceUrl.substringAfter("soundcloud.com/", "").substringBefore('?').substringBefore('#').trim('/')
    return if ('/' in path) "sc:${path.lowercase()}" else likeKey(track)
}

fun emptyLikes(): LocalPlaylist = LocalPlaylist.create("Likes", synced = true).copy(id = LIKES_ID, title = t("Likes"), updatedAtMillis = 1, likes = LikesPart())

/**
 * The songs and times as they are, whoever wrote them last: a Noctorium from before Likes knows nothing of the times,
 * so a song of its without one is as old as its copy.
 */
private fun LocalPlaylist.part(): LikesPart {
    val said = likes ?: LikesPart()
    val at = tracks.associate { track -> likesKey(track).let { it to (said.at[it] ?: updatedAtMillisOrSeconds()) } }
    return LikesPart(at, said.gone)
}

/** Likes from [songs] by key, [at] and [gone], the latest first; [this] itself where that is what it already was. */
private fun LocalPlaylist.with(songs: Map<String, Track>, at: Map<String, Long>, gone: Map<String, Long>, now: Long): LocalPlaylist {
    val order = at.entries.sortedWith(compareByDescending<Map.Entry<String, Long>> { it.value }.thenBy { it.key }).take(MOST_LIKES)
    val part = LikesPart(order.associate { it.key to it.value }, gone.filter { (key, _) -> key !in at })
    val tracks = order.map { songs.getValue(it.key) }
    if (part == likes && tracks == this.tracks) return this
    val stamp = maxOf(now, updatedAtMillisOrSeconds() + 1)
    return copy(tracks = tracks, likes = part, updatedAtMillis = stamp, updatedAtEpochSeconds = stamp / 1000)
}

fun LocalPlaylist.liked(track: Track, now: Long = System.currentTimeMillis()): LocalPlaylist {
    val part = part()
    val key = likesKey(track)
    if (key in part.at) return this
    // Later than the unliking it undoes and than every song there, whichever device's clock those were by: it goes on top.
    val at = maxOf(now, (part.gone[key] ?: 0) + 1, (part.at.values.maxOrNull() ?: 0) + 1)
    return with(tracks.associateBy(::likesKey) + (key to track), part.at + (key to at), part.gone - key, now)
}

fun LocalPlaylist.unliked(keys: Set<String>, now: Long = System.currentTimeMillis()): LocalPlaylist {
    val part = part()
    val out = keys intersect part.at.keys
    if (out.isEmpty()) return this
    return with(tracks.associateBy(::likesKey), part.at - out, part.gone + out.associateWith { maxOf(now, part.at.getValue(it)) }, now)
}

/** What a service lists as liked, its latest first. [complete] only where that is all of it. */
data class ServiceLikes(val tracks: List<Track>, val complete: Boolean)

/** What one service last listed in full, for telling what has gone from it since. [account]: whose list it was. */
@Serializable
data class SeenLikes(val account: String, val keys: Set<String>, /** The last list was missing most of this. */ val doubted: Boolean = false)

/**
 * Likes with what a service lists now.
 *
 * A song new there goes in where the service has it: on top, or behind the song it is listed after. A song is taken
 * out only when a full list for the same account had it before and one now does not, so nothing liked elsewhere, by
 * another account or while signed out is ever taken for an unlike. An empty list takes out nothing, and one missing
 * more than half has to be read twice: services do fail that way. [recent] are hearts given or taken a moment ago,
 * which a service's list can be minutes behind on.
 */
fun LocalPlaylist.withService(
    listed: ServiceLikes,
    account: String,
    seen: SeenLikes?,
    recent: Map<String, Boolean> = emptyMap(),
    now: Long = System.currentTimeMillis(),
): Pair<LocalPlaylist, SeenLikes?> {
    if (listed.tracks.isEmpty()) return this to seen
    val part = part()
    val songs = tracks.associateByTo(HashMap(), ::likesKey)
    val at = LinkedHashMap(part.at)
    val gone = HashMap(part.gone)
    val keys = listed.tracks.map(::likesKey)
    // The services do not all say when. The first time, a song a minute, so two services' lists end up one in another.
    val step = if (seen == null && keys.none { it in at }) 60_000L else 1L
    var after: Long? = null
    listed.tracks.forEachIndexed { i, track ->
        val key = keys[i]
        if (recent[key] == false) return@forEachIndexed
        if (key !in at) {
            val time = after?.minus(step) ?: now
            // Unliked on another device, which told the service: a list read a little before that still has it.
            if ((gone[key] ?: 0) > now - RECENTLY) return@forEachIndexed
            at[key] = maxOf(time, (gone.remove(key) ?: 0) + 1)
            songs[key] = track
        }
        after = at.getValue(key)
    }
    if (!listed.complete) return with(songs, at, gone, now) to seen
    val before = seen?.takeIf { it.account == account }
    val missing = before?.keys.orEmpty() - keys.toSet()
    if (before != null && !before.doubted && missing.size > 10 && missing.size * 2 > before.keys.size) {
        return with(songs, at, gone, now) to before.copy(doubted = true)
    }
    for (key in missing) {
        if (recent[key] == true) continue
        val since = at.remove(key) ?: continue
        gone[key] = maxOf(now, since)
    }
    return with(songs, at, gone, now) to SeenLikes(account, keys.toSet())
}

/** How long a service's list may still show what was changed on another device. */
private const val RECENTLY = 10 * 60_000L

/**
 * Two devices' Likes as one. A song is in it when it was liked after it was last unliked anywhere; where both have it,
 * the earlier time stands, so a device that only just read the same lists does not put them all on top.
 *
 * [theirs] null, or deleted by a Noctorium that did not know better, leaves this one as it is, to be written again.
 */
fun mergeLikes(mine: LocalPlaylist?, theirs: LocalPlaylist?, now: Long = System.currentTimeMillis()): LocalPlaylist? {
    if (mine == null || theirs == null) return theirs ?: mine
    val a = mine.part()
    // An older Noctorium wrote it last: its songs without a time of their own are as they are here.
    val b = theirs.part().let { part -> if (theirs.likes == null) part.copy(at = part.at.mapValues { (key, at) -> a.at[key] ?: at }) else part }
    val gone = (a.gone.keys + b.gone.keys).associateWith { maxOf(a.gone[it] ?: 0, b.gone[it] ?: 0) }.filterValues { now - it < TOMBSTONE_LIFETIME_MILLIS }
    val at = (a.at.keys + b.at.keys).mapNotNull { key ->
        listOfNotNull(a.at[key], b.at[key]).filter { it > (gone[key] ?: Long.MIN_VALUE) }.minOrNull()?.let { key to it }
    }.toMap()
    val newer = if (theirs.updatedAtMillisOrSeconds() > mine.updatedAtMillisOrSeconds()) theirs else mine
    // The newer copy's own songs, so that one with nothing to add is taken as it is rather than written back and forth.
    val songs = (if (newer === mine) theirs else mine).tracks.associateBy(::likesKey) + newer.tracks.associateBy(::likesKey)
    return newer.with(songs, at, gone, maxOf(now, mine.updatedAtMillisOrSeconds() + 1, theirs.updatedAtMillisOrSeconds() + 1)).copy(title = t("Likes"))
}