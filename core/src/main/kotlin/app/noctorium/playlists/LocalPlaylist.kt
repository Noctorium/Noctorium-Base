package app.noctorium.playlists

import app.noctorium.platform.TextFiles

import app.noctorium.domain.ForgivingTrackList
import app.noctorium.domain.Track
import app.noctorium.domain.decodeEach
import app.noctorium.settings.SettingsRepository
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.util.UUID

/** A playlist the listener assembled inside Noctorium, free to mix tracks from every provider. */
@Serializable
data class LocalPlaylist(
    val id: String,
    val title: String,
    /** Read a song at a time, so one from a service a later version added costs that song and not the playlist. */
    @Serializable(with = ForgivingTrackList::class)
    val tracks: List<Track> = emptyList(),
    val createdAtEpochSeconds: Long = 0,
    val updatedAtEpochSeconds: Long = 0,
    /**
     * What an import made this playlist from, so that importing again replaces its songs rather than making a
     * second copy beside it. Null for a playlist the listener made, which no import ever touches -- and for every
     * playlist in a file from before imports, which therefore reads as it always did.
     */
    val importedFrom: PlaylistImport? = null,
    /**
     * A Noctorium playlist: on every Noctorium the listener uses, kept in their own storage -- see
     * [NoctoriumPlaylistSync]. False for a local playlist, which stays on this device, as every playlist from
     * before Noctorium playlists does.
     */
    val synced: Boolean = false,
    /** When it was last changed, in milliseconds, for telling which of two copies is newer. 0 before this was kept. */
    val updatedAtMillis: Long = 0,
    /**
     * A smart playlist's rules: its songs are worked out from them whenever it is opened or played (see
     * [SmartPlaylists]), and [tracks] is left empty. Null for every other playlist.
     */
    val smart: SmartRules? = null,
    /** Made together with friends, on the account server; null for every other playlist. See [SharedPlaylists]. */
    val shared: SharedPart? = null,
    /** When each song was liked, in the one playlist that is [LIKES_ID]; null for every other. See NoctoriumLikes. */
    val likes: LikesPart? = null,
) {
    val trackCount: Int get() = tracks.size

    /** When it was last changed, in milliseconds, from the seconds a playlist from before was kept with. */
    fun updatedAtMillisOrSeconds(): Long = if (updatedAtMillis > 0) updatedAtMillis else updatedAtEpochSeconds * 1000

    companion object {
        fun create(title: String, now: Long = Instant.now().epochSecond, synced: Boolean = false) = LocalPlaylist(
            id = UUID.randomUUID().toString(),
            title = title,
            createdAtEpochSeconds = now,
            updatedAtEpochSeconds = now,
            synced = synced,
            updatedAtMillis = System.currentTimeMillis(),
        )
    }
}

/**
 * Where an imported playlist came from: [source], what was imported -- [SPOTIFY_DATA] for Spotify's data download --
 * and [key], which playlist in it, so the same one is found again by the next import of the same source.
 */
@Serializable
data class PlaylistImport(
    val source: String,
    val key: String,
    val importedAtEpochSeconds: Long = 0,
) {
    companion object {
        /** Spotify's "Download your data" export; [key] is `liked-songs`, or `playlist:` and the playlist's name there. */
        const val SPOTIFY_DATA = "spotify-data"
    }
}

class LocalPlaylistRepository(
    private val storePath: Path? = defaultStorePath(),
) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    @Synchronized
    fun load(): List<LocalPlaylist> = runCatching {
        val path = storePath ?: return@runCatching emptyList()
        if (!Files.isRegularFile(path)) emptyList()
        else json.decodeEach(LocalPlaylist.serializer(), TextFiles.read(path).orEmpty())
    }.getOrDefault(emptyList())

    @Synchronized
    fun save(playlists: List<LocalPlaylist>) {
        val path = storePath ?: return
        Files.createDirectories(path.parent)
        val temporary = path.resolveSibling("${path.fileName}.tmp")
        TextFiles.write(temporary, json.encodeToString(playlists))
        TextFiles.moveIntoPlace(temporary, path)
    }

    companion object {
        fun defaultStorePath(): Path? = SettingsRepository.defaultSettingsPath()?.resolveSibling("playlists.json")
    }
}
