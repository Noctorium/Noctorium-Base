package app.noctorium.social

import app.noctorium.language.t
import kotlinx.coroutines.CancellationException
import app.noctorium.domain.Playlist
import app.noctorium.net.BrowserRequester
import app.noctorium.domain.ProviderType
import kotlinx.serialization.json.*

data class PlaylistWriteResult(
    val ok: Boolean,
    val detail: String,
    /** Present after a create, so the caller can open or add to what it just made. */
    val playlistId: String? = null,
)

/**
 * Creates and edits playlists on a listener's real SoundCloud account.
 *
 * The calls mirror the ones their own website declares: `POST playlists` to create, `PUT playlists/:id` to
 * change one, `DELETE playlists/:id` to remove it. A playlist's contents are replaced wholesale rather than
 * appended to, which is why adding a track means reading the current order first.
 */
class SoundCloudPlaylistClient internal constructor(
    private val http: LikeHttpClient = DefaultLikeHttpClient(),
    /**
     * Where a change goes first, on a platform that has a browser to make it.
     *
     * The same refusal that stops a like stops a playlist: SoundCloud's bot protection answers 403 with a
     * captcha to anything that is not a browser, and no arrangement of headers gets past it. Listing
     * playlists and reading their contents need none of this and do not use it.
     */
    private val browser: BrowserRequester? = null,
) {
    constructor() : this(DefaultLikeHttpClient())

    constructor(browser: BrowserRequester?) : this(DefaultLikeHttpClient(), browser)

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun create(
        title: String,
        trackIds: List<String>,
        isPublic: Boolean,
        token: String,
        clientId: String?,
        cookies: String? = null,
    ): PlaylistWriteResult {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) return PlaylistWriteResult(false, t("Give the playlist a name first."))
        val guard = guard(token, clientId) ?: return PlaylistWriteResult(false, guardMessage(token, clientId))
        val body = buildJsonObject {
            putJsonObject("playlist") {
                put("title", cleanTitle.take(100))
                put("sharing", if (isPublic) "public" else "private")
                put("tracks", trackIdArray(trackIds))
            }
        }
        val response = call("POST", "https://api-v2.soundcloud.com/playlists?client_id=$guard", token, cookies, body.toString())
            ?: return PlaylistWriteResult(false, t("Could not reach SoundCloud."))
        if (response.status !in 200..299) return PlaylistWriteResult(false, describe(response))
        val id = runCatching {
            json.parseToJsonElement(response.body).jsonObject["id"]?.jsonPrimitive?.longOrNull?.toString()
        }.getOrNull()
        return PlaylistWriteResult(true, t("Created \"{0}\" on SoundCloud.", cleanTitle), id)
    }

    /** Replaces a playlist's contents. SoundCloud has no append, so callers pass the whole order. */
    suspend fun setTracks(
        playlistId: String,
        trackIds: List<String>,
        token: String,
        clientId: String?,
        cookies: String? = null,
    ): PlaylistWriteResult {
        val guard = guard(token, clientId) ?: return PlaylistWriteResult(false, guardMessage(token, clientId))
        if (trackIds.size > MAX_TRACKS) {
            return PlaylistWriteResult(false, t("SoundCloud playlists hold at most {0} tracks.", MAX_TRACKS))
        }
        val body = buildJsonObject {
            putJsonObject("playlist") { put("tracks", trackIdArray(trackIds)) }
        }
        val response = call("PUT", playlistUrl(playlistId, guard), token, cookies, body.toString())
            ?: return PlaylistWriteResult(false, t("Could not reach SoundCloud."))
        return if (response.status in 200..299) {
            PlaylistWriteResult(true, t("Playlist updated on SoundCloud."), playlistId)
        } else {
            PlaylistWriteResult(false, describe(response))
        }
    }

    suspend fun rename(
        playlistId: String,
        title: String,
        token: String,
        clientId: String?,
        cookies: String? = null,
    ): PlaylistWriteResult {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) return PlaylistWriteResult(false, t("Give the playlist a name first."))
        val guard = guard(token, clientId) ?: return PlaylistWriteResult(false, guardMessage(token, clientId))
        val body = buildJsonObject {
            putJsonObject("playlist") { put("title", cleanTitle.take(100)) }
        }
        val response = call("PUT", playlistUrl(playlistId, guard), token, cookies, body.toString())
            ?: return PlaylistWriteResult(false, t("Could not reach SoundCloud."))
        return if (response.status in 200..299) {
            PlaylistWriteResult(true, t("Renamed to \"{0}\" on SoundCloud.", cleanTitle), playlistId)
        } else {
            PlaylistWriteResult(false, describe(response))
        }
    }

    suspend fun delete(
        playlistId: String,
        token: String,
        clientId: String?,
        cookies: String? = null,
    ): PlaylistWriteResult {
        val guard = guard(token, clientId) ?: return PlaylistWriteResult(false, guardMessage(token, clientId))
        val response = call("DELETE", playlistUrl(playlistId, guard), token, cookies, null)
            ?: return PlaylistWriteResult(false, t("Could not reach SoundCloud."))
        return if (response.status in 200..299) {
            PlaylistWriteResult(true, t("Playlist deleted from SoundCloud."))
        } else {
            PlaylistWriteResult(false, describe(response))
        }
    }

    /** Changes who can see a playlist. SoundCloud calls this sharing, with exactly two values. */
    suspend fun setVisibility(
        playlistId: String,
        isPublic: Boolean,
        token: String,
        clientId: String?,
        cookies: String? = null,
    ): PlaylistWriteResult {
        val guard = guard(token, clientId) ?: return PlaylistWriteResult(false, guardMessage(token, clientId))
        val body = buildJsonObject {
            putJsonObject("playlist") { put("sharing", if (isPublic) "public" else "private") }
        }
        val response = call("PUT", playlistUrl(playlistId, guard), token, cookies, body.toString())
            ?: return PlaylistWriteResult(false, t("Could not reach SoundCloud."))
        return if (response.status in 200..299) {
            PlaylistWriteResult(
                true,
                if (isPublic) t("Playlist is now public on SoundCloud.") else t("Playlist is now private on SoundCloud."),
                playlistId,
            )
        } else {
            PlaylistWriteResult(false, describe(response))
        }
    }

    /**
     * The account's own playlists, which is where their privacy comes from — a listing through yt-dlp cannot
     * say whether a playlist is public, and private ones only appear here when the session is passed along.
     */
    suspend fun list(
        userId: String,
        token: String,
        clientId: String?,
        cookies: String? = null,
        limit: Int = 100,
    ): List<Playlist> {
        val guard = guard(token, clientId) ?: return emptyList()
        val url = "https://api-v2.soundcloud.com/users/$userId/playlists?limit=$limit&client_id=$guard"
        val response = call("GET", url, token, cookies, null) ?: return emptyList()
        if (response.status !in 200..299) return emptyList()
        return parsePlaylists(response.body)
    }

    internal fun parsePlaylists(body: String): List<Playlist> = runCatching {
        val root = json.parseToJsonElement(body)
        val collection = (root as? JsonObject)?.get("collection")?.jsonArray ?: (root as? JsonArray) ?: return emptyList()
        collection.mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val id = (item["id"] as? JsonPrimitive)?.longOrNull?.toString() ?: return@mapNotNull null
            val title = (item["title"] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank)
                ?: return@mapNotNull null
            Playlist(
                id = id,
                title = title,
                provider = ProviderType.SOUNDCLOUD,
                ownerName = ((item["user"] as? JsonObject)?.get("username") as? JsonPrimitive)?.contentOrNull,
                artworkUrl = (item["artwork_url"] as? JsonPrimitive)?.contentOrNull
                    ?.replace("-large.", "-t500x500."),
                sourceUrl = (item["permalink_url"] as? JsonPrimitive)?.contentOrNull,
                trackCount = (item["track_count"] as? JsonPrimitive)?.intOrNull,
                isPublic = (item["public"] as? JsonPrimitive)?.booleanOrNull
                    ?: ((item["sharing"] as? JsonPrimitive)?.contentOrNull == "public"),
            )
        }
    }.getOrDefault(emptyList())

    /**
     * Puts one track on the end of a playlist. [title] is only for the message.
     *
     * SoundCloud has no append, so this reads the current order and writes it back with the track added.
     * When that read fails nothing is written at all: saved as though it were empty, an order that could not
     * be read would leave the playlist holding this one track and nothing else.
     */
    suspend fun addTrack(
        playlistId: String,
        trackId: String,
        title: String,
        token: String,
        clientId: String?,
        cookies: String? = null,
    ): PlaylistWriteResult {
        guard(token, clientId) ?: return PlaylistWriteResult(false, guardMessage(token, clientId))
        val existing = trackIds(playlistId, token, clientId, cookies) ?: return unreadable()
        if (trackId in existing) return PlaylistWriteResult(true, t("{0} is already in that playlist.", title))
        return setTracks(playlistId, existing + trackId, token, clientId, cookies)
            .let { if (it.ok) it.copy(detail = t("Added {0} on SoundCloud.", title)) else it }
    }

    /** Takes one track out of a playlist, on the same terms as [addTrack]: no order read, nothing written. */
    suspend fun removeTrack(
        playlistId: String,
        trackId: String,
        token: String,
        clientId: String?,
        cookies: String? = null,
    ): PlaylistWriteResult {
        guard(token, clientId) ?: return PlaylistWriteResult(false, guardMessage(token, clientId))
        val existing = trackIds(playlistId, token, clientId, cookies) ?: return unreadable()
        if (trackId !in existing) return PlaylistWriteResult(true, t("That track is not in the playlist."))
        return setTracks(playlistId, existing - trackId, token, clientId, cookies)
    }

    /**
     * Current contents, in order, which an edit has to preserve, or null when SoundCloud would not say.
     *
     * The two must not be confused. A refused or unreachable read that came back as an empty order would be
     * written back with one track added, and the playlist would lose everything else it held. An empty list
     * means the playlist really is empty.
     */
    suspend fun trackIds(
        playlistId: String,
        token: String,
        clientId: String?,
        cookies: String? = null,
    ): List<String>? {
        val guard = guard(token, clientId) ?: return null
        val response = call("GET", playlistUrl(playlistId, guard), token, cookies, null) ?: return null
        if (response.status !in 200..299) return null
        return parseTrackIds(response.body)
    }

    /** Null for a body that has no list of tracks at all, such as a captcha page answered with a 200. */
    internal fun parseTrackIds(body: String): List<String>? = runCatching {
        val tracks = json.parseToJsonElement(body).jsonObject["tracks"] as? JsonArray ?: return null
        tracks.mapNotNull { element ->
            when (element) {
                is JsonPrimitive -> element.longOrNull?.toString()
                is JsonObject -> (element["id"] as? JsonPrimitive)?.longOrNull?.toString()
                else -> null
            }
        }
    }.getOrNull()

    internal fun playlistUrl(playlistId: String, clientId: String): String =
        "https://api-v2.soundcloud.com/playlists/$playlistId?client_id=$clientId"

    /** SoundCloud takes a bare list of track ids, in the order they should play. */
    private fun trackIdArray(trackIds: List<String>) = buildJsonArray {
        trackIds.mapNotNull(String::toLongOrNull).distinct().forEach { add(it) }
    }

    private suspend fun call(
        method: String,
        url: String,
        token: String,
        cookies: String?,
        body: String?,
    ): LikeHttpResponse? {
        // Reads are answered without a browser and would cost a page load for nothing; only the changes
        // are refused unless one makes them.
        if (method != "GET") browser.write(method, url, token, body)?.let { return it }
        return try {
            http.send(method, url, token, cookies, body)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            null
        }
    }

    private fun guard(token: String, clientId: String?): String? =
        clientId?.takeIf { it.isNotBlank() && token.isNotBlank() }

    private fun guardMessage(token: String, clientId: String?): String = when {
        token.isBlank() -> t("Sign in to SoundCloud in Settings first.")
        clientId.isNullOrBlank() -> t("Could not read SoundCloud's public client id. Check your connection and try again.")
        else -> t("SoundCloud is unavailable.")
    }

    private fun unreadable() =
        PlaylistWriteResult(false, t("SoundCloud would not say what is in that playlist, so nothing was changed."))

    private fun describe(response: LikeHttpResponse): String = when (response.status) {
        // Sent and not answered: the change may well have been made, so it is not reported as refused.
        app.noctorium.net.BrowserReply.UNANSWERED ->
            t("SoundCloud did not answer in time, so the change may or may not have been made. Reload the playlist to see.")
        401 -> t("SoundCloud rejected the session (401). Sign in again under Settings › SoundCloud.")
        403 -> t("SoundCloud refused the change (403), most likely its bot protection.{0}", response.hint())
        404 -> t("SoundCloud could not find that playlist (404).")
        422 -> t("SoundCloud rejected the playlist contents (422).{0}", response.hint())
        else -> t("SoundCloud answered HTTP {0}.{1}", response.status, response.hint())
    }

    private companion object {
        /** The website enforces the same ceiling before it will save an order. */
        const val MAX_TRACKS = 500
    }
}
