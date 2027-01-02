package app.noctorium.playlists

import app.noctorium.account.songJson
import app.noctorium.account.trackFrom
import app.noctorium.domain.ProviderType
import app.noctorium.domain.Track
import app.noctorium.language.t
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/*
 * Playlists made together: one playlist, several friends, each of whom adds, removes and moves its songs.
 *
 * It lives on the account server, and here it is a playlist like any other made in Noctorium -- a [LocalPlaylist] with
 * a [SharedPart] -- so the Library, the menus, playing it and its last copy without internet are what they already were.
 * A change shows here at once, goes to the server as that one change, and what the server answers is the playlist.
 */

/** What a shared playlist has over one of the listener's own. */
@Serializable
data class SharedPart(
    /** The server's, asked with for anything newer. Blank while this copy holds a change the server has not answered. */
    val version: String = "",
    /** Whether it is the listener's: theirs to name, invite to, put people out of and delete. */
    val owned: Boolean = false,
    val members: List<SharedMember> = emptyList(),
    /** By [Track.queueKey]: the server's own number for each song, and who added it. */
    val songs: Map<String, SharedSong> = emptyMap(),
) {
    val joined: List<SharedMember> get() = members.filter { it.joined }

    /** Who added [track], as they are called; null for a song just added here. */
    fun addedBy(track: Track): String? = songs[track.queueKey]?.addedBy?.let { username ->
        members.firstOrNull { it.username == username }?.name ?: "@$username"
    }

    /** Under its name: "Shared · 3 people". */
    val line: String get() = joined.size.let { if (it <= 1) t("Shared · only you so far") else t("Shared · {0} people", it) }
}

@Serializable
data class SharedMember(val username: String, val name: String, val avatarUrl: String? = null, val owner: Boolean = false, val joined: Boolean = true)

@Serializable
data class SharedSong(val key: Long, val addedBy: String)

/** A playlist a friend asks the listener into. Nothing but its name is known until they join. */
data class SharedInvite(val id: String, val title: String, val from: SharedMember)

/** Whether a friend could play it too: not a file on this device, nor a station. */
val Track.canBeShared: Boolean get() = provider != ProviderType.LOCAL && provider != ProviderType.RADIO && sourceUrl.startsWith("https://")

/** What the server said: [status] is its HTTP status, or 0 where it was not reached. */
data class SharedReply(val status: Int, val body: JsonObject? = null, val error: String? = null) {
    val ok: Boolean get() = status in 200..299
}

/**
 * @param ask the server: a path under `/api/playlists` and a body to post, or none to read.
 * @param playlists the playlists kept here, and [edit], which changes them.
 * @param signedIn whether there is an account for a playlist to arrive for: an answer may come after signing out.
 * @param notice what to tell the listener, and whether it is that something did not happen.
 */
class SharedPlaylists(
    scope: CoroutineScope,
    private val ask: suspend (path: String, body: JsonObject?) -> SharedReply,
    private val playlists: () -> List<LocalPlaylist>,
    private val edit: ((List<LocalPlaylist>) -> List<LocalPlaylist>) -> Unit,
    private val signedIn: () -> Boolean,
    private val notice: (String, Boolean) -> Unit,
) {
    private val mutableInvites = MutableStateFlow<List<SharedInvite>>(emptyList())
    val invites: StateFlow<List<SharedInvite>> = mutableInvites.asStateFlow()

    /** One question at a time, so an older answer never lands on a newer one. */
    private val turn = Mutex()

    /** The listener's changes, sent in the order they were made. */
    private val changes = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private val lock = Any()

    /** By playlist: how many changes are on their way, and the playlist as the server last had it. */
    private val waiting = mutableMapOf<String, Int>()
    private val kept = mutableMapOf<String, LocalPlaylist>()

    init {
        scope.launch { for (change in changes) turn.withLock { change() } }
    }

    private fun here(id: String) = playlists().firstOrNull { it.id == id && it.shared != null }

    private fun idle(id: String) = synchronized(lock) { (waiting[id] ?: 0) == 0 }

    /** Brings every shared playlist, and the invites, up to date. Out of reach, everything stays as it was. */
    suspend fun refresh() = turn.withLock {
        val reply = ask("", null)
        val listed = reply.body?.get("playlists") as? JsonArray
        if (!reply.ok || listed == null) return@withLock
        val versions = listed.mapNotNull { it as? JsonObject }.mapNotNull { p -> p.text("id")?.let { it to p.text("version") } }.toMap()
        mutableInvites.value = (reply.body["invites"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.mapNotNull { invite ->
            SharedInvite(invite.text("id") ?: return@mapNotNull null, invite.text("name") ?: return@mapNotNull null, member(invite["owner"]) ?: return@mapNotNull null)
        }
        if (playlists().any { it.shared != null && it.id !in versions }) edit { all -> all.filter { it.shared == null || it.id in versions } }
        versions.forEach { (id, version) -> if (idle(id) && here(id)?.shared?.version != version) read(id) }
    }

    /** Keeps the playlist on the screen up to date, for as long as it is waited for. */
    suspend fun follow(id: String) {
        while (here(id) != null) {
            turn.withLock { if (idle(id)) read(id) }
            delay(EVERY_MS)
        }
    }

    private suspend fun read(id: String) {
        val version = here(id)?.shared?.version.orEmpty()
        val reply = ask("/$id" + if (version.isBlank()) "" else "?since=" + java.net.URLEncoder.encode(version, "UTF-8"), null)
        val found = (reply.body?.get("playlist") as? JsonObject)?.let(::playlistFrom)
        when {
            found != null -> if (idle(id)) put(found)
            reply.status == GONE -> gone(id)
        }
    }

    private fun put(playlist: LocalPlaylist) = edit { all ->
        if (all.any { it.id == playlist.id }) all.map { old -> if (old.id == playlist.id) playlist else old } else if (signedIn()) all + playlist else all
    }

    /** Deleted, or the listener was put out of it. */
    private fun gone(id: String) {
        val title = here(id)?.title ?: return
        edit { all -> all.filterNot { it.id == id } }
        notice(t("\"{0}\" is not shared with you any more.", title), true)
    }

    /** Makes one named [title] of [tracks], and returns it; null, having said why, where it could not be made. */
    suspend fun create(title: String, tracks: List<Track>): LocalPlaylist? = turn.withLock {
        val reply = ask("", buildJsonObject {
            put("name", title)
            if (tracks.isNotEmpty()) put("songs", JsonArray(tracks.map(::songJson)))
        })
        val made = (reply.body?.get("playlist") as? JsonObject)?.let(::playlistFrom)
        if (made == null) notice(reply.error ?: UNEXPECTED, true) else put(made)
        made
    }

    /** Joins the playlist of [invite], or says no to it. */
    suspend fun answer(invite: SharedInvite, join: Boolean) = turn.withLock {
        val reply = ask("/${invite.id}", action(if (join) "accept" else "leave"))
        if (reply.ok || reply.status == GONE) mutableInvites.value = mutableInvites.value.filterNot { it.id == invite.id }
        if (!reply.ok) return@withLock notice(reply.error ?: UNEXPECTED, true)
        (reply.body?.get("playlist") as? JsonObject)?.let(::playlistFrom)?.let(::put)
        notice(if (join) t("You joined \"{0}\".", invite.title) else t("Declined \"{0}\".", invite.title), false)
    }

    fun add(id: String, track: Track) = change(id, { if (it.tracks.any { had -> had.queueKey == track.queueKey }) it else it.copy(tracks = it.tracks + track) }) {
        action("add") { put("songs", JsonArray(listOf(songJson(track)))) }
    }

    fun remove(id: String, queueKey: String) = change(id, { it.copy(tracks = it.tracks.filterNot { track -> track.queueKey == queueKey }) }) { part ->
        part.songs[queueKey]?.let { song -> action("remove") { put("song", song.key) } }
    }

    fun move(id: String, from: Int, to: Int) {
        val tracks = here(id)?.tracks ?: return
        if (from == to || from !in tracks.indices || to !in tracks.indices) return
        val moved = tracks.toMutableList().apply { add(to, removeAt(from)) }
        val key = tracks[from].queueKey
        val before = moved.getOrNull(to + 1)?.queueKey
        change(id, { it.copy(tracks = moved) }) { part ->
            val song = part.songs[key] ?: return@change null
            // The one it was to go before was removed by somebody meanwhile: then it is nowhere in particular.
            val next = before?.let { part.songs[it] ?: return@change null }
            action("move") { put("song", song.key); next?.let { put("before", it.key) } }
        }
    }

    fun rename(id: String, title: String) = change(id, { it.copy(title = title) }) { action("rename") { put("name", title) } }

    fun invite(id: String, username: String) = change(id, { it }) { action("invite") { put("username", username) } }

    fun putOut(id: String, username: String) = change(id, { it }) { action("putOut") { put("username", username) } }

    /** Deletes it for everybody, which is its owner's to do, or leaves it. */
    fun quit(id: String, delete: Boolean) = change(id, null) { action(if (delete) "delete" else "leave") }

    /** Nothing shared is this listener's once they are signed out. */
    fun signedOut() {
        mutableInvites.value = emptyList()
        if (playlists().any { it.shared != null }) edit { all -> all.filter { it.shared == null } }
    }

    /**
     * Shows a change here at once -- [locally] is null where the playlist goes -- and sends it after the ones before it.
     * [body] is made only then, from what the server has by that time; null where there is nothing left to change.
     */
    private fun change(id: String, locally: ((LocalPlaylist) -> LocalPlaylist)?, body: (SharedPart) -> JsonObject?) {
        val now = here(id) ?: return
        synchronized(lock) {
            if ((waiting[id] ?: 0) == 0) kept[id] = now
            waiting[id] = (waiting[id] ?: 0) + 1
        }
        edit { all ->
            if (locally == null) all.filterNot { it.id == id }
            // Without its version until the server has answered, so a copy left like this by a closed app is asked for anew.
            else all.map { if (it.id == id) locally(it).run { copy(shared = shared?.copy(version = "")) } else it }
        }
        changes.trySend {
            val part = synchronized(lock) { kept[id]?.shared }
            val reply = part?.let(body)?.let { ask("/$id", it) }
            val answered = (reply?.body?.get("playlist") as? JsonObject)?.let(::playlistFrom)
            val over = reply?.status == GONE || (reply?.ok == true && answered == null)
            synchronized(lock) {
                if (answered != null) kept[id] = answered
                if (over) kept.remove(id)
                waiting[id] = (waiting[id] ?: 1) - 1
                if (waiting[id] == 0) {
                    waiting.remove(id)
                    // What the server has, whether it took the change or not.
                    kept.remove(id)?.let(::put)
                }
            }
            when {
                reply?.status == GONE -> gone(id)
                reply != null && !reply.ok -> notice(reply.error ?: UNEXPECTED, true)
            }
        }
    }

    private companion object {
        const val EVERY_MS = 10_000L
        const val GONE = 404
        val UNEXPECTED: String get() = t("The service replied with something unexpected.")
        val json = Json { ignoreUnknownKeys = true }

        fun action(name: String, more: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit = {}) = buildJsonObject { put("action", name); more() }

        fun JsonObject.text(name: String) = (get(name) as? JsonPrimitive)?.contentOrNull

        fun member(value: kotlinx.serialization.json.JsonElement?): SharedMember? =
            value?.let { runCatching { json.decodeFromJsonElement(SharedMember.serializer(), it) }.getOrNull() }

        /** The playlist in the server's words; a song of a service this build does not know is left out. */
        fun playlistFrom(body: JsonObject): LocalPlaylist? {
            val songs = (body["songs"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.mapNotNull { song ->
                val track = trackFrom(song) ?: return@mapNotNull null
                track to SharedSong((song["key"] as? JsonPrimitive)?.longOrNull ?: return@mapNotNull null, song.text("addedBy").orEmpty())
            }
            return LocalPlaylist(
                id = body.text("id") ?: return null,
                title = body.text("name") ?: return null,
                tracks = songs.map { it.first },
                shared = SharedPart(
                    version = body.text("version").orEmpty(),
                    owned = body["owned"]?.jsonPrimitive?.booleanOrNull == true,
                    members = (body["members"] as? JsonArray).orEmpty().mapNotNull(::member),
                    songs = songs.associate { (track, song) -> track.queueKey to song },
                ),
            )
        }
    }
}
