package app.noctorium.playback

import app.noctorium.language.t
import app.noctorium.domain.ProviderType
import app.noctorium.domain.Track
import app.noctorium.downloads.DownloadStore
import app.noctorium.settings.AppDirectories
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.FileTime
import java.time.Instant
import kotlin.io.path.extension
import kotlin.io.path.name

/**
 * Songs kept on the disk once they have played whole, so the next play of one starts at once and needs no network.
 *
 * A file a song, named by its service and id, like a download. When a file was last played is its modified time, so
 * there is no index to go stale: over [maxBytes], the files played longest ago go first. Never a radio station or a
 * file already on the disk. Which engine found the song makes no difference: the song is kept, not its address.
 */
class SongCache(private val folder: () -> Path?) {
    @Volatile var on: Boolean = true
    @Volatile var maxBytes: Long = DEFAULT_MB * MB

    /** The kept file for [track], marked as just played; null when there is none or the cache is off. */
    fun file(track: Track): Path? {
        if (!on || !keeps(track)) return null
        val stem = stem(track)
        val found = files().firstOrNull { it.name.substringBeforeLast('.') == stem } ?: return null
        runCatching { Files.setLastModifiedTime(found, FileTime.from(Instant.now())) }
        return found
    }

    /** Where a song being saved is written first; [keep] moves it into the cache once it is whole. */
    fun partFor(track: Track, extension: String = EXTENSION): Path? =
        if (on && keeps(track)) folder()?.also(Files::createDirectories)?.resolve("${stem(track)}$PART.$extension") else null

    /** Takes [part] in as [track]'s, then makes room. False when it was empty or could not be moved. */
    fun keep(track: Track, part: Path): Boolean {
        val size = runCatching { Files.size(part) }.getOrDefault(0L)
        if (size < MIN_BYTES || !on) {
            runCatching { Files.deleteIfExists(part) }
            return false
        }
        val target = part.resolveSibling("${stem(track)}.${part.extension}")
        val moved = runCatching { Files.move(part, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE) }.isSuccess ||
            runCatching { Files.move(part, target, StandardCopyOption.REPLACE_EXISTING) }.isSuccess
        trim()
        return moved
    }

    /** Deletes the songs played longest ago until the rest fit in [maxBytes]. */
    fun trim() {
        val kept = files().map { it to (runCatching { Files.getLastModifiedTime(it).toMillis() }.getOrDefault(0L)) }.sortedBy { it.second }
        var total = kept.sumOf { runCatching { Files.size(it.first) }.getOrDefault(0L) }
        for ((path, _) in kept) {
            if (total <= maxBytes) break
            val size = runCatching { Files.size(path) }.getOrDefault(0L)
            if (runCatching { Files.deleteIfExists(path) }.getOrDefault(false)) total -= size
        }
    }

    fun bytes(): Long = files().sumOf { runCatching { Files.size(it) }.getOrDefault(0L) }

    fun clear() {
        (files() + parts()).forEach { runCatching { Files.deleteIfExists(it) } }
    }

    private fun listing(): List<Path> = runCatching {
        val dir = folder()?.takeIf(Files::isDirectory) ?: return emptyList()
        Files.list(dir).use { stream -> stream.filter(Files::isRegularFile).toList() }
    }.getOrDefault(emptyList())

    private fun files(): List<Path> = listing().filterNot { PART in it.name }
    private fun parts(): List<Path> = listing().filter { PART in it.name }

    companion object {
        const val MB = 1024L * 1024L
        const val DEFAULT_MB = 1024L
        /** The sizes Settings offers, in megabytes. */
        val SIZES_MB = listOf(256L, 512L, 1024L, 2048L, 4096L)
        /** Matroska takes every codec the services send, so mpv writes the song as it came, nothing re-encoded. */
        const val EXTENSION = "mka"
        private const val PART = ".part"
        /** Less than this is not a song but a failed save. */
        private const val MIN_BYTES = 16 * 1024L

        /** The cache in Noctorium's own folder, where the desktop and the terminal keep it. */
        fun inAppFolder(): SongCache = SongCache { AppDirectories.resolve("song-cache") }

        fun keeps(track: Track): Boolean =
            track.provider != ProviderType.RADIO && track.provider != ProviderType.LOCAL &&
                (track.sourceUrl.startsWith("https://") || track.sourceUrl.startsWith("http://"))

        fun stem(track: Track): String = DownloadStore.fileStem(track.provider, track.id)

        /** The file type an address serves, for a song saved from it: YouTube says it in `mime`, others in the path. */
        fun extensionOf(address: String): String {
            val mime = Regex("[?&]mime=audio(?:%2F|/)(\\w+)").find(address)?.groupValues?.get(1)
            if (mime != null) return if (mime == "mp4") "m4a" else mime
            val path = address.substringBefore('?').substringAfterLast('/')
            return path.substringAfterLast('.', "").lowercase().takeIf { it in setOf("mp3", "m4a", "opus", "ogg", "webm", "aac", "flac") } ?: "audio"
        }

        /** "1.2 GB", "340 MB": how much the cache takes, for Settings. */
        fun describe(bytes: Long): String = when {
            bytes >= 1024 * MB -> t("{0} GB", "%.1f".format(java.util.Locale.ROOT, bytes / (1024.0 * MB)))
            else -> t("{0} MB", bytes / MB)
        }
    }
}
