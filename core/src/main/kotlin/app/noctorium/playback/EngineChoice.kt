package app.noctorium.playback

import app.noctorium.domain.Artist
import app.noctorium.domain.ProviderType
import app.noctorium.domain.Track
import app.noctorium.engine.NoctoriumEngine
import app.noctorium.engine.Provider
import app.noctorium.settings.AppDirectories
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/** Where the engine found a song's audio, and the browser the address was issued to when that matters. */
class FoundAudio(val address: String, val userAgent: String? = null)

/** The Noctorium engine, as [EngineChoice] asks it. */
interface SongFinder : AutoCloseable {
    suspend fun search(provider: ProviderType, query: String, limit: Int): List<Track>
    suspend fun audio(sourceUrl: String): FoundAudio
    /** Null is all of them. */
    suspend fun forget(sourceUrl: String?)
}

/**
 * The listener's choice of engine: the original, which is the backend itself, or Noctorium's own in front of it.
 *
 * Every answer here is null when the original should be asked: the engine is not chosen, could not start on this
 * device, failed, took too long or found nothing. So choosing it can cost a wait and never a song.
 */
class EngineChoice(private val start: () -> SongFinder = ::NoctoriumSongFinder) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var running: Deferred<SongFinder?>? = null

    /** The songs the engine found, and those whose address the player was then refused: the original's turn next. */
    private val found = ConcurrentHashMap.newKeySet<String>()
    private val refused = ConcurrentHashMap.newKeySet<String>()

    val chosen: Boolean get() = running != null

    /** True when this changed anything. */
    @Synchronized
    fun choose(on: Boolean): Boolean {
        if (on == chosen) return false
        val before = running
        // Started at once, so that the first song does not wait for it.
        running = if (on) scope.async { starting() } else null
        found.clear()
        refused.clear()
        before?.let { scope.launch { it.await()?.close() } }
        return true
    }

    private fun starting(): SongFinder? = try {
        start()
    } catch (failure: Throwable) {
        // Not for this kind of computer, or not in this build: an Error rather than an Exception.
        PlaybackLog.event("engine_unavailable", mapOf("message" to (failure.message ?: failure::class.java.name)))
        null
    }

    private suspend fun <T : Any> ask(what: String, patienceMs: Long, question: suspend (SongFinder) -> T?): T? {
        val engine = running ?: return null
        return try {
            withTimeoutOrNull(patienceMs) { engine.await()?.let { question(it) } }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            PlaybackLog.event("engine_failed", mapOf("what" to what, "message" to failure.message))
            null
        }
    }

    suspend fun search(provider: ProviderType, query: String, limit: Int): List<Track>? =
        ask("search", SEARCH_PATIENCE_MS) { it.search(provider, query, limit).ifEmpty { null } }

    suspend fun audio(sourceUrl: String): FoundAudio? {
        if (refused.remove(sourceUrl)) return null
        return ask("audio", AUDIO_PATIENCE_MS) { it.audio(sourceUrl) }?.also { found += sourceUrl }
    }

    /** The player was refused what was found for [sourceUrl]. */
    fun forget(sourceUrl: String) {
        if (!chosen || !found.remove(sourceUrl)) return
        refused += sourceUrl
        scope.launch { ask("forget", SEARCH_PATIENCE_MS) { it.forget(sourceUrl) } }
    }

    /** The device is on another network, where no address found before will do. */
    fun forgetAll() {
        if (chosen) scope.launch { ask("forget", SEARCH_PATIENCE_MS) { it.forget(null) } }
    }

    private companion object {
        const val SEARCH_PATIENCE_MS = 8_000L
        const val AUDIO_PATIENCE_MS = 12_000L
    }
}

/** The engine itself. Its classes come with the desktop's jar and the phone's library, and are not in core. */
internal class NoctoriumSongFinder : SongFinder {
    private val engine: NoctoriumEngine

    init {
        AppDirectories.resolve("engine")?.let { System.setProperty("noctorium.engine.folder", it.toString()) }
        engine = NoctoriumEngine()
    }

    override suspend fun search(provider: ProviderType, query: String, limit: Int): List<Track> {
        val where = when (provider) {
            ProviderType.YOUTUBE_MUSIC -> Provider.YOUTUBE_MUSIC
            ProviderType.YOUTUBE_VIDEO -> Provider.YOUTUBE
            ProviderType.SOUNDCLOUD -> Provider.SOUNDCLOUD
            else -> return emptyList()
        }
        return engine.search(query, listOf(where)).mapNotNull { song ->
            trackFrom(provider, song.url, song.title, song.artist, song.durationMs, song.artwork)
        }.take(limit)
    }

    override suspend fun audio(sourceUrl: String): FoundAudio =
        engine.resolve(sourceUrl).let { FoundAudio(it.url, it.headers["User-Agent"]) }

    override suspend fun forget(sourceUrl: String?) = engine.forget(sourceUrl)

    override fun close() = engine.close()
}

private val VIDEO_ID = Regex("""[?&]v=([\w-]{11})""")
private val TOPIC_SUFFIX = Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE)

/** A song of the engine's as the rest of Noctorium knows it: by the id and the address the original engine gives it. */
internal fun trackFrom(provider: ProviderType, url: String, title: String, artist: String, durationMs: Long?, artwork: String?): Track? {
    val id = if (provider == ProviderType.SOUNDCLOUD) {
        url.substringAfter("soundcloud.com/", "").substringBefore('?').trim('/')
    } else {
        VIDEO_ID.find(url)?.groupValues?.get(1).orEmpty()
    }
    if (id.isEmpty() || title.isBlank()) return null
    val name = artist.replace(TOPIC_SUFFIX, "").trim()
    return Track(
        provider = provider,
        id = id,
        title = title,
        artists = if (name.isEmpty()) emptyList() else listOf(Artist("${provider.name}:$name", name, provider)),
        durationMs = durationMs,
        artworkUrl = artwork ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg".takeIf { provider != ProviderType.SOUNDCLOUD },
        sourceUrl = when (provider) {
            ProviderType.YOUTUBE_MUSIC -> "https://music.youtube.com/watch?v=$id"
            ProviderType.YOUTUBE_VIDEO -> "https://www.youtube.com/watch?v=$id"
            else -> url
        },
    )
}
