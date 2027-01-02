package app.noctorium.playlists

import app.noctorium.language.t
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Noctorium playlists kept with the listener's Noctorium account: the same files as anywhere else, one at
 * `/api/account/playlists/ID`. The account says what changed when, so only what is newer there is fetched.
 *
 * [send] asks the account server as the listener -- method, path, body -- and is null when it cannot be reached.
 */
class AccountPlaylistCloud(private val send: suspend (String, String, String?) -> Pair<Int, String>?) : PlaylistCloud {
    override val description: String get() = t("your Noctorium account")

    override suspend fun index(): List<NoctoriumPlaylistFile> {
        val said = asked("GET", "", null) ?: unexpected()
        return runCatching {
            said.getValue("playlists").jsonArray.map { one ->
                val kept = one.jsonObject
                NoctoriumPlaylistFile(
                    id = kept.getValue("id").jsonPrimitive.content,
                    title = "",
                    updatedAtMillis = kept.getValue("updatedAt").jsonPrimitive.longOrNull!!,
                    deleted = kept["deleted"]?.jsonPrimitive?.booleanOrNull == true,
                )
            }
        }.getOrElse { unexpected() }
    }

    override suspend fun list(): List<String> = index().map { it.fileName }

    override suspend fun read(name: String): String? = asked("GET", "/${id(name)}", null)?.toString()

    override suspend fun write(name: String, text: String) {
        asked("PUT", "/${id(name)}", NoctoriumPlaylistFile.decode(text)?.let(::fitted) ?: text)
    }

    /** Takes every playlist off the account. The devices keep theirs. */
    suspend fun forget() {
        asked("DELETE", "", null)
    }

    /**
     * The file as small as it goes. Likes too long for the account goes without its oldest songs: it is merged song by
     * song, so every device still has the ones it had.
     */
    private fun fitted(file: NoctoriumPlaylistFile): String {
        var fits = file
        while (true) {
            val text = NoctoriumPlaylistFile.encodeSmall(fits)
            val size = text.toByteArray().size
            if (fits.likes == null || size <= MOST_BYTES) return text
            val tracks = fits.tracks.take((fits.tracks.size * (MOST_BYTES * 0.97 / size)).toInt())
            val keys = tracks.mapTo(HashSet(), ::likesKey)
            fits = fits.copy(tracks = tracks, likes = fits.likes!!.copy(at = fits.likes!!.at.filterKeys(keys::contains)))
        }
    }

    private fun id(name: String) = NoctoriumPlaylistFile.idOf(name) ?: error("Not a playlist's file: $name")

    /** What the account answered, or null for one it does not have. Throws for everything else. */
    private suspend fun asked(method: String, path: String, body: String?): JsonObject? {
        val (status, text) = send(method, "/api/account/playlists$path", body) ?: error(t("Could not reach the Noctorium service."))
        val said = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull()
        return when (status) {
            in 200..299 -> said
            404 -> if (path.isEmpty()) error(t("The Noctorium service cannot keep playlists yet. Try again later.")) else null
            401 -> error(t("Your sign-in has ended. Sign in to your Noctorium account again to sync."))
            // The account server's own words for a playlist it will not take: too big, or the account is full.
            400 -> throw PlaylistRefused(said?.get("error")?.jsonPrimitive?.contentOrNull ?: unexpected())
            else -> error(said?.get("error")?.jsonPrimitive?.contentOrNull ?: t("The service refused that (HTTP {0}).", status))
        }
    }

    private fun unexpected(): Nothing = error(t("The service replied with something unexpected."))

    private companion object {
        /** A little under what the account server takes for one playlist. */
        const val MOST_BYTES = 2_950_000
    }
}
