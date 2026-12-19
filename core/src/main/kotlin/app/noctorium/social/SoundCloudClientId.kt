package app.noctorium.social

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import app.noctorium.platform.TextFiles
import app.noctorium.settings.SettingsRepository
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path

/**
 * Finds the public client identifier SoundCloud's own website uses.
 *
 * Their API refuses requests that do not carry one, and since app registration has been closed for years there
 * is no way to be issued one. The website publishes its own in plain JavaScript, so Noctorium reads it from there,
 * the same way every other third-party SoundCloud client does. It rotates occasionally, which is why
 * [invalidate] exists — a stale identifier is refetched rather than treated as a permanent failure.
 */
class SoundCloudClientIdProvider internal constructor(
    /** Where the identifier is kept between launches, so a song's first play does not wait for the scrape. */
    private val savedAt: Path? = null,
    private val fetch: suspend (String) -> String? = ::fetchText,
) {
    /** What the platforms build. The constructor above is internal so tests can script the fetch. */
    constructor() : this(SettingsRepository.defaultSettingsPath()?.resolveSibling("soundcloud-client-id.txt"), ::fetchText)

    @Volatile private var cached: String? = null

    suspend fun clientId(): String? {
        cached?.let { return it }
        // shortcut: a saved id is trusted for SAVED_FOR_MS, not checked; if SoundCloud rotates it sooner, its
        // songs fall back to the slower extractor until then. Upgrade by invalidating on a 401 from the API.
        saved()?.let { return it.also { cached = it } }
        return withContext(Dispatchers.IO) {
            val page = fetch(HOME) ?: return@withContext null
            val scripts = SCRIPT.findAll(page).map { it.groupValues[1] }.toList().reversed()
            // The identifier lives in one of the last bundles, so searching from the end finds it sooner.
            for (script in scripts) {
                val body = fetch(script) ?: continue
                extractClientId(body)?.let { found ->
                    cached = found
                    savedAt?.let { path -> runCatching { Files.createDirectories(path.parent); TextFiles.write(path, found) } }
                    return@withContext found
                }
            }
            null
        }
    }

    /** Forgets the identifier so the next call goes looking again, used when SoundCloud starts refusing it. */
    fun invalidate() {
        cached = null
        savedAt?.let { runCatching { Files.deleteIfExists(it) } }
    }

    private fun saved(): String? = runCatching {
        val path = savedAt ?: return null
        if (!Files.isRegularFile(path)) return null
        if (System.currentTimeMillis() - Files.getLastModifiedTime(path).toMillis() > SAVED_FOR_MS) return null
        TextFiles.read(path)?.trim()?.takeIf { CLIENT_ID.matches("client_id=$it") }
    }.getOrNull()

    internal companion object {
        const val SAVED_FOR_MS = 12 * 60 * 60 * 1000L
        const val HOME = "https://soundcloud.com/"
        private val SCRIPT = Regex("""src="(https://[^"]+\.js[^"]*)"""")
        private val CLIENT_ID = Regex("""client_id[=:]"?([A-Za-z0-9]{28,40})"?""")

        fun extractClientId(script: String): String? = CLIENT_ID.find(script)?.groupValues?.get(1)
    }
}

private suspend fun fetchText(url: String): String? = withContext(Dispatchers.IO) {
    runCatching {
        val connection = URI(url).toURL().openConnection().apply {
            connectTimeout = 8_000
            readTimeout = 15_000
            // SoundCloud serves a different page to clients that do not look like browsers.
            setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
        }
        connection.getInputStream().use { it.readBytes().decodeToString() }
    }.getOrNull()
}
