package app.noctorium.lyrics

import app.noctorium.platform.TextFiles
import app.noctorium.net.Http
import app.noctorium.settings.AppDirectories
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest

/**
 * Lyrics in another script, written in Latin letters: how the words sound, for singing along, not what they mean.
 *
 * Noctorium's own server does it (`api/letters` of the web player, which keeps nothing), since the dictionaries are too
 * large for every app to carry. What it says is kept here, so a song is asked about once and works offline after that.
 */
class Letters(
    private val http: Http = Http(),
    private val folder: Path? = AppDirectories.resolve("lyrics-letters"),
    private val address: String = System.getenv("NOCTORIUM_MUSIC_URL")?.trim()?.trimEnd('/')?.takeIf(String::isNotBlank) ?: "https://music.noctorium.xyz",
) {
    /** For each of [lines], itself in Latin letters, or null for one that has them already; null when it could not be asked. */
    suspend fun of(lines: List<String>): List<String?>? = withContext(Dispatchers.IO) {
        val file = folder?.resolve(nameOf(lines) + ".json")
        file?.let(TextFiles::read)?.let { read(it, lines.size) }?.let { return@withContext it }
        val body = JsonObject(mapOf("lines" to JsonArray(lines.map(::JsonPrimitive)))).toString()
        val reply = http.send(url = "$address/api/letters", method = "POST", headers = mapOf("Accept" to "application/json"), body = body, contentType = "application/json; charset=utf-8")
        val said = if (reply.status in 200..299) read(reply.body, lines.size) else null
        if (said != null && file != null) runCatching {
            Files.createDirectories(file.parent)
            TextFiles.write(file, reply.body)
            tidy(file.parent)
        }
        said
    }

    private fun read(text: String, size: Int): List<String?>? = runCatching {
        ((Json.parseToJsonElement(text) as JsonObject)["lines"] as JsonArray).map { it.jsonPrimitive.contentOrNull }.takeIf { it.size == size }
    }.getOrNull()

    /** The latest [MOST_KEPT] songs' letters are kept, a few kilobytes each. */
    private fun tidy(folder: Path) {
        val files = Files.newDirectoryStream(folder).use { it.toList() }
        if (files.size > MOST_KEPT) files.sortedBy { Files.getLastModifiedTime(it) }.take(files.size - MOST_KEPT).forEach(Files::deleteIfExists)
    }

    private fun nameOf(lines: List<String>): String =
        MessageDigest.getInstance("SHA-256").digest(lines.joinToString("\n").encodeToByteArray()).take(16).joinToString("") { "%02x".format(it) }

    companion object {
        private const val MOST_KEPT = 500

        /** Whether any of [lines] is written in letters other than Latin ones, so there is something to do. */
        fun needed(lines: List<LyricLine>): Boolean = lines.any { foreign(it.text) }

        internal fun foreign(text: String): Boolean {
            var at = 0
            while (at < text.length) {
                val letter = text.codePointAt(at)
                at += Character.charCount(letter)
                if (Character.isLetter(letter) && Character.UnicodeScript.of(letter) !in LATIN) return true
            }
            return false
        }

        private val LATIN = setOf(Character.UnicodeScript.LATIN, Character.UnicodeScript.COMMON, Character.UnicodeScript.INHERITED)
    }
}
