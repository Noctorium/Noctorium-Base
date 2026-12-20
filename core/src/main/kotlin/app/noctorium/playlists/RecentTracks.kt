package app.noctorium.playlists

import app.noctorium.platform.TextFiles

import app.noctorium.domain.Track
import app.noctorium.domain.decodeEach
import app.noctorium.settings.SettingsRepository
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path

/**
 * The tracks played most recently, newest first. Home leads with these because what someone reached for
 * yesterday is a better opening row than a canned search query.
 */
class RecentTracksRepository(
    private val storePath: Path? = defaultStorePath(),
) {
    private val json = Json { ignoreUnknownKeys = true }

    @Synchronized
    fun load(): List<Track> = runCatching {
        val path = storePath ?: return@runCatching emptyList()
        if (!Files.isRegularFile(path)) emptyList()
        else json.decodeEach(Track.serializer(), TextFiles.read(path).orEmpty()).take(LIMIT)
    }.getOrDefault(emptyList())

    @Synchronized
    fun save(tracks: List<Track>) {
        val path = storePath ?: return
        Files.createDirectories(path.parent)
        val temporary = path.resolveSibling("${path.fileName}.tmp")
        TextFiles.write(temporary, json.encodeToString(tracks.take(LIMIT)))
        TextFiles.moveIntoPlace(temporary, path)
    }

    companion object {
        const val LIMIT = 24

        fun defaultStorePath(): Path? = SettingsRepository.defaultSettingsPath()?.resolveSibling("recent.json")
    }
}

/**
 * The account's Jump back in, the newest across every device, at the front -- each song as this device knows it where it
 * does, since the account keeps only one artist line -- then this device's own older ones.
 */
fun recentWithAccount(account: List<Track>, local: List<Track>, limit: Int = RecentTracksRepository.LIMIT): List<Track> {
    val known = local.associateBy { it.queueKey }
    return (account.map { known[it.queueKey] ?: it } + local).distinctBy { it.queueKey }.take(limit)
}

/** Puts [track] at the front, without letting a track appear twice or the list grow without bound. */
fun recentWith(current: List<Track>, track: Track, limit: Int = RecentTracksRepository.LIMIT): List<Track> =
    (listOf(track) + current.filterNot { it.queueKey == track.queueKey }).take(limit)
