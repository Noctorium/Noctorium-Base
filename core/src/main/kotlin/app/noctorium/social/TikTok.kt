package app.noctorium.social

import app.noctorium.language.t
import app.noctorium.net.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import okhttp3.Request
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.concurrent.TimeUnit

/**
 * The sound of a TikTok video, as its page tells it: the song's title and who it is by, or "original sound" by
 * whoever posted it, and an address for the sound itself. TikTok's own page, read as a browser reads it; it
 * changes its pages often, so a page that cannot be read is said plainly, never worked around.
 */
data class TikTokSound(
    val videoUrl: String,
    /** What the poster wrote under the video. */
    val caption: String,
    val title: String,
    val author: String,
    /** "original sound": somebody's own audio rather than a song TikTok knows, which only Shazam can name. */
    val original: Boolean,
    /** The sound alone, as MP3, where the page gives it. */
    val audioUrl: String?,
    val soundId: String,
    val coverUrl: String?,
    val durationSeconds: Int?,
)

class TikTokException(message: String) : Exception(message)

/** What a TikTok link pasted into Search is doing. See `AppState.openTikTok`. */
sealed interface TikTokFinding {
    data object Idle : TikTokFinding
    data class Working(val doing: String) : TikTokFinding
    /** Nobody knows the sound: it is saved, and waits for the listener to name it. */
    data class Naming(val sound: TikTokSound, val file: Path) : TikTokFinding
    data class Done(val message: String, val track: app.noctorium.domain.Track) : TikTokFinding
    data class Failed(val message: String) : TikTokFinding
}

object TikTok {
    private val LINK = Regex(
        """https?://(?:(?:www|m)\.)?(?:tiktok\.com/@[\w.-]+/(?:video|photo)/\d+|tiktok\.com/t/\w+|(?:vm|vt)\.tiktok\.com/\w+)[^\s]*""",
        RegexOption.IGNORE_CASE,
    )
    private val DATA = Regex("""<script id="__UNIVERSAL_DATA_FOR_REHYDRATION__"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
    private val json = Json { ignoreUnknownKeys = true }

    /** The TikTok video link in [text], if there is one. */
    fun findLink(text: String): String? = LINK.find(text)?.value?.trimEnd('.', ',', ')', '"', '\'')

    /** The sound in a video page, or null when the page has none to give (removed, private, or a new layout). */
    fun read(html: String, videoUrl: String): TikTokSound? {
        val data = DATA.find(html)?.groupValues?.get(1) ?: return null
        val root = runCatching { json.parseToJsonElement(data) }.getOrNull() ?: return null
        val item = root.at("__DEFAULT_SCOPE__", "webapp.video-detail", "itemInfo", "itemStruct") as? JsonObject ?: return null
        val music = item["music"] as? JsonObject ?: return null
        val title = music.text("title") ?: return null
        val original = music.flag("original") == true || title.equals("original sound", ignoreCase = true) ||
            title.startsWith("original sound -", ignoreCase = true) || title.startsWith("som original", ignoreCase = true)
        return TikTokSound(
            videoUrl = videoUrl,
            caption = item.text("desc").orEmpty(),
            title = title,
            author = music.text("authorName").orEmpty(),
            original = original,
            audioUrl = music.text("playUrl")?.takeIf { it.startsWith("https://") },
            soundId = music.text("id").orEmpty(),
            coverUrl = music.text("coverLarge") ?: music.text("coverMedium") ?: music.text("coverThumb"),
            durationSeconds = (music["duration"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull(),
        )
    }

    /** Reads the page [link] leads to (a short link is followed to the video). */
    suspend fun open(link: String, http: Http = Http()): TikTokSound {
        val reply = http.send(link, headers = mapOf("Accept" to "text/html"))
        if (reply.status == Http.UNREACHABLE) throw TikTokException(t("TikTok could not be reached."))
        if (!reply.ok) throw TikTokException(t("TikTok answered {0} for that link.", reply.status))
        return read(reply.body, link)
            ?: throw TikTokException(t("TikTok's page for that video could not be read: it may be private or removed."))
    }

    /** The sound's audio, saved to [to] whole. */
    suspend fun download(sound: TikTokSound, to: Path) = withContext(Dispatchers.IO) {
        val url = sound.audioUrl ?: throw TikTokException(t("TikTok gives no audio for that sound."))
        val request = Request.Builder().url(url).header("Referer", "https://www.tiktok.com/").build()
        Http.shared.newBuilder().callTimeout(60, TimeUnit.SECONDS).build().newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw TikTokException(t("TikTok answered {0} for the sound.", response.code))
            Files.createDirectories(to.parent)
            val part = to.resolveSibling(to.fileName.toString() + ".part")
            response.body!!.byteStream().use { Files.copy(it, part, StandardCopyOption.REPLACE_EXISTING) }
            Files.move(part, to, StandardCopyOption.REPLACE_EXISTING)
        }
        to
    }

    private fun JsonElement.at(vararg keys: String): JsonElement? =
        keys.fold(this as JsonElement?) { at, key -> (at as? JsonObject)?.get(key) }

    private fun JsonObject.text(key: String): String? =
        (get(key) as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

    private fun JsonObject.flag(key: String): Boolean? = (get(key) as? JsonPrimitive)?.booleanOrNull
}
