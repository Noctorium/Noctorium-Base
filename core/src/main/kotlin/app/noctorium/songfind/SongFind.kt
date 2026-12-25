package app.noctorium.songfind

import app.noctorium.language.t
import app.noctorium.net.Http
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.util.UUID

/** A song Song Find heard: enough to show it, and to look it up to play. */
data class FoundSong(
    val title: String,
    val artist: String,
    val album: String? = null,
    val year: String? = null,
    val cover: String? = null,
    val page: String? = null,
    val isrc: String? = null,
    val spotify: String? = null,
    val appleMusic: String? = null,
    val deezer: String? = null,
    val youtube: String? = null,
) {
    /** What to search for to play it here. */
    val query: String get() = listOf(artist, title).filter(String::isNotBlank).joinToString(" ")
}

/** Where the sound comes from: 16 kHz mono 16-bit samples, read as they arrive. */
interface ListeningSource : AutoCloseable {
    /** Fills [into] from [offset], waiting for sound; the count read, or -1 once there is no more. */
    suspend fun read(into: ShortArray, offset: Int, count: Int): Int
}

/** Why a listen found nothing: worth telling apart, since only one of them is worth trying again. */
class SongFindException(message: String) : Exception(message)

/**
 * Shazam, asked as its Android app asks: the fingerprint, a time and a place, posted to its tag endpoint. Not an
 * official, documented service, so it may change without warning; Song Find's own apps have the other providers.
 */
class Shazam(private val http: Http = Http(), private val base: String = "https://amp.shazam.com") {
    /** The song in [samples] (16 kHz mono), null when Shazam does not know it. Throws when it cannot be asked. */
    suspend fun identify(samples: ShortArray, count: Int = samples.size): FoundSong? {
        val signature = ShazamSignature.of(samples, count)
        if (signature.peakCount == 0) return null
        val now = System.currentTimeMillis()
        val body = buildJsonObject {
            putJsonObject("geolocation") { put("altitude", 300); put("latitude", 45); put("longitude", 2) }
            putJsonObject("signature") {
                put("samplems", signature.milliseconds)
                put("timestamp", now)
                put("uri", signature.uri())
            }
            put("timestamp", now)
            put("timezone", "Europe/Paris")
        }
        val id = { UUID.randomUUID().toString().uppercase() }
        val url = "$base/discovery/v5/en/US/android/-/tag/${id()}/${id()}" +
            "?sync=true&webv3=true&sampling=true&connected=&shazamapiversion=v3&sharehub=true&video=v3"
        val reply = http.send(
            url, "POST",
            headers = mapOf("User-Agent" to USER_AGENTS.random(), "Content-Language" to "en_US"),
            body = body.toString(),
        )
        if (reply.status == Http.UNREACHABLE) throw SongFindException(t("Shazam could not be reached"))
        if (!reply.ok) throw SongFindException(t("Shazam answered {0}", reply.status))
        val json = runCatching { Json.parseToJsonElement(reply.body).jsonObject }
            .getOrElse { throw SongFindException(t("Shazam's answer could not be read")) }
        return read(json)
    }

    /**
     * Listens to [source] and asks after 4, 8 and 12 seconds, so a song Shazam knows at once is shown at once.
     * [heard] is told how far along it is (0 to 1), for the listening ring.
     */
    suspend fun listen(source: ListeningSource, heard: (Float) -> Unit = {}): FoundSong? = source.use {
        val all = ShortArray(ShazamSignature.SAMPLE_RATE * ShazamSignature.MAX_SECONDS)
        var filled = 0
        for (seconds in ASK_AT) {
            val goal = ShazamSignature.SAMPLE_RATE * seconds
            while (filled < goal) {
                val read = source.read(all, filled, goal - filled)
                if (read < 0) break
                filled += read
                heard(filled.toFloat() / all.size)
            }
            identify(all, filled)?.let { return it }
            if (filled < goal) return null
        }
        null
    }

    companion object {
        private val ASK_AT = intArrayOf(4, 8, 12)

        private val USER_AGENTS = listOf(
            "Dalvik/2.1.0 (Linux; U; Android 8.0.0; SM-G950F Build/R16NW)",
            "Dalvik/2.1.0 (Linux; U; Android 9; SM-G960F Build/PPR1.180610.011)",
            "Dalvik/2.1.0 (Linux; U; Android 10; Pixel 3 Build/QQ3A.200805.001)",
            "Dalvik/2.1.0 (Linux; U; Android 7.0; SM-G930F Build/NRD90M)",
        )

        /** The song in Shazam's answer, if it found one. */
        fun read(reply: JsonObject): FoundSong? {
            val matched = (reply["matches"] as? JsonArray)?.isNotEmpty() == true
            val track = reply["track"] as? JsonObject
            if (!matched || track == null) return null
            val title = track.text("title") ?: return null
            val images = track["images"] as? JsonObject
            var album: String? = null
            var year: String? = null
            (track["sections"] as? JsonArray)?.forEach { section ->
                ((section as? JsonObject)?.get("metadata") as? JsonArray)?.forEach { item ->
                    val entry = item as? JsonObject ?: return@forEach
                    when (entry.text("title")) {
                        "Album" -> album = album ?: entry.text("text")
                        "Released" -> year = year ?: entry.text("text")
                    }
                }
            }
            val links = mutableListOf<String>().also { strings(track["hub"], it) }
            return FoundSong(
                title = title,
                artist = track.text("subtitle").orEmpty(),
                album = album,
                year = year,
                cover = images?.text("coverarthq") ?: images?.text("coverart"),
                page = track.text("url"),
                isrc = track.text("isrc"),
                spotify = links.firstNotNullOfOrNull {
                    when {
                        it.startsWith("spotify:track:") -> "https://open.spotify.com/track/" + it.removePrefix("spotify:track:")
                        it.startsWith("https://open.spotify.com/track/") -> it
                        else -> null
                    }
                },
                appleMusic = links.firstOrNull { it.startsWith("https://music.apple.com/") },
                deezer = links.firstOrNull { it.startsWith("https://www.deezer.com/track/") },
                youtube = links.firstOrNull { it.startsWith("https://www.youtube.com/watch") || it.startsWith("https://youtu.be/") },
            )
        }

        private fun JsonObject.text(key: String) =
            (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.trim()?.takeIf(String::isNotEmpty)

        private fun strings(element: JsonElement?, into: MutableList<String>) {
            when (element) {
                is JsonPrimitive -> if (element.isString) into += element.content
                is JsonArray -> element.forEach { strings(it, into) }
                is JsonObject -> element.values.forEach { strings(it, into) }
                else -> Unit
            }
        }
    }
}
