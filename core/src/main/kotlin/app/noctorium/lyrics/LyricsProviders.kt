package app.noctorium.lyrics

import app.noctorium.language.t
import app.noctorium.domain.Track
import app.noctorium.net.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

internal data class LyricsQuery(
    val title: String,
    val artist: String,
    val album: String?,
    val durationSeconds: Long?,
) {
    companion object {
        fun from(track: Track): LyricsQuery {
            val artist = track.artists.firstOrNull()?.name?.takeUnless { it.startsWith("YouTube") } ?: track.artistLine
            return LyricsQuery(
                title = cleanTitle(track.title, artist),
                artist = artist,
                album = track.album?.title,
                durationSeconds = track.durationMs?.div(1_000),
            )
        }

        private fun cleanTitle(title: String, artist: String): String {
            val withoutFormatSuffix = title
                .replace(Regex("""\s*[|\-–—]\s*(official\s+)?(music\s+)?(video|audio|lyrics?|visuali[sz]er).*$""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""\s*[\[(](official\s+)?(music\s+)?(video|audio|lyrics?|visuali[sz]er)[\])].*$""", RegexOption.IGNORE_CASE), "")
                .trim()
            return withoutFormatSuffix
                .replace(Regex("""^${Regex.escape(artist)}\s*[-–—:]\s*""", RegexOption.IGNORE_CASE), "")
                .trim()
        }
    }
}

internal data class LyricsHttpResponse(val status: Int, val body: String)

internal interface LyricsHttpClient {
    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): LyricsHttpResponse

    /** [json] sent to [url]: for what should not be in an address, which servers log. */
    suspend fun post(url: String, json: String): LyricsHttpResponse = LyricsHttpResponse(404, "")
}

internal class DefaultLyricsHttpClient(private val http: Http = Http()) : LyricsHttpClient {
    override suspend fun get(url: String, headers: Map<String, String>): LyricsHttpResponse {
        val reply = http.send(
            url = url,
            headers = buildMap {
                put("Accept", "application/json, application/xml, text/xml, */*")
                // Several of these are volunteer-run services. Saying what is asking, and what for, is the
                // least a client can do when it is about to ask them for something.
                put("User-Agent", "Noctorium/0.1 (music player; lyrics lookup)")
                putAll(headers)
            },
            timeoutSeconds = 10,
        )
        return LyricsHttpResponse(reply.status, reply.body)
    }

    override suspend fun post(url: String, json: String): LyricsHttpResponse {
        val reply = http.send(url = url, method = "POST", headers = mapOf("Accept" to "application/json"), body = json, contentType = "application/json; charset=utf-8")
        return LyricsHttpResponse(reply.status, reply.body)
    }
}

internal interface LyricsProvider {
    val id: LyricsProviderId
    suspend fun fetch(query: LyricsQuery): LyricsProviderOutcome
}

internal abstract class JsonLyricsProvider(
    final override val id: LyricsProviderId,
    protected val http: LyricsHttpClient,
) : LyricsProvider {
    protected val json = Json { ignoreUnknownKeys = true }

    protected fun result(
        lines: List<LyricLine>,
        synced: Boolean,
        sourceUrl: String? = null,
        attribution: String? = null,
        message: String? = null,
        allowShortResult: Boolean = false,
    ): LyricsProviderOutcome {
        val substantial = allowShortResult || lines.isEmpty() || (lines.size >= 3 && lines.sumOf { it.text.length } >= 40)
        return if ((lines.isEmpty() && sourceUrl == null) || !substantial) {
            LyricsProviderOutcome(
                id,
                LyricsProviderStatus.NOT_FOUND,
                detail = if (!substantial) t("Result was too short to trust") else t("No matching lyrics"),
            )
        } else {
        LyricsProviderOutcome(
            id,
            if (lines.isEmpty()) LyricsProviderStatus.LINK_ONLY else LyricsProviderStatus.FOUND,
            LyricsResult(id, lines, synced, sourceUrl, attribution, message),
        )
        }
    }

    protected fun parse(body: String): JsonElement = json.parseToJsonElement(body)
}

internal class LrclibProvider(http: LyricsHttpClient) : JsonLyricsProvider(LyricsProviderId.LRCLIB, http) {
    override suspend fun fetch(query: LyricsQuery): LyricsProviderOutcome {
        val exactResponse = http.get(buildQuery("https://lrclib.net/api/get", exactParameters(query)))
        val exactOutcome = when (exactResponse.status) {
            404 -> LyricsProviderOutcome(id, LyricsProviderStatus.NOT_FOUND, detail = t("No exact match"))
            in 200..299 -> outcomeFrom(parse(exactResponse.body).jsonObject)
            else -> error("LRCLIB returned ${exactResponse.status}")
        }
        if (exactOutcome.status == LyricsProviderStatus.FOUND) return exactOutcome

        // LRCLIB's exact endpoint can occasionally select a tiny placeholder even when
        // complete synchronized versions exist. Search and rank its catalog before
        // declaring the provider unavailable.
        val searchResponse = http.get(
            buildQuery(
                "https://lrclib.net/api/search",
                mapOf("track_name" to query.title, "artist_name" to query.artist),
            ),
        )
        if (searchResponse.status == 404) return exactOutcome
        if (searchResponse.status !in 200..299) error("LRCLIB search returned ${searchResponse.status}")

        val candidates = parse(searchResponse.body).jsonArray.mapNotNull { element ->
            val root = element.jsonObject
            val outcome = outcomeFrom(root)
            if (outcome.status != LyricsProviderStatus.FOUND) null
            else LrclibCandidate(outcome, scoreCandidate(root, outcome, query))
        }
        return candidates.maxByOrNull(LrclibCandidate::score)?.outcome?.copy(
            detail = t("Matched from LRCLIB search"),
        ) ?: exactOutcome
    }

    internal fun outcomeFrom(root: JsonObject): LyricsProviderOutcome {
        if (root.boolean("instrumental") == true) {
            return result(
                listOf(LyricLine(t("♪ Instrumental track ♪"))),
                false,
                "https://lrclib.net",
                "LRCLIB",
                allowShortResult = true,
            )
        }
        val (lines, synced) = LyricsParser.fromLrc(root.string("syncedLyrics"), root.string("plainLyrics"))
        return result(
            lines,
            synced,
            root.long("id")?.let { "https://lrclib.net/api/get/$it" } ?: "https://lrclib.net",
            t("Lyrics from LRCLIB"),
        )
    }

    private fun scoreCandidate(
        root: JsonObject,
        outcome: LyricsProviderOutcome,
        query: LyricsQuery,
    ): Int {
        val candidateTitle = normalizeMatchText(root.string("trackName"))
        val candidateArtist = normalizeMatchText(root.string("artistName"))
        val queryTitle = normalizeMatchText(query.title)
        val queryArtist = normalizeMatchText(query.artist)
        val titleScore = when {
            candidateTitle == queryTitle -> 120
            candidateTitle.contains(queryTitle) || queryTitle.contains(candidateTitle) -> 70
            else -> 0
        }
        val artistScore = when {
            candidateArtist == queryArtist -> 90
            candidateArtist.contains(queryArtist) || queryArtist.contains(candidateArtist) -> 55
            else -> 0
        }
        val durationScore = if (query.durationSeconds == null) 0 else {
            val candidateDuration = root.double("duration")?.toLong()
            if (candidateDuration == null) 0 else (35 - kotlin.math.abs(candidateDuration - query.durationSeconds).coerceAtMost(35)).toInt()
        }
        val lineCount = outcome.result?.lines?.size ?: 0
        val qualityScore = lineCount.coerceAtMost(35) + if (outcome.result?.synced == true) 30 else 10
        return titleScore + artistScore + durationScore + qualityScore
    }
}

private data class LrclibCandidate(val outcome: LyricsProviderOutcome, val score: Int)

internal class KaralyrProvider(http: LyricsHttpClient) : JsonLyricsProvider(LyricsProviderId.KARALYR, http) {
    override suspend fun fetch(query: LyricsQuery): LyricsProviderOutcome {
        val response = http.get(buildQuery("https://www.karalyr.com/api/get", exactParameters(query)))
        if (response.status == 404) return LyricsProviderOutcome(id, LyricsProviderStatus.NOT_FOUND, detail = t("No karaoke match"))
        if (response.status !in 200..299) error("Karalyr returned ${response.status}")
        val root = parse(response.body).jsonObject
        val (lines, synced) = LyricsParser.fromLrc(root.string("syncedLyrics"), root.string("plainLyrics"))
        return result(lines, synced, "https://karalyr.com", t("Word-synced lyrics from Karalyr"))
    }
}

internal class SyncLrcProvider(http: LyricsHttpClient) : JsonLyricsProvider(LyricsProviderId.SYNCLRC, http) {
    override suspend fun fetch(query: LyricsQuery): LyricsProviderOutcome {
        val parameters = linkedMapOf("track" to query.title, "artist" to query.artist).apply {
            query.album?.let { put("album", it) }
            query.durationSeconds?.let { put("duration", it.toString()) }
        }
        val response = http.get(buildQuery("https://synclrc.dev/lyrics", parameters))
        if (response.status == 404) return LyricsProviderOutcome(id, LyricsProviderStatus.NOT_FOUND, detail = t("No match"))
        if (response.status !in 200..299) error("SyncLRC returned ${response.status}")
        val root = parse(response.body).jsonObject
        val syncedText = root.string("karaoke") ?: root.string("synced")
        val (lines, synced) = LyricsParser.fromLrc(syncedText, root.string("plain"))
        return result(lines, synced, "https://synclrc.dev", t("Lyrics from SyncLRC"))
    }
}

internal class LyricsOvhProvider(http: LyricsHttpClient) : JsonLyricsProvider(LyricsProviderId.LYRICS_OVH, http) {
    override suspend fun fetch(query: LyricsQuery): LyricsProviderOutcome {
        val url = "https://api.lyrics.ovh/v1/${pathEncode(query.artist)}/${pathEncode(query.title)}"
        val response = http.get(url)
        if (response.status == 404) return LyricsProviderOutcome(id, LyricsProviderStatus.NOT_FOUND, detail = t("No match"))
        if (response.status !in 200..299) error("lyrics.ovh returned ${response.status}")
        val lyrics = parse(response.body).jsonObject.string("lyrics")
        val (lines, synced) = LyricsParser.fromLrc(null, lyrics)
        return result(lines, synced, "https://lyrics.ovh", t("Lyrics from lyrics.ovh"))
    }
}

internal class BetterLyricsProvider(http: LyricsHttpClient) : JsonLyricsProvider(LyricsProviderId.BETTER_LYRICS, http) {
    override suspend fun fetch(query: LyricsQuery): LyricsProviderOutcome {
        val parameters = linkedMapOf("s" to query.title, "a" to query.artist).apply {
            query.album?.let { put("al", it) }
            query.durationSeconds?.let { put("d", it.toString()) }
        }
        val key = System.getenv("NOCTORIUM_BETTER_LYRICS_API_KEY")?.takeIf(String::isNotBlank)
        val response = http.get(
            buildQuery("https://lyrics-api.boidu.dev/getLyrics", parameters),
            key?.let { mapOf("X-API-Key" to it) }.orEmpty(),
        )
        if (response.status in listOf(401, 404, 429)) {
            return LyricsProviderOutcome(id, LyricsProviderStatus.NOT_FOUND, detail = t("No cached match"))
        }
        if (response.status !in 200..299) error("Better Lyrics returned ${response.status}")
        val ttml = parse(response.body).jsonObject.string("ttml").orEmpty()
        val lines = LyricsParser.fromTtml(ttml)
        return result(lines, lines.any { it.startTimeMs != null }, "https://better-lyrics.boidu.dev", t("Syllable-synced lyrics from Better Lyrics"))
    }
}

internal class MusixmatchProvider(http: LyricsHttpClient) : JsonLyricsProvider(LyricsProviderId.MUSIXMATCH, http) {
    override suspend fun fetch(query: LyricsQuery): LyricsProviderOutcome {
        val key = System.getenv(id.keyEnvironment)?.takeIf(String::isNotBlank)
            ?: return LyricsProviderOutcome(id, LyricsProviderStatus.NEEDS_KEY, detail = id.keyEnvironment)
        val parameters = linkedMapOf("q_track" to query.title, "q_artist" to query.artist, "apikey" to key)
        val response = http.get(buildQuery("https://api.musixmatch.com/ws/1.1/matcher.lyrics.get", parameters))
        if (response.status !in 200..299) error("Musixmatch returned ${response.status}")
        val root = parse(response.body).jsonObject
        val lyrics = root["message"]?.jsonObject?.get("body")?.jsonObject?.get("lyrics")?.jsonObject
        val body = lyrics?.string("lyrics_body")
        val copyright = lyrics?.string("lyrics_copyright")
        val (lines, synced) = LyricsParser.fromLrc(null, body)
        return result(lines, synced, musixmatchSearchUrl(query), copyright ?: t("Lyrics from Musixmatch"))
    }
}

internal class HappiProvider(http: LyricsHttpClient) : JsonLyricsProvider(LyricsProviderId.HAPPI, http) {
    override suspend fun fetch(query: LyricsQuery): LyricsProviderOutcome {
        val key = System.getenv(id.keyEnvironment)?.takeIf(String::isNotBlank)
            ?: return LyricsProviderOutcome(id, LyricsProviderStatus.NEEDS_KEY, detail = id.keyEnvironment)
        val response = http.get(
            buildQuery("https://api.happi.dev/v1/lyrics", mapOf("artist" to query.artist, "track" to query.title)),
            mapOf("x-happi-token" to key),
        )
        if (response.status == 404) return LyricsProviderOutcome(id, LyricsProviderStatus.NOT_FOUND, detail = t("No match"))
        if (response.status !in 200..299) error("Happi returned ${response.status}")
        val lyrics = parse(response.body).findString(setOf("lyrics", "plainLyrics", "text"))
        val (lines, synced) = LyricsParser.fromLrc(null, lyrics)
        return result(lines, synced, "https://happi.dev", t("Lyrics from Happi"))
    }
}

internal class GeniusProvider(
    http: LyricsHttpClient,
    private val token: String? = System.getenv(LyricsProviderId.GENIUS.keyEnvironment)?.takeIf(String::isNotBlank),
    private val address: String = System.getenv("NOCTORIUM_MUSIC_URL")?.trim()?.trimEnd('/')?.takeIf(String::isNotBlank) ?: "https://music.noctorium.xyz",
) : JsonLyricsProvider(LyricsProviderId.GENIUS, http) {
    override suspend fun fetch(query: LyricsQuery): LyricsProviderOutcome {
        val search = "https://genius.com/search?q=${encode("${query.artist} ${query.title}")}"
        if (token == null) {
            return page(search, t("Genius does not provide full lyrics through its public API. Open the Genius result instead."), sought = false)
        }
        val response = http.get(
            buildQuery("https://api.genius.com/search", mapOf("q" to "${query.artist} ${bareTitle(query.title).ifBlank { query.title }}")),
            mapOf("Authorization" to "Bearer $token"),
        )
        if (response.status !in 200..299) error("Genius returned ${response.status}")
        val hits = parse(response.body).jsonObject["response"]?.jsonObject?.get("hits")?.jsonArray.orEmpty()
        val url = hits.mapNotNull { it.jsonObject["result"]?.jsonObject }.firstOrNull { isSong(it, query) }?.string("url")
        return page(url?.takeIf(::isGenius) ?: search, t("Open the matched Genius page for full lyrics and annotations."), sought = true)
    }

    /** The song's own page, asked of Noctorium's server, which has a key for Genius's search; null when it knows of none. */
    suspend fun findPage(query: LyricsQuery): String? {
        val asked = JsonObject(mapOf("title" to JsonPrimitive(query.title), "artist" to JsonPrimitive(query.artist)))
        val response = http.post("$address/api/genius", asked.toString())
        if (response.status !in 200..299) return null
        return (parse(response.body).jsonObject["page"] as? JsonObject)?.string("url")?.takeIf(::isGenius)
    }

    private fun page(url: String, message: String, sought: Boolean): LyricsProviderOutcome {
        val outcome = result(emptyList(), false, url, "Genius", message)
        return outcome.copy(result = outcome.result?.copy(pageSought = sought))
    }

    companion object {
        /** Whether [url] is a page of Genius, which is all that the lyrics panel opens in itself. */
        fun isGenius(url: String): Boolean = runCatching { URI(url) }.getOrNull()
            ?.let { it.scheme == "https" && (it.host == "genius.com" || it.host?.endsWith(".genius.com") == true) } == true

        /** The song asked for, not a translation or a cover of it. The server keeps to the same rule: `api/_lib/genius.ts`. */
        internal fun isSong(hit: JsonObject, query: LyricsQuery): Boolean {
            val artist = plain(query.artist.replace(Regex("""\s+-\s+Topic$""", RegexOption.IGNORE_CASE), "").removeSuffix("VEVO"))
            val title = songName(query.title)
            if (artist.isEmpty() || title.isEmpty() || songName(hit.string("title").orEmpty()) != title) return false
            return listOf((hit["primary_artist"] as? JsonObject)?.string("name"), hit.string("artist_names"))
                .map { plain(it.orEmpty()) }
                .any { it.isNotEmpty() && (" $artist " in " $it " || " $it " in " $artist ") }
        }

        private val VERSION = Regex("""\b(remix|mix|live|acoustic|demo|edit|version|instrumental|cover|slowed|reverb|sped|intro|outro|interlude|skit|part|pt|vol)\b""", RegexOption.IGNORE_CASE)

        /** A name in another script with how it is said, or what it means, in brackets after it: Genius writes them so. */
        private val LATIN_TWIN = Regex("""^([^\p{IsLatin}]*\p{L}[^\p{IsLatin}]*?)\s*\(([^()]*\p{IsLatin}[^()]*)\)$""")

        private fun songName(title: String) = plain(bareTitle(title))

        private fun bareTitle(title: String): String {
            val bare = title
                .replace(Regex("""\s*[\[(](feat|ft|with|prod|official|explicit|\d{4} remaster|remaster)\b[^\])]*[\])]""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""\s+[-–—]\s+(\d{4}\s+)?remaster(ed)?\b.*$""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""\s+(feat|ft)\.?\s.*$""", RegexOption.IGNORE_CASE), "")
                .trim()
            val twin = LATIN_TWIN.find(bare) ?: return bare
            return if (VERSION.containsMatchIn(twin.groupValues[2])) bare else twin.groupValues[1]
        }

        private fun plain(text: String) =
            normalizeMatchText(java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFKD).replace(Regex("""\p{M}+"""), ""))
    }
}

/** Whether the lyrics panel may open [url] in itself; anything else belongs in the listener's own browser. */
fun isLyricsPage(url: String): Boolean = GeniusProvider.isGenius(url)

/**
 * Whether the page in the lyrics panel gets to load [url]. It names what the page is made of rather than who advertises
 * on it, which is a list that never ends: what is not named here is an ad, a tracker, or at worst a missing picture.
 */
fun isPartOfLyricsPage(url: String): Boolean {
    if (!url.startsWith("http://") && !url.startsWith("https://")) return true
    // Not java.net.URI, which refuses addresses a browser does not, and a picture's may hold anything.
    val host = url.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#').substringAfterLast('@').substringBefore(':').lowercase()
    return PAGE_HOSTS.any { host == it || host.endsWith(".$it") }
}

/**
 * Run in the page in the lyrics panel once it has loaded. It closes the gaps the page's ads would have filled: they have
 * no names that last, so a gap is a tall box with nothing in it, and one that gets something in it later is shown again.
 * And a computer is sent a page for a wide window, whose columns lie over each other in a panel, so there it gets one.
 *
 * shortcut: the columns go by the page's own class names, so they overlap again if Genius renames them.
 */
val TIDY_LYRICS_PAGE = """
    (() => {
      if (window.noctoriumGaps) return;
      window.noctoriumGaps = true;
      const style = document.createElement('style');
      style.textContent = `@media (max-width: 1000px) {
        [class*="RightSidebar__Container"], [class*="StickyNav-desktop__Subnavigation"], [class*="AppleMusicPlayer-desktop"] { display: none !important; }
        [class*="PageGrid-desktop"]:not([class*="SongHeader"]):not([class*="LyricsEdit"]) { display: block !important; padding-left: 24px !important; padding-right: 24px !important; }
        [class*="Lyrics__Root"] { padding-top: 24px !important; }
        [data-lyrics-container] { margin-bottom: 24px !important; }
        [class*="AnnotationPortal-desktop__Sticky"] { position: fixed !important; inset: auto 0 0 0 !important; transform: none !important; width: auto !important; max-height: 45vh; overflow: hidden auto; z-index: 5; background: #fff; border-top: 2px solid #000; }
        [class*="AnnotationPortal-desktop__Sticky"]:not(:has([class*="BaseAnnotation"])) { display: none !important; }
        div:has(> [class*="PageFooter-desktop__Quarter"]) { display: flex !important; flex-wrap: wrap !important; justify-content: flex-start !important; gap: 24px !important; width: auto !important; margin: 0 !important; padding: 0 24px !important; }
        [class*="PageFooter-desktop__Half"] { width: 100% !important; }
        [class*="PageFooter"] { flex-wrap: wrap !important; min-width: 0 !important; max-width: 100% !important; }
        div:has(> [class*="PageFooter-desktop__Row"], > [class*="PageFooter-desktop__BreadcrumbsRow"]) { display: block !important; }
        [class*="PageFooter-desktop__Row"], [class*="PageFooter-desktop__BreadcrumbsRow"] { padding-left: 24px !important; padding-right: 24px !important; }
        [class*="ProfileHeader__"] { margin-left: 0 !important; }
        .column_layout { display: block !important; }
        [class*="column_layout-column_span"] { width: 100% !important; padding-right: 0 !important; }
      }`;
      document.head.append(style);
      const filled = (box) => box.textContent.trim() || box.querySelector('img,svg,video,audio,iframe,canvas,input,button,a');
      const close = () => {
        document.querySelectorAll('[data-noctorium-gap]').forEach((box) => {
          if (filled(box)) { box.style.removeProperty('display'); box.removeAttribute('data-noctorium-gap'); }
        });
        document.querySelectorAll('div,aside').forEach((box) => {
          const tall = box.offsetHeight;
          if (tall < 85 || tall > 500 || /Image|Cover|Art|Sentinel/.test(box.className) || filled(box)) return;
          if (!/static|relative/.test(getComputedStyle(box).position)) return;
          box.setAttribute('data-noctorium-gap', '');
          box.style.setProperty('display', 'none', 'important');
        });
      };
      close();
      setInterval(close, 1500);
    })()
""".trimIndent()

private val PAGE_HOSTS = listOf(
    "genius.com",
    // Pictures, and the library the page runs on.
    "filepicker.io", "s3.amazonaws.com", "ajax.googleapis.com",
    // The preview it plays, and the videos in it.
    "music.apple.com", "itunes.apple.com", "mzstatic.com", "youtube.com", "youtube-nocookie.com", "ytimg.com", "googlevideo.com",
    // Its cookie question, which is the listener's to answer, and its checks that they are a person.
    "cookiepro.com", "onetrust.com", "cookielaw.org", "challenges.cloudflare.com", "www.google.com", "www.gstatic.com",
)

private fun exactParameters(query: LyricsQuery) = linkedMapOf(
    "track_name" to query.title,
    "artist_name" to query.artist,
).apply {
    query.album?.let { put("album_name", it) }
    query.durationSeconds?.let { put("duration", it.toString()) }
}

internal fun buildQuery(base: String, parameters: Map<String, String>): String =
    base + parameters.entries.joinToString(prefix = "?", separator = "&") { (key, value) -> "${encode(key)}=${encode(value)}" }

private fun encode(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8)
private fun pathEncode(value: String): String = encode(value).replace("+", "%20")
private fun musixmatchSearchUrl(query: LyricsQuery) = "https://www.musixmatch.com/search/${pathEncode("${query.artist} ${query.title}")}"

internal fun JsonObject.string(name: String): String? = this[name]?.jsonPrimitive?.contentOrNull
private fun JsonObject.boolean(name: String): Boolean? = this[name]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull()
internal fun JsonObject.long(name: String): Long? = this[name]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
internal fun JsonObject.double(name: String): Double? = this[name]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
internal fun normalizeMatchText(value: String?): String = value.orEmpty()
    .lowercase()
    .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
    .trim()

private fun JsonElement.findString(names: Set<String>): String? {
    return when (this) {
        is JsonObject -> {
            entries.firstNotNullOfOrNull { (key, value) ->
                if (key in names) value.jsonPrimitiveOrNull()?.contentOrNull else null
            } ?: values.firstNotNullOfOrNull { it.findString(names) }
        }
        else -> null
    }
}

private fun JsonElement.jsonPrimitiveOrNull() = runCatching { jsonPrimitive }.getOrNull()
