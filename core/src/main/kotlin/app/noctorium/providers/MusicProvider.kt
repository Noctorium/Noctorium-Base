package app.noctorium.providers

import app.noctorium.domain.*

interface MusicProvider {
    val type: ProviderType

    suspend fun getHome(): List<HomeSection>
    suspend fun search(query: String): SearchResults
    suspend fun getTrack(id: String): Track?
    suspend fun getRecommendations(context: PlaybackContext): List<Track>

    /** The signed-in listener's own playlists. Empty when the provider has no account surface. */
    suspend fun getLibraryPlaylists(): List<Playlist> = emptyList()

    /** Tracks of one playlist returned by [getLibraryPlaylists], as quickly as the provider allows. */
    suspend fun getPlaylistTracks(playlist: Playlist): List<Track> = emptyList()

    /**
     * Fully resolved tracks for a 1-based slice of a playlist, used to fill in artwork and durations that the
     * quick listing leaves out.
     */
    suspend fun resolvePlaylistTracks(playlist: Playlist, from: Int, to: Int): List<Track> = emptyList()

    /**
     * The newest releases of the artist whose page is [artist], in as many rows as the service keeps them in -- albums,
     * singles -- each newest first. Empty where there is no such list; throws when it could not be read.
     */
    suspend fun newestReleases(artist: Playlist): List<List<Playlist>> = emptyList()
}

