package app.noctorium.together

import app.noctorium.language.t
import app.noctorium.domain.Artist
import app.noctorium.domain.ProviderType
import app.noctorium.domain.Track
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Where rooms are: the `noctorium-listen` Vercel project, or `NOCTORIUM_LISTEN_URL` while one is being made. */
fun defaultListenUrl(): String =
    System.getenv("NOCTORIUM_LISTEN_URL")?.trim()?.trimEnd('/')?.takeIf(String::isNotBlank) ?: "https://listen.noctorium.xyz"

/** A song in a room's queue, as the server says it. [item] tells two of the same song apart. */
@Serializable
data class RoomSong(
    val provider: String,
    val id: String,
    val title: String,
    val artist: String = "",
    val durationMs: Long? = null,
    val artwork: String? = null,
    val url: String,
    val item: String = "",
    /** Who added it. */
    val by: String = "",
) {
    /** The song to play, or null for one from a service this Noctorium does not know. */
    fun toTrack(): Track? {
        val type = ProviderType.entries.firstOrNull { it.name == provider } ?: return null
        return Track(
            provider = type,
            id = id,
            title = title,
            artists = listOf(Artist(artist, artist, type)).filter { it.name.isNotBlank() },
            durationMs = durationMs,
            artworkUrl = artwork,
            sourceUrl = url,
        )
    }
}

@Serializable
data class RoomMember(val id: Long, val name: String, val avatar: String? = null, val host: Boolean = false)

/** The room itself. Where its song is, is where it was at [since], by the server's clock, and worked out from there. */
@Serializable
data class Room(
    val hostId: Long,
    val everyone: Boolean = true,
    val queue: List<RoomSong> = emptyList(),
    val at: Int = 0,
    val playing: Boolean = false,
    val positionMs: Long = 0,
    val since: Long = 0,
    /** A party: anybody with [TogetherState.partyLink] and a Noctorium account may add songs from their phone's browser. */
    val party: Boolean = false,
) {
    val song: RoomSong? get() = queue.getOrNull(at)

    fun positionAt(serverNow: Long): Long = (if (playing) positionMs + (serverNow - since) else positionMs).coerceAtLeast(0)
}

/** A room at one moment, with everybody in it. */
@Serializable
data class RoomView(val code: String, val version: Int, val now: Long = 0, val room: Room, val members: List<RoomMember> = emptyList())

/** What a player shows of Listen Together. */
data class TogetherState(
    /** The room this player is in, as it last said. Null outside one. */
    val view: RoomView? = null,
    val myId: Long = 0,
    /** Making or joining one. */
    val busy: Boolean = false,
    /** The room is heard from; false while it is being reached again. */
    val live: Boolean = false,
    /** What there is to say: why something was refused, or that the room has ended. */
    val message: String? = null,
    /** Where rooms are on the server the listener is on. */
    val address: String = defaultListenUrl(),
) {
    val inRoom: Boolean get() = view != null
    val code: String? get() = view?.code
    val isHost: Boolean get() = view != null && view.room.hostId == myId

    /** Whether this listener may play, pause, skip and change the queue. Anyone in the room may add a song. */
    val mayControl: Boolean get() = isHost || view?.room?.everyone == true

    /** The line under Listen Together's name, in every player's words. */
    val says: String get() {
        val room = view ?: return if (busy) t("Joining…") else t("Hear the same song at the same moment as your friends.")
        val others = room.members.size - 1
        val who = when {
            others <= 0 -> t("Just you so far. Send the code to your friends.")
            others == 1 -> t("You and 1 other.")
            else -> t("You and {0} others.", others)
        }
        val controls = when {
            isHost && room.room.everyone -> t("Everyone has the controls.")
            isHost -> t("You have the controls. Anyone can add songs.")
            mayControl -> t("Everyone has the controls.")
            else -> t("The host has the controls. You can add songs.")
        }
        val party = if (room.room.party) t(" Party: friends add songs from the code.") else ""
        return if (live) "$who $controls$party" else t("Reconnecting to the room…")
    }

    /** The room's address, for sending to somebody. */
    val link: String? get() = code?.let { "$address/$it" }

    /** The page where a party's friends add songs, while the room is having one: what its QR code says. */
    val partyLink: String? get() = code?.takeIf { view?.room?.party == true }?.let { "$address/party/$it" }

    /** Who added the room's song at [index] of the queue, which is the room's in the same order: "Added by Cy", or null. */
    fun addedBy(index: Int): String? = view?.room?.queue?.getOrNull(index)?.by?.takeIf(String::isNotBlank)?.let { t("Added by {0}", it) }
}

/** The actions a room takes, as the server reads them. */
object RoomAction {
    fun simple(type: String): JsonObject = buildJsonObject { put("type", type) }
    fun seek(positionMs: Long): JsonObject = buildJsonObject { put("type", "seek"); put("positionMs", positionMs) }
    fun item(type: String, item: String): JsonObject = buildJsonObject { put("type", type); put("item", item) }
    fun move(item: String, to: Int): JsonObject = buildJsonObject { put("type", "move"); put("item", item); put("to", to) }
    fun everyone(on: Boolean): JsonObject = buildJsonObject { put("type", "everyone"); put("on", on) }
    fun party(on: Boolean): JsonObject = buildJsonObject { put("type", "party"); put("on", on) }

    fun add(song: RoomSong, next: Boolean = false, now: Boolean = false): JsonObject = buildJsonObject {
        put("type", "add")
        put("next", next)
        put("now", now)
        put("track", buildJsonObject {
            put("provider", song.provider)
            put("id", song.id)
            put("title", song.title)
            put("artist", song.artist)
            song.durationMs?.let { put("durationMs", it) }
            song.artwork?.let { put("artwork", it) }
            put("url", song.url)
        })
    }
}

/** The services whose songs every Noctorium can play, and so a room can hold. */
private val ROOM_PROVIDERS = setOf(ProviderType.YOUTUBE_MUSIC, ProviderType.YOUTUBE_VIDEO, ProviderType.SOUNDCLOUD)

/** [this] as a room holds it, or null when the others could not all play it. */
fun Track.toRoomSong(): RoomSong? {
    if (provider !in ROOM_PROVIDERS) return null
    return RoomSong(
        provider = provider.name,
        id = id,
        title = title,
        artist = artistLine,
        durationMs = durationMs,
        artwork = artworkUrl,
        url = sourceUrl,
    )
}

/** Where a room's whole address says it is, or null for a code alone. */
internal fun roomHostIn(text: String): String? = text.trim().substringAfter("://").substringBeforeLast('/', "").substringBefore('/').lowercase().takeIf { '.' in it || ':' in it || it == "localhost" }

/** The room code in what somebody typed or pasted -- the code itself, spaced or dashed, or the room's address -- or null. */
fun roomCodeIn(text: String): String? {
    // No 0/O, 1/I/L: a code is read out loud.
    val code = text.trim().trimEnd('/').substringAfterLast('/').substringBefore('?').uppercase().filter(Char::isLetterOrDigit)
    return code.takeIf { it.length == 6 && it.all { c -> c in "ABCDEFGHJKMNPQRSTUVWXYZ23456789" } }
}
