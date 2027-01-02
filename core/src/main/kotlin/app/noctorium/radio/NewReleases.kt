package app.noctorium.radio

import app.noctorium.domain.Playlist
import app.noctorium.domain.Track
import app.noctorium.language.t
import app.noctorium.platform.TextFiles
import app.noctorium.settings.SettingsRepository
import app.noctorium.social.FollowedArtist
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path

/** Something an artist put out: a song, or an album to open. One of the two. */
@Serializable
data class Release(val track: Track? = null, val album: Playlist? = null) {
    val id: String get() = track?.queueKey ?: album?.playlistKey.orEmpty()
    val title: String get() = track?.title ?: album?.title.orEmpty()
}

/** What a notification of [new] releases says first: whose it is, or how many there are. */
fun releaseNewsTitle(new: List<FoundRelease>): String =
    new.distinctBy { it.artist.name }.singleOrNull()?.let { t("New from {0}", it.artist.name) } ?: t("New from artists you follow")

/** And beneath it, what it is. */
fun releaseNewsText(new: List<FoundRelease>): String = new.take(3).joinToString(", ") { it.release.title }

/** What is known of one artist's releases: every one seen so far, and when they were last asked for. */
@Serializable
data class ArtistReleases(val artist: FollowedArtist, val seen: Set<String> = emptySet(), val checkedAt: Long = 0)

@Serializable
data class FoundRelease(val artist: FollowedArtist, val release: Release, val foundAt: Long)

@Serializable
data class ReleaseBook(val artists: List<ArtistReleases> = emptyList(), val found: List<FoundRelease> = emptyList())

/**
 * What is new from the artists the listener follows.
 *
 * Most services do not say when something came out, so what an artist had at the last look is remembered and the rest is
 * new. Asking the services is [app.noctorium.core.AppState]'s; the deciding is here, where every case can be a test.
 */
object NewReleases {
    private const val DAY = 24L * 60 * 60 * 1000
    /** A service that could not answer is asked again sooner than tomorrow. */
    private const val AFTER_FAILURE = 3L * 60 * 60 * 1000
    private const val KEPT = 30 * DAY
    private const val MOST_KEPT = 60

    /** The artists of [followed] to ask about now, those waiting longest first, at most [most]. */
    fun due(book: ReleaseBook, followed: List<FollowedArtist>, now: Long, most: Int): List<FollowedArtist> = followed
        .map { artist -> artist to (book.artists.firstOrNull { it.artist.isSameAs(artist) }?.checkedAt ?: 0L) }
        // A clock put back would otherwise leave an artist unasked until it caught up.
        .filter { (_, checked) -> now - checked >= DAY || checked > now }
        .sortedBy { it.second }
        .take(most)
        .map { it.first }

    /**
     * [book] after a look at [artist]: [rows] are their releases as the service lists them, each row newest first, or
     * null when it could not say. The first look only remembers, so following somebody does not make all they ever did
     * new. After it, something not seen before is new when something already seen stands behind it in its row: what
     * turns up at the end of a row is an old one that moved into view because another was taken down.
     */
    fun look(book: ReleaseBook, artist: FollowedArtist, rows: List<List<Release>>?, now: Long): ReleaseBook {
        val known = book.artists.firstOrNull { it.artist.isSameAs(artist) }
        val others = book.artists.filterNot { it.artist.isSameAs(artist) }
        if (rows == null) return book.copy(artists = others + (known ?: ArtistReleases(artist)).copy(checkedAt = now - DAY + AFTER_FAILURE))
        val seen = known?.seen.orEmpty()
        val new = rows.flatMap { row -> row.take(row.indexOfLast { it.id in seen }.coerceAtLeast(0)).filter { it.id !in seen } }
            .distinctBy { it.id }
        return ReleaseBook(
            artists = others + ArtistReleases(artist, seen + rows.flatten().map { it.id }, now),
            found = (new.map { FoundRelease(artist, it, now) } + book.found).distinctBy { it.release.id },
        )
    }

    /** [book] without the artists no longer followed, and without what was new a month ago. */
    fun tidied(book: ReleaseBook, followed: List<FollowedArtist>, now: Long) = ReleaseBook(
        artists = book.artists.filter { known -> followed.any(known.artist::isSameAs) },
        found = book.found.filter { found -> now - found.foundAt < KEPT && followed.any(found.artist::isSameAs) }.take(MOST_KEPT),
    )
}

/** Kept on this device: what an artist had when this device last looked is nothing another one needs. */
class ReleaseBookRepository(private val storePath: Path? = SettingsRepository.defaultSettingsPath()?.resolveSibling("new-releases.json")) {
    private val json = Json { ignoreUnknownKeys = true }

    @Synchronized
    fun load(): ReleaseBook =
        runCatching { storePath?.let(TextFiles::read)?.let { json.decodeFromString(ReleaseBook.serializer(), it) } }.getOrNull() ?: ReleaseBook()

    @Synchronized
    fun save(book: ReleaseBook) {
        val path = storePath ?: return
        Files.createDirectories(path.parent)
        val temporary = path.resolveSibling("${path.fileName}.tmp")
        TextFiles.write(temporary, json.encodeToString(ReleaseBook.serializer(), book))
        TextFiles.moveIntoPlace(temporary, path)
    }
}
