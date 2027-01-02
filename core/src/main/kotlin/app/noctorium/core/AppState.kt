package app.noctorium.core

import app.noctorium.language.Languages
import app.noctorium.language.Language
import app.noctorium.language.t
import app.noctorium.bandcamp.BandcampGenre

import app.noctorium.bandcamp.BandcampMusicProvider
import app.noctorium.deezer.DeezerMusicProvider
import app.noctorium.applemusic.AppleMusicClient
import app.noctorium.applemusic.AppleMusicDeveloperToken
import app.noctorium.applemusic.AppleMusicProvider
import app.noctorium.tidal.TidalAccess
import app.noctorium.tidal.TidalApp
import app.noctorium.tidal.TidalApplication
import app.noctorium.tidal.TidalAuth
import app.noctorium.tidal.TidalClient
import app.noctorium.tidal.TidalMusicProvider
import app.noctorium.downloads.DownloadManager
import app.noctorium.downloads.MusicExport
import app.noctorium.downloads.DownloadsState
import app.noctorium.discord.DiscordPresenceSettings
import app.noctorium.discord.DiscordPresenceStatus
import app.noctorium.domain.*
import app.noctorium.lyrics.LyricsProviderId
import app.noctorium.lyrics.LyricsProviderOutcome
import app.noctorium.lyrics.LyricsProviderStatus
import app.noctorium.lyrics.LyricsRepository
import app.noctorium.lyrics.LyricsUiState
import app.noctorium.playback.BackendException
import kotlinx.coroutines.flow.first
import app.noctorium.domain.Artist
import app.noctorium.domain.isArtistPage
import app.noctorium.domain.isAlbumPage
import app.noctorium.domain.soundCloudProfileOf
import app.noctorium.domain.namesMatch
import app.noctorium.domain.ARTIST_NAMED
import app.noctorium.playback.MusicBackend
import app.noctorium.playback.QueueManager
import app.noctorium.playback.Crossfade
import app.noctorium.playback.isSoundCloudPreview
import app.noctorium.playback.soundCloudRefusal
import app.noctorium.playback.RepeatMode
import app.noctorium.playback.PlaybackLog
import app.noctorium.playback.SessionProbe
import app.noctorium.playback.ServiceStream
import app.noctorium.playback.ServiceStreams
import app.noctorium.playback.UncheckedSession
import app.noctorium.platform.SystemBridge
import app.noctorium.discord.PresenceReporter
import app.noctorium.discord.NoPresenceReporter
import app.noctorium.playback.AccountProbeOutcome
import app.noctorium.playback.AccountProbeRequest
import app.noctorium.playback.PlaybackEngine
import app.noctorium.playback.MIN_SPEED
import app.noctorium.playback.MAX_SPEED
import app.noctorium.playback.PlaybackState
import app.noctorium.playback.QueueState
import app.noctorium.playback.PlaybackStatus
import app.noctorium.playback.VolumeBoost
import app.noctorium.playlists.LIKES_ID
import app.noctorium.playlists.LocalPlaylist
import app.noctorium.playlists.ServiceLikes
import app.noctorium.playlists.emptyLikes
import app.noctorium.playlists.isLikes
import app.noctorium.playlists.liked
import app.noctorium.playlists.likesKey
import app.noctorium.playlists.shown
import app.noctorium.playlists.unliked
import app.noctorium.playlists.withService
import app.noctorium.playlists.canBeShared
import app.noctorium.playlists.LocalPlaylistRepository
import app.noctorium.playlists.PlaylistShareLink
import app.noctorium.playlists.SmartPlaylists
import app.noctorium.playlists.SmartRules
import app.noctorium.radio.Mood
import app.noctorium.radio.Discovery
import app.noctorium.radio.FoundRelease
import app.noctorium.radio.NewReleases
import app.noctorium.radio.Release
import app.noctorium.radio.ReleaseBook
import app.noctorium.radio.ReleaseBookRepository
import app.noctorium.radio.interleave
import app.noctorium.radio.RadioMix
import app.noctorium.playlists.RecentTracksRepository
import app.noctorium.playlists.PinnedTracksRepository
import app.noctorium.playlists.isPinned
import app.noctorium.playlists.togglePinned
import app.noctorium.playlists.recentWith
import app.noctorium.playlists.recentWithAccount
import app.noctorium.library.TrackEdit
import app.noctorium.library.TrackEditsRepository
import app.noctorium.library.edited
import app.noctorium.library.withEdit
import app.noctorium.history.HistoryEntry
import app.noctorium.history.PlayHistory
import app.noctorium.history.onThisDayDates
import app.noctorium.history.songsPlayedOn
import app.noctorium.playback.SegmentSkipper
import app.noctorium.playback.SponsorBlockClient
import app.noctorium.playlists.shareableText
import app.noctorium.providers.MusicProvider
import app.noctorium.providers.BackendMusicProvider
import app.noctorium.scrobble.AudioscrobblerSite
import app.noctorium.scrobble.ScrobbleLog
import app.noctorium.scrobble.ScrobbleManager
import app.noctorium.social.LikeOutcome
import app.noctorium.social.SoundCloudLikeClient
import app.noctorium.social.SoundCloudToken
import app.noctorium.social.soundCloudCookieHeader
import app.noctorium.social.LikeResult
import app.noctorium.social.SoundCloudAccountClient
import app.noctorium.social.PlaylistWriteResult
import app.noctorium.social.SoundCloudClientIdProvider
import app.noctorium.social.SoundCloudPlaylistClient
import app.noctorium.social.secretOf
import app.noctorium.social.InnertubeKeyProvider
import app.noctorium.social.ArtistFollow
import app.noctorium.social.FollowedArtist
import app.noctorium.social.KnownFollow
import app.noctorium.social.followedArtistOf
import app.noctorium.social.YouTubePlaylistDetails
import app.noctorium.social.YouTubeSignIn
import app.noctorium.social.cookieHeaderFor
import app.noctorium.auth.HarvestedCookie
import app.noctorium.auth.SessionTransfer
import app.noctorium.auth.TransferredSession
import app.noctorium.auth.YouTubeSessionRefresh
import app.noctorium.auth.isYouTubeSignedIn
import app.noctorium.auth.parsePastedCookies
import app.noctorium.auth.readCookieFile
import app.noctorium.auth.toHarvested
import app.noctorium.auth.toTransferred
import app.noctorium.auth.writeCookieFile
import app.noctorium.social.YouTubeMusicClient
import app.noctorium.social.YouTubeChannel
import app.noctorium.social.YouTubeSession
import app.noctorium.social.cookieHeaderFor
import app.noctorium.social.SoundCloudRefreshResult
import app.noctorium.social.SoundCloudTokenRefresh
import app.noctorium.spotify.SpotifyAccess
import app.noctorium.spotify.SpotifyAccessLevel
import app.noctorium.spotify.SpotifyConnectEngine
import app.noctorium.playback.RoutingPlaybackEngine
import app.noctorium.playback.ChosenPlaybackEngine
import app.noctorium.spotify.SpotifyApplication
import app.noctorium.spotify.SpotifyAuth
import app.noctorium.spotify.SpotifyClient
import app.noctorium.matching.ReferenceMatch
import app.noctorium.matching.ReferenceMatchStore
import app.noctorium.spotify.SpotifyMusicProvider
import app.noctorium.spotify.SpotifyRead
import app.noctorium.spotify.SpotifyDataExport
import app.noctorium.spotify.SpotifyExport
import app.noctorium.spotify.SpotifyExportUnreadable
import app.noctorium.spotify.SpotifyPublicCopies
import app.noctorium.spotify.SpotifyPublicLibrary
import app.noctorium.spotify.SpotifyPublicPages
import app.noctorium.spotify.SpotifyPublicRead
import app.noctorium.spotify.SpotifyUnavailable
import app.noctorium.spotify.into
import app.noctorium.spotify.isSpotifyShortLink
import app.noctorium.spotify.spotifyPlaylistIdIn
import app.noctorium.spotify.SPOTIFY_WITHOUT_SIGN_IN
import app.noctorium.spotify.usesOwnSpotifyApp
import app.noctorium.account.AccountResult
import app.noctorium.account.ProfileChange
import app.noctorium.account.DeviceSignInPoll
import app.noctorium.account.ListeningStats
import app.noctorium.account.PlayReport
import app.noctorium.account.NoctoriumAccountClient
import app.noctorium.connect.Command
import app.noctorium.connect.CommandType
import app.noctorium.connect.ConnectHost
import app.noctorium.connect.ConnectManager
import app.noctorium.connect.ConnectPeer
import app.noctorium.account.PeopleList
import app.noctorium.account.PeopleReply
import app.noctorium.account.PeopleState
import app.noctorium.account.Person
import app.noctorium.connect.ConnectState
import app.noctorium.together.RoomAction
import app.noctorium.together.TogetherClient
import app.noctorium.together.TogetherHost
import app.noctorium.together.TogetherManager
import app.noctorium.together.TogetherState
import app.noctorium.together.defaultListenUrl
import app.noctorium.together.toRoomSong
import app.noctorium.connect.DeviceKind
import app.noctorium.connect.MusicPlace
import app.noctorium.connect.NetworkPresence
import app.noctorium.connect.PlaybackSnapshot
import app.noctorium.connect.QueueSnapshot
import app.noctorium.connect.toWire
import app.noctorium.net.ShortLinks
import app.noctorium.net.networkFailureMessage
import app.noctorium.net.readableFailure
import app.noctorium.playback.SleepTimer
import app.noctorium.playback.SleepTimerState
import app.noctorium.update.AppVersion
import app.noctorium.update.AvailableUpdate
import app.noctorium.update.UpdateCheck
import app.noctorium.update.UpdateChecker
import app.noctorium.update.UpdateClock
import app.noctorium.update.UpdateDownloader
import app.noctorium.update.UpdateInstaller
import app.noctorium.update.UpdateState
import app.noctorium.update.fetchAndInstall
import app.noctorium.update.shouldPromptAbout
import app.noctorium.account.NoctoriumServer
import app.noctorium.account.NoctoriumUser
import app.noctorium.account.ServerAnswer
import app.noctorium.account.ServerChoice
import app.noctorium.account.findNoctoriumServer
import app.noctorium.settings.*
import app.noctorium.widgets.StreamWidgetPreferences
import app.noctorium.widgets.StreamWidgetServer
import app.noctorium.widgets.StreamWidgetStatus
import app.noctorium.widgets.StreamWidgetTheme
import app.noctorium.widgets.WidgetAccent
import app.noctorium.widgets.WidgetPlayback
import kotlinx.serialization.json.Json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.withLock
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.min

@kotlinx.serialization.Serializable
/**
 * The places the window or the phone can show.
 *
 * TOGETHER is Listen Together's: a room with other people. CONNECT is Noctorium Connect's own page: where the music is, every device on the network with what it is
 * playing, and moving the music between them. Everything it shows is in [AppState.connect] and
 * [AppState.musicPlace]; everything it does is [AppState.playOn], [AppState.playHere] and [AppState.moveMusic].
 */
enum class Destination { HOME, SEARCH, LINK, LIBRARY, DOWNLOADS, NOW_PLAYING, QUEUE, SETTINGS, CONNECT, TOGETHER, ACCOUNT }

/** What to do with a pasted link. Playing it is what pasting means; the rest are one tap away. */
/** What a pasted link is for. KEEP: its songs as a playlist in the library, which the setup's "Bring your music" uses. */
enum class LinkAction { PLAY, QUEUE, DOWNLOAD, SAVE, KEEP }

enum class LinkStatus { IDLE, OPENING, DONE, FAILED }

/** The link pasted last, and what came of it. */
data class LinkState(
    val status: LinkStatus = LinkStatus.IDLE,
    val link: MusicLink? = null,
    val action: LinkAction = LinkAction.PLAY,
    /** What the link turned out to be: the one track, or a playlist's worth. */
    val tracks: List<Track> = emptyList(),
    val message: String? = null,
    /**
     * The link is a public Spotify playlist, read from its public page, that the library does not follow yet: a
     * player offers "Keep in library", which is [AppState.addSpotifyPublicPlaylist] with [link]'s url, and this goes
     * back to false once it is kept.
     */
    val canKeepInLibrary: Boolean = false,
)
/** Which service's rows Home shows. */
enum class ProviderFilter(displayName: String) {
    ALL("All"),
    YOUTUBE_MUSIC("YouTube Music"),
    SOUNDCLOUD("SoundCloud"),
    BANDCAMP("Bandcamp"),
    SPOTIFY("Spotify"),
    DEEZER("Deezer"),
    TIDAL("Tidal"),
    APPLE_MUSIC("Apple Music");

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)

    /** Whether a row from [provider] belongs under this filter. YouTube's videos count as YouTube Music. */
    fun matches(provider: ProviderType): Boolean = when (this) {
        ALL -> true
        YOUTUBE_MUSIC -> provider == ProviderType.YOUTUBE_MUSIC || provider == ProviderType.YOUTUBE_VIDEO
        SOUNDCLOUD -> provider == ProviderType.SOUNDCLOUD
        BANDCAMP -> provider == ProviderType.BANDCAMP
        SPOTIFY -> provider == ProviderType.SPOTIFY

        DEEZER -> provider == ProviderType.DEEZER
        TIDAL -> provider == ProviderType.TIDAL
        APPLE_MUSIC -> provider == ProviderType.APPLE_MUSIC
    }
}

/**
 * What a search looks for: songs from the music services, or radio stations from anywhere in the world. Music
 * unless the listener picks Radio, and Music again each time Noctorium starts -- a search box that had quietly
 * stayed on radio would read as every service having gone quiet.
 */
enum class SearchKind(displayName: String) {
    MUSIC("Music"),
    RADIO("Radio"),
    /** Artists by name, each opening their page on their service: see [AppState.openArtist]. */
    ARTISTS("Artists"),
    /** Playlists by name, from every service searched, each opening as a playlist does. */
    PLAYLISTS("Playlists"),
    /** Songs from a line of their words, as YouTube Music's own search finds them: see [AppState.searchLyricsLine]. */
    LYRICS("Lyrics"),
    /** People on Noctorium, each opening their profile: what they play now and played last, as they let it be seen. */
    USERS("Users"),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
}

enum class SearchMode(displayName: String) {
    HYBRID("Hybrid"),
    SOUNDCLOUD("SoundCloud"),
    YOUTUBE_MUSIC("YouTube Music"),
    YOUTUBE_VIDEO("YouTube Videos"),
    BANDCAMP("Bandcamp"),
    SPOTIFY("Spotify"),
    DEEZER("Deezer"),
    TIDAL("Tidal"),
    APPLE_MUSIC("Apple Music"),
    ;

    private val displayNameInEnglish = displayName
    val displayName: String get() = t(displayNameInEnglish)
}

/**
 * What an artist's page shows above their songs: their picture, a line about them, how many follow them, and their page
 * on the service itself. Whatever the service does not say is null, and the page does without it.
 */
data class ArtistDetails(
    val name: String,
    val provider: ProviderType,
    val picture: String? = null,
    val about: String? = null,
    val followers: Long? = null,
    /** Their page on the service, to open in a browser; null where there is none to link to. */
    val pageUrl: String? = null,
    /** A wide picture across the top of their page, where the service has one (YouTube Music). */
    val banner: String? = null,
    /** How many follow them as the service says it -- "7.22M" -- where it gives no number. */
    val followersText: String? = null,
    /** How many of the page's first songs are their most played: listed as Popular, above the rest. */
    val popular: Int = 0,
    /**
     * The rest of their page, row by row, as the service has it: Albums, Singles & EPs, Playlists, Featured on.
     * Each row's cards open as playlists do.
     */
    val sections: List<HomeSection> = emptyList(),
    /** Who they are to follow, and what the account on their service says of it; null where there is nobody to follow. */
    val follow: KnownFollow? = null,
) {
    /** "7.22M followers", "783K followers", or null. */
    val followersLine: String? get() = followers?.let { t("{0} followers", compactFollowers(it)) } ?: followersText?.let { t("{0} followers", it) }
}

/** 950, 12K, 1.2M: followers as a page says them. */
fun compactFollowers(count: Long): String = when {
    count >= 1_000_000 -> String.format(java.util.Locale.ROOT, "%.1fM", count / 1_000_000.0).replace(".0M", "M")
    count >= 10_000 -> "${count / 1_000}K"
    count >= 1_000 -> String.format(java.util.Locale.ROOT, "%.1fK", count / 1_000.0).replace(".0K", "K")
    else -> count.toString()
}

data class LibraryState(
    val localPlaylists: List<LocalPlaylist> = emptyList(),
    val openLocalPlaylist: LocalPlaylist? = null,
    /** Short confirmation shown after a copy, import or edit. */
    val notice: String? = null,
    /**
     * Whether [notice] says that something did not happen -- a service turning an edit down -- rather than
     * that it did, so it is not shown with a tick beside it.
     */
    val noticeIsProblem: Boolean = false,
    val playlists: List<Playlist> = emptyList(),
    val loading: Boolean = false,
    val errorMessage: String? = null,
    /** SoundCloud can only locate a listener's own playlists by profile name, and cookies do not reveal it. */
    val needsSoundCloudUsername: Boolean = false,
    val openPlaylist: Playlist? = null,
    /** The artist [openPlaylist] is the page of, when it is one: see [AppState.openArtist]. */
    val openArtist: ArtistDetails? = null,
    val openPlaylistLoading: Boolean = false,
    val openPlaylistError: String? = null,
    /** True while artwork and durations are still being resolved slice by slice. */
    val openPlaylistEnriching: Boolean = false,
    val loaded: Boolean = false,
    /** When the listing was last fetched, so a stale library can refresh itself. */
    val loadedAtMillis: Long = 0,
) {
    /** Every liked song, once there is one: see [app.noctorium.playlists.LIKES_ID]. */
    val likes: LocalPlaylist? get() = localPlaylists.firstOrNull { it.isLikes }

    /** The playlists made in Noctorium, [likes] not among them. */
    val madeHere: List<LocalPlaylist> get() = localPlaylists.filterNot { it.isLikes }

    /** The playlists in the Library's order: pinned first, then the latest played, then the rest as they came. */
    fun ordered(preferences: NoctoriumPreferences): LibraryState {
        val pinned = preferences.pinnedPlaylists
        val played = preferences.playlistPlayedAt
        return copy(
            // Likes before everything, pinned or not.
            localPlaylists = localPlaylists.libraryOrder(pinned, played) { it.libraryKey }.sortedByDescending { it.isLikes }.map { it.shown() },
            playlists = playlists.libraryOrder(pinned, played) { it.libraryKey },
        )
    }
}

/** How many playlists' play times are kept: enough for any Library, and the settings file stays small. */
private const val PLAYED_KEPT = 200

/** How the Library's order, its pins and its play times know a playlist made in Noctorium. */
val LocalPlaylist.libraryKey: String get() = "local:$id"

/** How the Library's order, its pins and its play times know a service's playlist. */
val Playlist.libraryKey: String get() = playlistKey

/** Pinned first, in the order pinned; then by when last played, the latest first; the rest keep their order. */
fun <T> List<T>.libraryOrder(pinned: List<String>, played: Map<String, Long>, key: (T) -> String): List<T> =
    sortedWith(
        compareBy<T> { pinned.indexOf(key(it)).let { at -> if (at < 0) Int.MAX_VALUE else at } }
            .thenByDescending { played[key(it)] ?: 0L },
    )

/**
 * Drops everything belonging to one account: its playlists, and the open playlist if it came from there.
 * Playlists made inside Noctorium are untouched, as are the other account's. `loaded` stays as it was so the next
 * visit to the library does not quietly fetch the disconnected account again.
 */
internal fun LibraryState.withoutProvider(slot: ProviderType): LibraryState {
    val affected = when (slot) {
        // YouTube Music and plain YouTube are one account.
        ProviderType.YOUTUBE_MUSIC, ProviderType.YOUTUBE_VIDEO ->
            setOf(ProviderType.YOUTUBE_MUSIC, ProviderType.YOUTUBE_VIDEO)
        else -> setOf(slot)
    }
    val openWasAffected = openPlaylist?.provider in affected
    return copy(
        playlists = playlists.filterNot { it.provider in affected },
        openPlaylist = openPlaylist?.takeUnless { it.provider in affected },
        openPlaylistLoading = if (openWasAffected) false else openPlaylistLoading,
        openPlaylistEnriching = if (openWasAffected) false else openPlaylistEnriching,
        openPlaylistError = if (openWasAffected) null else openPlaylistError,
    )
}

/**
 * Applies a freshly fetched listing, carrying the update through to the playlist currently on screen.
 *
 * The open playlist is a separate copy, so replacing only the list left the detail view showing whatever it
 * was opened with — a playlist made public still read as private until it was closed and opened again. Tracks
 * already loaded are kept, since the listing does not carry them, and so is what only a playlist's own page
 * says; see [keepingPageDetails].
 */
internal fun LibraryState.withRefreshedPlaylists(fresh: List<Playlist>): LibraryState {
    // The open playlist is the latest word on itself, and may have been opened from Home rather than the list.
    val earlier = playlists.associateBy { it.playlistKey } + listOfNotNull(openPlaylist).associateBy { it.playlistKey }
    return copy(
        playlists = fresh.map { it.keepingPageDetails(earlier[it.playlistKey]) },
        openPlaylist = openPlaylist?.let { open ->
            fresh.firstOrNull { it.playlistKey == open.playlistKey }
                ?.keepingPageDetails(open)
                ?.copy(tracks = open.tracks)
                ?: open
        },
    )
}

/**
 * This listing's copy of a playlist, with what the playlist's own page said about it where the listing says
 * nothing.
 *
 * YouTube's library listing names a playlist and no more; whose it is, who can see it and its description are
 * only on the page that lists its songs. Every change made from here reloads the listing afterwards, so
 * without this a playlist just made unlisted lost its badge and its edit controls a second later, when the
 * listing that cannot say either arrived. Where the listing does say -- SoundCloud's always says whether a
 * playlist is public -- the listing wins.
 */
internal fun Playlist.keepingPageDetails(earlier: Playlist?): Playlist {
    if (earlier == null) return this
    val kept = copy(
        description = description ?: earlier.description,
        ownedByListener = ownedByListener ?: earlier.ownedByListener,
    )
    // Who can see it is one answer in two fields, so it is kept whole, and only where the listing gave neither.
    return if (visibility == null && isPublic == null && earlier.visibility != null) {
        kept.copy(visibility = earlier.visibility, isPublic = earlier.isPublic)
    } else {
        kept
    }
}

/**
 * What a YouTube playlist's page said about it, on the open playlist and on its entry in the list alike, so
 * the library and the page agree and "Add to playlist" stops offering one that is somebody else's.
 */
internal fun LibraryState.withPlaylistDetails(key: String, details: YouTubePlaylistDetails): LibraryState {
    fun told(playlist: Playlist) = if (playlist.playlistKey == key) playlist.withPageDetails(details) else playlist
    return copy(playlists = playlists.map(::told), openPlaylist = openPlaylist?.let(::told))
}

internal fun Playlist.withPageDetails(details: YouTubePlaylistDetails): Playlist {
    val told = copy(
        ownedByListener = details.owned,
        title = details.title?.takeIf(String::isNotBlank) ?: title,
        description = details.description ?: description,
    )
    return details.visibility?.let(told::withVisibility) ?: told
}

/** Replaces listed tracks with their resolved counterparts, matched on the page each one came from. */
internal fun mergeResolvedTracks(current: List<Track>, resolved: List<Track>): List<Track> {
    if (resolved.isEmpty()) return current
    val bySource = resolved.associateBy { it.sourceUrl }
    return current.map { track -> bySource[track.sourceUrl] ?: track }
}

data class LikeState(
    /** Provider-scoped ids known to be liked on the account. */
    val likedKeys: Set<String> = emptySet(),
    val busyKeys: Set<String> = emptySet(),
    val soundCloudReady: Boolean = false,
    val youTubeReady: Boolean = false,
    /** A Spotify sign-in is stored: hearts on Spotify songs save them to, and take them out of, Liked Songs. */
    val spotifyReady: Boolean = false,

    /** Channels the signed-in Google account owns, for choosing which one Noctorium acts as. */
    val youTubeChannels: List<YouTubeChannel> = emptyList(),
    val message: String? = null,
    /** What is in Likes, by [likesKey]: liked on a service, or with the heart alone where there is nothing to like it on. */
    val inLikes: Set<String> = emptySet(),
) {
    fun isLiked(track: Track): Boolean = likeKey(track) in likedKeys || likesKey(track) in inLikes
    fun isBusy(track: Track): Boolean = likeKey(track) in busyKeys

    /** Every song there is a lasting address for: a file is this device's alone, and a station is not a song. */
    fun supports(track: Track): Boolean = track.provider != ProviderType.LOCAL && track.provider != ProviderType.RADIO

    /** Whether the heart also likes the song on its own service, and not only in Noctorium. */
    fun onService(track: Track): Boolean = when (track.provider) {
        ProviderType.SOUNDCLOUD -> soundCloudReady
        ProviderType.YOUTUBE_MUSIC, ProviderType.YOUTUBE_VIDEO -> youTubeReady
        // Not a song from Spotify's data download that came without its Spotify address: it has none to save.
        ProviderType.SPOTIFY -> spotifyReady && SpotifyDataExport.isSpotifyId(track.id)
        ProviderType.BANDCAMP, ProviderType.APPLE_MUSIC, ProviderType.DEEZER, ProviderType.TIDAL,
        ProviderType.LOCAL, ProviderType.RADIO -> false
    }
}

/**
 * Identity a like is recorded against. YouTube Music and plain YouTube share one video id, so a track liked on
 * either surface reads as liked on both.
 */
internal fun likeKey(track: Track): String = when (track.provider) {
    ProviderType.YOUTUBE_MUSIC, ProviderType.YOUTUBE_VIDEO -> "yt:${track.id}"
    ProviderType.SOUNDCLOUD -> "sc:${track.id}"
    // Its own key: a Spotify song and the recording it is matched to are liked in different places.
    ProviderType.SPOTIFY -> "spotify:${track.id}"
    ProviderType.BANDCAMP -> "bc:${track.id}"

    ProviderType.APPLE_MUSIC -> "am:${track.id}"
    ProviderType.DEEZER -> "dz:${track.id}"
    ProviderType.TIDAL -> "td:${track.id}"
    ProviderType.LOCAL -> "local:${track.id}"
    ProviderType.RADIO -> "radio:${track.id}"
}

/**
 * The hearts after reading one service's likes: what the service listed, except where this device has just
 * changed something the listing does not show yet.
 *
 * Both halves were learnt the hard way. SoundCloud's listing can trail a like by a minute or more, and taking
 * its word straight after liking took the new heart away again -- it reappeared only once the app was opened
 * afresh. And a listing cut short by a page that failed used to stand for the whole account, so every like on
 * the pages never read lost its heart. [recent] is key to liked for the writes still within their grace;
 * [complete] says whether [listed] is the whole of the account, and a part only ever adds.
 */
internal fun mergeLikes(
    current: Set<String>,
    prefix: String,
    listed: Set<String>,
    complete: Boolean,
    recent: Map<String, Boolean>,
): Set<String> {
    val others = current.filterNotTo(LinkedHashSet()) { it.startsWith(prefix) }
    val mine = LinkedHashSet<String>()
    if (!complete) current.filterTo(mine) { it.startsWith(prefix) }
    mine += listed
    recent.forEach { (key, liked) ->
        if (key.startsWith(prefix)) { if (liked) mine += key else mine -= key }
    }
    return others + mine
}


/**
 * The radio playing: its [name] ("Chill radio"), null when the queue is not one; [starting] while its songs are
 * looked for; and [problem] when none came back.
 */
data class RadioState(val name: String? = null, val starting: Boolean = false, val problem: String? = null)

data class AppUiState(
    val destination: Destination = Destination.HOME,
    val recentTracks: List<Track> = emptyList(),
    /** What the listener pinned to the top of Home, in their order. Shown before everything suggested. */
    val pinnedTracks: List<Track> = emptyList(),
    /** The listener's corrections to titles and artists, by queue key. Already applied to every list here. */
    val trackEdits: Map<String, TrackEdit> = emptyMap(),
    val providerFilter: ProviderFilter = ProviderFilter.ALL,
    val homeSections: List<HomeSection> = emptyList(),
    val homeLoading: Boolean = true,
    /** What was typed into the search box, bang and all. */
    val searchQuery: String = "",
    val searchMode: SearchMode = SearchMode.HYBRID,
    /**
     * The bang in what was typed -- "!sc" -- which sends this search to its service whatever [searchMode] says,
     * for a search box to show beside the words. Null when there is none. See [SearchBangs].
     */
    val searchBang: SearchBang? = null,
    val searchResults: SearchResults = SearchResults(),
    val searchLoading: Boolean = false,
    val errorMessage: String? = null,
    /** Songs or radio stations. See [SearchKind]. */
    val searchKind: SearchKind = SearchKind.MUSIC,
    /** The country radio stations are looked for in, as an ISO code; null for the whole world. */
    val radioCountry: String? = null,
    /** Every country with stations, for the country picker; empty until Radio is first chosen. */
    val radioCountries: List<app.noctorium.radio.RadioCountry> = emptyList(),
    /** What the radio search found: stations, as tracks of [ProviderType.RADIO], most listened-to first. */
    val radioStations: List<Track> = emptyList(),
) {
    /** Where the search shown is from: the bang's service when there is one, the search page's choice otherwise. */
    val activeSearchMode: SearchMode get() = searchBang?.mode ?: searchMode
}

/**
 * Everything Noctorium does, above the line where the platforms differ.
 *
 * It lives in `core` and is the same object on a desktop and on a phone: the queue, the library, likes,
 * playlists, downloads, settings, scrobbling, the Noctorium account and the Spotify matching are one
 * implementation, not two that drift. What changes between them arrives through this constructor.
 *
 * Nothing here has a platform default any more. That is deliberate and slightly inconvenient: a default
 * would silently be wrong on one of the two, and being made to say which backend, which secret store and
 * which bridge is being used is a small price for never wondering.
 */
class AppState(
    private val ytDlp: MusicBackend,
    private val credentials: SecretStore,
    /** Opening a page, the clipboard, showing a saved file — the few things only the platform can do. */
    private val system: SystemBridge,
    private val downloads: DownloadManager = DownloadManager(ytDlp),
    playbackEngine: PlaybackEngine,
    /** The choice between the standard player and Noctorium's own, when the app offers it; see [ChosenPlaybackEngine]. */
    private val chosenPlayer: ChosenPlaybackEngine? = playbackEngine as? ChosenPlaybackEngine,
    /** Left null so the real set can be built below, where a provider can be handed one of these methods. */
    private val injectedProviders: List<MusicProvider>? = null,
    private val lyricsRepository: LyricsRepository = LyricsRepository(),
    private val settingsRepository: SettingsRepository = SettingsRepository(),
    /**
     * Checking a saved session by using it. Where a platform cannot, [UncheckedSession] says so rather
     * than reporting a working account as broken.
     */
    private val accountProbe: SessionProbe = UncheckedSession,
    private val playlistRepository: LocalPlaylistRepository = LocalPlaylistRepository(),
    private val recentRepository: RecentTracksRepository = RecentTracksRepository(),
    /** What the artists followed had at the last look, kept on this device. See [NewReleases]. */
    private val releaseBooks: ReleaseBookRepository = ReleaseBookRepository(),
    private val pinnedRepository: PinnedTracksRepository = PinnedTracksRepository(),
    /** What has been played here, kept on this device and nowhere else. See [PlayHistory]. */
    private val playHistory: PlayHistory = PlayHistory(),
    /** The queue between launches. See [QueueStore]. */
    private val queueStore: app.noctorium.playback.QueueStore = app.noctorium.playback.QueueStore(),
    /** The hearts between launches. See [LikesStore]. */
    private val likesStore: LikesStore = LikesStore(),
    private val soundCloudRelated: app.noctorium.social.SoundCloudRelatedClient = app.noctorium.social.SoundCloudRelatedClient(),
    private val editsRepository: TrackEditsRepository = TrackEditsRepository(),
    /** Where the parts of a YouTube video that are not the music are looked up. */
    private val sponsorBlock: SponsorBlockClient = SponsorBlockClient(),
    private val likeClient: SoundCloudLikeClient = SoundCloudLikeClient(),
    // Declared after the store it reads from: a default may only refer to a parameter before it.
    private val scrobbleManager: ScrobbleManager = ScrobbleManager(credentials),
    /** Discord needs its desktop app on the same machine, so a phone passes [NoPresenceReporter]. */
    private val discordPresence: PresenceReporter = NoPresenceReporter(),
    private val soundCloudAccount: SoundCloudAccountClient = SoundCloudAccountClient(),
    private val soundCloudClientIds: SoundCloudClientIdProvider = SoundCloudClientIdProvider(),
    private val soundCloudRefresh: SoundCloudTokenRefresh = SoundCloudTokenRefresh(),
    private val playlistClient: SoundCloudPlaylistClient = SoundCloudPlaylistClient(),
    private val youTubeMusic: YouTubeMusicClient = YouTubeMusicClient(),
    private val innertubeKeys: InnertubeKeyProvider = InnertubeKeyProvider(),
    private val accountClient: NoctoriumAccountClient = NoctoriumAccountClient(),
    /** Where Listen Together's rooms are. */
    listenUrl: String = defaultListenUrl(),
    private val spotifyClient: SpotifyClient = SpotifyClient(),
    /** Spotify's public playlist and album pages, read with nobody signed in. See [SpotifyPublicPages]. */
    private val spotifyPublicPages: SpotifyPublicPages = SpotifyPublicPages(),
    /** The last good copy of each public Spotify playlist the library follows. See [SpotifyPublicCopies]. */
    private val spotifyPublicCopies: SpotifyPublicCopies = SpotifyPublicCopies(),
    /**
     * How a stored Spotify sign-in is renewed: Spotify's own token endpoint unless something else is given, which
     * only a test does, so that a sign-in can be stood in for without reaching Spotify.
     */
    private val spotifyRefresh: (suspend (clientId: String, refreshToken: String) -> SpotifyAuth.Result)? = null,
    /** Which recording each Spotify, Apple Music, Deezer or Tidal song was matched to. See [ReferenceMatchStore]. */
    private val referenceMatches: ReferenceMatchStore = ReferenceMatchStore(),
    private val deezerClient: app.noctorium.deezer.DeezerClient = app.noctorium.deezer.DeezerClient(),
    private val tidalClient: TidalClient = TidalClient(),
    /** Radio stations from every country. See [app.noctorium.radio.RadioBrowser]. */
    private val radioBrowser: app.noctorium.radio.RadioBrowser = app.noctorium.radio.RadioBrowser(),
    /** Apple Music's catalogue and library; null for the one reading with the web player's token, or the listener's own. */
    appleMusicClient: AppleMusicClient? = null,
    /** What this device calls itself on the network, when the listener has not renamed it. */
    private val deviceName: () -> String = { "Noctorium" },
    private val deviceKind: DeviceKind = DeviceKind.DESKTOP,
    /** Android has to hold a lock to hear broadcast traffic at all; a desktop does not. */
    private val networkPresence: NetworkPresence = NetworkPresence.None,
    /** What this platform can do about a new version, which on some of them is nothing. */
    private val updateInstaller: UpdateInstaller = UpdateInstaller.none(),
    /**
     * Whether the quiet checks -- at launch, and every six hours after -- are this class's to make. The terminal player says no: it is
     * started many times a day, for a single search as often as for an evening of music, and every start
     * asking GitHub would soon use up the sixty questions an hour GitHub answers without an account. It
     * decides for itself when a check is due, and makes it.
     */
    private val checkForUpdatesAtLaunch: Boolean = true,
    private val updateChecker: UpdateChecker = UpdateChecker(updateInstaller.currentVersion, updateInstaller.channel, updateInstaller.wrongBuild),
    private val updateClock: UpdateClock = UpdateClock(),
    /**
     * Whether launching reads Home, the likes and the like from every signed-in service.
     *
     * A program that is opened to be used says yes. The terminal player's one-shot commands -- a search, a
     * status line, a setting -- say no: each of them starts all of this anew, and a dozen of them in a row
     * should not be a dozen readings of every library.
     */
    private val refreshAtLaunch: Boolean = true,
    /**
     * Keeps this program's own service sessions apart from another Noctorium program's on the same computer.
     *
     * The desktop app and the terminal player can share one credential store -- the keychain on a Mac, the
     * keyring on Linux. The terminal player passes `cli`.
     */
    private val sessionNamespace: String = "",
    /**
     * The phone's way into a folder its own file picker chose, for keeping Noctorium playlists there: the folder's
     * address in, a [app.noctorium.playlists.PlaylistCloud] out. Null where there is no such picker, as on a computer,
     * which reaches a folder by its path.
     */
    private val phonePlaylistFolder: ((String) -> app.noctorium.playlists.PlaylistCloud)? = null,
) : AutoCloseable {
    /**
     * Spotify's tokens, read from and written to where the rest of Noctorium keeps such things.
     *
     * The client id is an identifier and lives in the settings file; the refresh token is a credential and
     * lives encrypted beside the others. Which is which matters: putting the refresh token in the settings
     * file would leave a working key to somebody's Spotify account in plain text.
     */
    private val spotifyAccess = SpotifyAccess(
        refresh = spotifyRefresh ?: SpotifyAuth(openBrowser = ::browseSecureUrl)::refresh,
        clientId = { SpotifyApplication.clientId(mutableSettings.value.preferences.spotifyClientId) },
        readRefreshToken = { runCatching { credentials.get(SPOTIFY_REFRESH_TOKEN) }.getOrNull() },
        writeRefreshToken = { token -> runCatching { credentials.put(SPOTIFY_REFRESH_TOKEN, token) } },
        clearRefreshToken = { runCatching { credentials.remove(SPOTIFY_REFRESH_TOKEN) } },
    )

    /**
     * Bandcamp, kept by name as well as in the list below: its streams are read here rather than by the
     * backend, and a pasted Bandcamp address is opened through it.
     */
    private val bandcamp = BandcampMusicProvider(
        fanName = { mutableSettings.value.preferences.bandcampUsername },
        homeGenres = { mutableSettings.value.preferences.bandcampGenres },
    )

    /** The VK session an older Noctorium kept, before VK Music was dropped: forgotten at launch. */
    private val vkCookiesKey = if (sessionNamespace.isBlank()) VK_COOKIES else "$VK_COOKIES.$sessionNamespace"

    /**
     * Deezer, kept by name as well as in the list below: a profile given in Settings is checked through it, and a
     * pasted Deezer link is opened through it.
     */
    private val deezer = DeezerMusicProvider(
        client = deezerClient,
        profileId = { mutableSettings.value.preferences.deezerProfileId.toLongOrNull() },
    )

    /**
     * Tidal's tokens, and the Tidal app they come through. The app's client id and secret are kept in the credential
     * store as Last.fm's own keys are, and so is the refresh token: the settings file holds only whose account it is.
     */
    private val tidalAccess = TidalAccess(
        refresh = TidalAuth(openBrowser = ::browseSecureUrl)::refresh,
        clientCredentials = TidalAuth(openBrowser = ::browseSecureUrl)::clientCredentials,
        readApp = {
            credentials.get(TIDAL_CLIENT_ID)?.takeIf(String::isNotBlank)?.let { id ->
                TidalApp(id, credentials.get(TIDAL_CLIENT_SECRET).orEmpty())
            }
        },
        readRefreshToken = { runCatching { credentials.get(TIDAL_REFRESH_TOKEN) }.getOrNull() },
        writeRefreshToken = { token -> runCatching { credentials.put(TIDAL_REFRESH_TOKEN, token) } },
        clearRefreshToken = { runCatching { credentials.remove(TIDAL_REFRESH_TOKEN) } },
    )

    private val tidal = TidalMusicProvider(
        client = tidalClient,
        access = tidalAccess,
        userId = { mutableSettings.value.preferences.tidalUserId },
        country = { mutableSettings.value.preferences.tidalCountry.ifBlank { deviceCountry() ?: "US" } },
    )

    /**
     * Apple Music's two tokens, held here once read from the credential store, since every request carries them and
     * reading that store runs PowerShell on Windows. The developer token is the listener's own MusicKit token, or
     * null for the web player's; the listener's token is from Apple's sign-in page, or null for nobody signed in.
     */
    @Volatile private var appleMusicOwnDeveloperToken: String? = null
    @Volatile private var appleMusicToken: Pair<Boolean, String?> = false to null

    private val appleMusicClient: AppleMusicClient =
        appleMusicClient ?: AppleMusicClient(AppleMusicDeveloperToken(own = { appleMusicOwnDeveloperToken }))

    private val appleMusic = AppleMusicProvider(
        client = this.appleMusicClient,
        userToken = { appleMusicUserToken() },
        storefront = { appleMusicStorefront() },
    )

    /** The addresses of the services read here, for the backend to hand to the player. See [ServiceStreams]. */
    private val serviceStreams = ServiceStreams { sourceUrl ->
        bandcamp.streamFor(sourceUrl)?.let(::ServiceStream)

            ?: soundCloudThroughItsApi(sourceUrl)
    }

    /**
     * SoundCloud tracks whose audio the backend's extractor could not get but SoundCloud's own API can: asked for
     * through the API each time, since its addresses last minutes. See [playableElsewhereIfRefused].
     */
    private val soundCloudByApi: MutableSet<String> = ConcurrentHashMap.newKeySet()

    // Every SoundCloud song, not only the ones the extractor failed on: two API calls take about a quarter of a
    // second where yt-dlp takes about three. A song the API will not give (locked, Go+) still goes to the extractor.
    private suspend fun soundCloudThroughItsApi(sourceUrl: String): ServiceStream? {
        if (sourceUrl !in soundCloudByApi && !sourceUrl.contains("soundcloud.com/")) return null
        val address = soundCloudAccount.streamAddress(sourceUrl, soundCloudToken().orEmpty(), soundCloudClientIds.clientId())
            ?: return null
        return ServiceStream(address, isHls = ".m3u8" in address)
    }

    /**
     * The song each matched recording stands for -- a Spotify, Apple Music, Deezer or Tidal song -- by the
     * recording's queue key.
     *
     * A matched song becomes the recording it was matched to -- see [ReferenceMatch.resolved] -- so nothing in it
     * says where it came from any more. Autoplay needs to know, to carry on from that service rather than from
     * YouTube. Declared up here because the watchers started in init can reach for it at once.
     */
    private val referenceOrigins = ConcurrentHashMap<String, Track>()

    /** Where in its song the queue was left last time, to pick up from when that song is next played. */
    @Volatile private var pendingResume: Pair<String, Long>? = null

    /**
     * The song whose next start is from the top whatever the player last said about it: one that played to its
     * end, or one stopped with the Stop button while there was no player to send back to the start. Let go of
     * as soon as anything plays. Declared up here, like the rest the watchers started in init reach for.
     */
    @Volatile private var fromTheTop: String? = null

    /** Stop after this song. See [stopAfterCurrent]. */
    private val mutableStopAfterCurrent = MutableStateFlow(false)

    /** Asked to look for autoplay's songs again, even though nothing about the queue changed. */
    private val suggestionsAsked = MutableStateFlow(0)

    /**
     * One settings save at a time, each writing the settings as they are when its turn comes.
     *
     * Two changes a moment apart used to start two saves of the same file at once. One could fail outright
     * -- both wrote the same temporary file and only one could move it into place -- and, worse, an older
     * snapshot could land after a newer one and quietly undo the second change at the next launch.
     */
    private val settingsSaving = kotlinx.coroutines.sync.Mutex()

    /*
     * The playlist file is written one write at a time, each of the list as it stands by then, and [close] writes
     * it once more if a change has not reached it yet. Before, every change launched a writer of its own copy:
     * two in quick succession -- a playlist made, then deleted -- were written at once in either order, and the
     * file kept whichever finished last; and a change made just before quitting went with the scope.
     */
    private val playlistWrites = Any()

    /** Held while the playlists and [playlistVersion] change together, so a sync never replaces a change it has not seen. */
    private val playlistEdits = Any()
    private val playlistVersion = java.util.concurrent.atomic.AtomicLong()
    @Volatile private var playlistsWritten = 0L

    /**
     * The public Spotify playlists followed without a sign-in: which ones, as the settings keep them, read from their
     * public pages, with the last good copy of each kept for when a read fails. See [addSpotifyPublicPlaylist].
     */
    private val spotifyPublic = SpotifyPublicLibrary(
        pages = spotifyPublicPages,
        copies = spotifyPublicCopies,
        followed = { mutableSettings.value.preferences.spotifyPublicPlaylists },
    )

    /**
     * Spotify, kept by name as well as in the list below: a pasted Spotify link is opened through it, and it says
     * when a playlist's songs came from the public page rather than through a sign-in.
     */
    private val spotify = SpotifyMusicProvider(spotifyClient, spotifyAccess, spotifyPublic)

    // Declared before the init block below, which reaches for it while opening the home screen.
    private val providers: List<MusicProvider> = injectedProviders ?: listOf(
        BackendMusicProvider(
            ProviderType.YOUTUBE_MUSIC,
            ytDlp,
            ::youTubeSongSearch,
            ::youTubePlaylistTracks,
            ::youTubeHomeRows,
        ),
        BackendMusicProvider(ProviderType.YOUTUBE_VIDEO, ytDlp),
        BackendMusicProvider(
            ProviderType.SOUNDCLOUD,
            ytDlp,
            playlistTracks = ::soundCloudPlaylistTracks,
        ),
        spotify,
        bandcamp,
        deezer,
        tidal,
        appleMusic,
    )
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    // Here, before anything that asks for the sign-in: which server it is for is read first.
    private val mutableServer = MutableStateFlow(ServerChoice())

    /** The Noctorium server this app signs in to, and the one being looked at instead. */
    val server: StateFlow<ServerChoice> = mutableServer.asStateFlow()
    private var serverRead = false
    private var serverJob: kotlinx.coroutines.Job? = null

    /**
     * The account's own Spotify app as a player, for Spotify songs when the listener chose to hear those on
     * Spotify. See [SpotifyConnectEngine].
     */
    private val spotifyPlayer = SpotifyConnectEngine(
        client = spotifyClient,
        accessToken = { spotifyAccessToken() },
        preferredDevice = { mutableSettings.value.preferences.spotifyDevice },
        scope = scope,
        followAfterEnd = { next -> followSpotify(next) },
    )

    /**
     * The player everything here talks to: this device's own, with Spotify's app taking the Spotify songs
     * that are to be played on Spotify.
     *
     * Named apart from the constructor's `playbackEngine` on purpose. Inside an initializer Kotlin reads that
     * name as the parameter rather than a property, so a property sharing it would be bypassed by exactly
     * the code written in initializers -- the playback state, the sleep timer, Connect's controls.
     */
    private val player: PlaybackEngine = RoutingPlaybackEngine(
        local = playbackEngine,
        elsewhere = spotifyPlayer,
        playsElsewhere = ::playsOnSpotify,
        scope = scope,
    )

    /**
     * Held while the SoundCloud token is read or renewed.
     *
     * Renewing spends the refresh token and SoundCloud issues a replacement, so two renewals at once would
     * leave one of them holding something already invalidated -- and a screen opening fires several reads
     * at once by design. Declared up here because the launch below reaches for it before the rest of this
     * class has finished being built.
     */
    private val soundCloudTokenLock = Mutex()

    /** Set once SoundCloud has refused to renew, so nothing keeps trying the token it refused. */
    @Volatile
    private var soundCloudSessionEnded = false
    private val storedPreferences = settingsRepository.load()

    /**
     * The lists Home and Search are built from, as the services gave them.
     *
     * What the interface sees is these with the listener's edits laid over them. Keeping the originals
     * is what lets an edit be taken back: with only the edited copies, clearing a title would have nothing
     * to fall back to but the edited title itself.
     */
    private var rawRecent: List<Track> = recentRepository.load()
    private var rawPinned: List<Track> = pinnedRepository.load()
    private var rawHomeSections: List<HomeSection> = emptyList()
    private var rawSearchTracks: List<Track> = emptyList()

    private val mutableUi = MutableStateFlow(
        editsRepository.load().let { edits ->
            AppUiState(
                destination = storedPreferences.startPage.destination(),
                recentTracks = rawRecent.edited(edits),
                pinnedTracks = rawPinned.edited(edits),
                trackEdits = edits,
                searchMode = SearchMode.entries.firstOrNull { it.name == storedPreferences.searchMode } ?: SearchMode.HYBRID,
            )
        },
    )
    val ui: StateFlow<AppUiState> = mutableUi.asStateFlow()
    val queue = QueueManager()
    val playback: StateFlow<PlaybackState> = player.state

    /**
     * What the sound is doing now, for a visualiser: a spectrum, the channels' levels, or null -- see
     * [PlaybackEngine.analysis]. The player measures only while something collects this, so a screen collects
     * it only while its visualiser is showing, and draws [VisualiserStyle.shownWith] what a frame holds.
     */
    val audioAnalysis: StateFlow<app.noctorium.playback.AudioAnalysis?> = player.analysis

    /** The most the player playing now can tell about the sound; a frame of [audioAnalysis] says what it holds. */
    val audioAnalysisKind: app.noctorium.playback.AudioAnalysisKind get() = player.analysisKind

    /**
     * The sleep timer, one for both players.
     *
     * It lived inside the phone's engine, which left the desktop without one and put how long it ran
     * for in Settings. It is about the listener rather than the loudspeaker, so it lives with the rest
     * of what the listener asked for and pauses whichever engine is playing when it goes off.
     */
    private val sleeper = SleepTimer(scope) { player.pause() }
    val sleepTimer: StateFlow<SleepTimerState?> = sleeper.state
    val sleepTimerRemainingMs: StateFlow<Long?> = sleeper.remainingMs
    private val mutableLyrics = MutableStateFlow(LyricsUiState())
    val lyrics: StateFlow<LyricsUiState> = mutableLyrics.asStateFlow()
    private val mutableSettings = MutableStateFlow(SettingsState(storedPreferences))
    val settings: StateFlow<SettingsState> = mutableSettings.asStateFlow()
    private val mutableLibrary = MutableStateFlow(LibraryState(localPlaylists = playlistRepository.load()))

    /** Keeps Noctorium playlists in step with the listener's storage. See [app.noctorium.playlists.PlaylistSyncController]. */
    private val playlistSync = app.noctorium.playlists.PlaylistSyncController(
        scope = scope,
        credentials = credentials,
        openBrowser = system::openUrl,
        // The name the listener gave this device for Connect, else what the platform calls it -- "Xiaomi 22101316G" on a
        // phone -- and only then the machine's own host name.
        device = {
            mutableSettings.value.preferences.connect.deviceName.ifBlank {
                deviceName().takeUnless { it.isBlank() || it == "Noctorium" } ?: thisDeviceName()
            }
        },
        current = { mutableLibrary.value.localPlaylists },
        version = { playlistVersion.get() },
        apply = ::playlistsFromSync,
        phoneFolder = phonePlaylistFolder,
        account = { withContext(Dispatchers.IO) { storedNoctoriumToken() }?.let(accountClient::playlistCloud) },
    )
    val library: StateFlow<LibraryState> = mutableLibrary.asStateFlow()
    // The hearts as last known, so a liked song shows its heart before the services have answered.
    private val mutableLikes = MutableStateFlow(LikeState(likedKeys = likesStore.load(), inLikes = likesIn(mutableLibrary.value.localPlaylists)))
    val likes: StateFlow<LikeState> = mutableLikes.asStateFlow()
    private val mutableAccount = MutableStateFlow(NoctoriumAccountState())
    val account: StateFlow<NoctoriumAccountState> = mutableAccount.asStateFlow()

    /**
     * This player, as another of the listener's devices is allowed to see and drive it.
     *
     * Everything Connect can do goes through here and nowhere else, which is what keeps a network
     * protocol from reaching into the player: a command that arrives over the wire ends up calling the
     * same methods a button does.
     */
    private val connectHost = object : ConnectHost {
        override fun snapshot(): PlaybackSnapshot {
            val now = playback.value
            val queued = queue.state.value
            return PlaybackSnapshot(
                playing = now.isPlaying,
                track = now.track?.toWire(),
                positionMs = positionNow(),
                durationMs = now.durationMs,
                volume = now.volume,
                queueSize = queued.tracks.size,
                queueIndex = queued.currentIndex,
                shuffle = queued.shuffleEnabled,
                repeat = queued.repeatMode.name,
            )
        }

        override fun queue(): QueueSnapshot =
            this@AppState.queue.state.value.let { QueueSnapshot(it.tracks, it.currentIndex) }

        override suspend fun takeOver(tracks: List<Track>, index: Int, positionMs: Long) {
            if (tracks.isEmpty()) return
            // Handed the music from another device: this one is no longer the room's.
            leaveRoom()
            val start = index.coerceIn(0, tracks.lastIndex)
            val track = tracks[start]
            queue.playQueue(
                tracks,
                start,
                PlaybackContext(track.provider, PlaybackOrigin.QUEUE, seedTrackId = track.id),
            )
            playEnriched(track)
            if (positionMs > 1_000) seekAfterHandover(positionMs)
        }

        override suspend fun resume() = if (!inRoom()) player.resume() else if (!playback.value.isPlaying) togglePlayback() else Unit
        override suspend fun pause() = if (!inRoom()) player.pause() else if (playback.value.isPlaying) togglePlayback() else Unit
        override suspend fun next() {
            if (inRoom()) return this@AppState.next()
            if (spotifyContinues()) spotifyPlayer.skipToSpotifysNext() else queue.next()?.let { playEnriched(it) }
        }
        override suspend fun previous() {
            if (inRoom()) return this@AppState.previous()
            if (restartsRatherThanGoesBack()) player.seekTo(0) else queue.previous()?.let { playEnriched(it) }
        }
        override suspend fun seekTo(positionMs: Long) = if (inRoom()) this@AppState.seekTo(positionMs) else player.seekTo(positionMs)
        override suspend fun setVolume(value: Float) = player.setVolume(value)
        override suspend fun setShuffle(enabled: Boolean) {
            if (!notInRoom()) return
            queue.setShuffle(enabled)
        }
        override suspend fun setRepeat(mode: String) {
            if (!notInRoom()) return
            queue.setRepeat(runCatching { RepeatMode.valueOf(mode) }.getOrDefault(RepeatMode.OFF))
        }
        override suspend fun jumpTo(index: Int) {
            if (inRoom()) return jumpToQueueItem(index)
            this@AppState.queue.jumpTo(index)?.let { playEnriched(it) }
        }

        override suspend fun addToQueue(tracks: List<Track>, next: Boolean) {
            if (inRoom()) return tracks.forEach { addToRoom(it, next = next) }
            // Play next puts each in front of the one before, so the last goes in first and they keep their order.
            if (next) tracks.asReversed().forEach(this@AppState.queue::playNext) else tracks.forEach(this@AppState.queue::addToQueue)
        }

        override suspend fun removeFromQueue(index: Int) = if (inRoom()) removeQueueItem(index) else this@AppState.queue.removeAt(index)
        override suspend fun moveInQueue(from: Int, to: Int) = if (inRoom()) moveQueueItem(from, to) else this@AppState.queue.move(from, to)
        override suspend fun standDown() {
            leaveRoom()
            player.stop()
        }
    }

    private val connectManager = ConnectManager(
        host = connectHost,
        secrets = credentials,
        accountClient = accountClient,
        token = ::storedNoctoriumToken,
        kind = deviceKind,
        defaultDeviceName = deviceName,
        presence = networkPresence,
        log = { PlaybackLog.event("connect", mapOf("message" to it)) },
        // One port, where a firewall has to know it: on Noctorium TV OS.
        listenOn = java.net.InetSocketAddress(System.getenv("NOCTORIUM_CONNECT_PORT")?.toIntOrNull() ?: 0),
    )

    /** The listener's other devices on this network, and whichever one is being driven. */
    val connect: StateFlow<ConnectState> = connectManager.state

    /** When the player last said where it is, and where: between its reports the song goes on. */
    @Volatile private var positionSaid = 0L to 0L

    private fun positionNow(): Long = positionSaid.let { (at, position) ->
        // A minute is far past any pause between reports: past it, the player is not saying.
        if (playback.value.isPlaying) position + (System.currentTimeMillis() - at).coerceIn(0, 60_000) else playback.value.positionMs
    }

    /** Whether Noctorium is on a screen. Always, but on a phone, which says: what only the eye needs rests while it is not. */
    private val onScreen = MutableStateFlow(true)

    fun setOnScreen(on: Boolean) {
        onScreen.value = on
    }

    /** True while parts of this song are to be skipped, which has to happen at the moment they start. */
    private val skipping = MutableStateFlow(false)

    /** This player, as a room listening together is allowed to keep it in time. */
    private val togetherHost = object : TogetherHost {
        override val status: PlaybackStatus get() = playback.value.status
        override val positionMs: Long get() = positionNow()

        override fun showQueue(tracks: List<Track>, index: Int) = queue.mirror(tracks, index)

        override suspend fun start(index: Int) {
            // Looked up in silence: the song before it, playing on, is one nobody else is hearing.
            if (playback.value.isPlaying) player.pause()
            startPlay { queue.jumpTo(index) }
        }

        override suspend fun pause() = player.pause()
        override suspend fun resume() = player.resume()
        override suspend fun seekTo(positionMs: Long) = player.seekTo(positionMs)
        override suspend fun stop() {
            playJob?.cancel()
            player.stop()
        }
    }

    private val togetherClient = TogetherClient(listenUrl, belongs = accountClient::belongs)
    private val togetherManager = TogetherManager(togetherHost, ::storedNoctoriumToken, scope, togetherClient)

    /** The room this listener is in, with other people, hearing the same song at the same moment. */
    val together: StateFlow<TogetherState> = togetherManager.state

    /**
     * Where the music is: here, on the device this one is the remote control of, on another device by itself,
     * or nowhere. What the Connect page puts first.
     */
    val musicPlace: StateFlow<MusicPlace> = combine(playback, connect) { local, connect ->
        connect.musicPlace(herePlaying = local.isPlaying, hereHasSong = local.track != null)
    }.stateIn(scope, SharingStarted.Eagerly, MusicPlace.Nowhere)

    /**
     * The playback the player shows: this device's own, or -- while it is the remote control of another -- that
     * device's song, cover, place in it, playing or paused, and volume, its place moving on smoothly between
     * the second-by-second answers. See [playbackToShow]. Every button the player has drives whichever this is.
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val shownPlayback: StateFlow<PlaybackState> = combine(
        playback,
        connect,
        combine(connect.map { it.target != null && it.remote?.playing == true }, onScreen) { moving, seen -> moving && seen }.distinctUntilChanged().flatMapLatest { moving ->
            if (moving) flow { while (true) { emit(System.currentTimeMillis()); delay(SHOWN_POSITION_TICK_MS) } } else flowOf(0L)
        },
    ) { local, connect, _ -> connect.playbackToShow(local, System.currentTimeMillis()) }
        .stateIn(scope, SharingStarted.Eagerly, playback.value)

    /** The queue the player shows: this device's own, or the driven device's as far as it has said. See [queueToShow]. */
    val shownQueue: StateFlow<QueueState> = combine(queue.state, connect) { local, connect -> connect.queueToShow(local) }
        .stateIn(scope, SharingStarted.Eagerly, QueueState())

    private val mutableUpdates = MutableStateFlow(
        UpdateState(
            currentVersion = updateInstaller.currentVersion?.toString().orEmpty(),
            canInstall = updateInstaller.channel.canInstallItself,
        ),
    )

    /** Whether there is a newer Noctorium, and how far along getting it is. */
    val updates: StateFlow<UpdateState> = mutableUpdates.asStateFlow()

    /** Whether the player's visualiser button has it open: see [setVisualiserOpen]. Here, before the init that watches it. */
    private val visualiserOpen = MutableStateFlow(false)
    val visualiserShown: StateFlow<Boolean> = visualiserOpen.asStateFlow()

    init {
        // So that everything else which has to name a version -- the scrobblers, so far -- reports the
        // same one the updater compares against, rather than a constant somebody has to remember.
        AppVersion.set(updateInstaller.currentVersion)
        app.noctorium.diagnostics.CrashLog.screen = { mutableUi.value.destination.name }
    }

    private val updateDownloader = UpdateDownloader()
    private var updateJob: Job? = null
    /**
     * Listens the service has not taken yet.
     *
     * A listen that cannot be reported is kept rather than dropped, because each carries an id the service
     * refuses a second time — so offering it again is safe, and offering nothing loses it for good.
     */
    private val unreportedPlays = java.util.concurrent.ConcurrentLinkedQueue<PlayReport>()
    private var searchJob: Job? = null
    private var lyricsJob: Job? = null
    private var libraryJob: Job? = null
    private var playlistJob: Job? = null
    /** The wait for Noctorium to be allowed, one for each of Last.fm and Libre.fm, so a new sign-in replaces its own. */
    private val approvalJobs = java.util.concurrent.ConcurrentHashMap<AudioscrobblerSite, Job>()
    // Declared here, above init, because init starts the watchers that use them. Kotlin sets a class up in
    // the order it is written, and one declared further down is still null when a watcher started in init
    // first reaches for it -- which is how the artist watcher crashed the moment the desktop opened.
    private val youTubeRefresh = YouTubeSessionRefresh()
    private val playingFollow = MutableStateFlow<KnownFollow?>(null)
    private val followedArtists = mutableSettings.map { it.preferences.followedArtists }.distinctUntilChanged()

    /** The artist of the YouTube or SoundCloud song that is playing, and whether they are followed. Null until known. */
    val artistFollow: StateFlow<ArtistFollow?> = combine(playingFollow, followedArtists) { known, followed -> known?.shown(followed) }
        .stateIn(scope, SharingStarted.Eagerly, null)

    /** The same of the artist whose page is open. */
    val openArtistFollow: StateFlow<ArtistFollow?> =
        combine(mutableLibrary.map { it.openArtist?.follow }.distinctUntilChanged(), followedArtists) { known, followed -> known?.shown(followed) }
            .stateIn(scope, SharingStarted.Eagerly, null)

    /** The SoundCloud profiles the account follows, and when they were read. */
    @Volatile private var knownSoundCloudFollows: Pair<Long, Set<String>>? = null

    /** Read from its file by the first look. */
    @Volatile private var releaseBook: ReleaseBook? = null
    private val releasesLook = Mutex()
    private val mutableReleaseNews = MutableSharedFlow<List<FoundRelease>>(extraBufferCapacity = 4)

    /** What was just found to be new from the artists followed, for a notification. Silent unless those are switched on. */
    val releaseNews: SharedFlow<List<FoundRelease>> = mutableReleaseNews.asSharedFlow()

    /**
     * The stream widgets' server, which follows their setting: see [streamWidgets]. Declared up here with the rest of
     * what the watchers started in init reach for.
     */
    private val widgetServer = StreamWidgetServer(
        playback = ::widgetPlayback,
        preferences = { mutableSettings.value.preferences.streamWidgets },
        accent = ::widgetAccent,
        log = { PlaybackLog.event("stream_widgets", mapOf("message" to it)) },
    )
    private val mutableStreamWidgets = MutableStateFlow<StreamWidgetStatus>(StreamWidgetStatus.Off)

    /**
     * Whether the stream widgets are being served, and at what addresses, or why they could not be: what their part
     * of Settings says. Off whenever they are switched off, which is how they start.
     */
    val streamWidgets: StateFlow<StreamWidgetStatus> = mutableStreamWidgets.asStateFlow()

    /** Counts the times the widgets were asked to try their port again, so asking is a change even when nothing else is. */
    private val widgetRetries = MutableStateFlow(0)

    /** The remote control's server, which follows its setting: see [remoteControl]. Built at first use. */
    private val remoteServer by lazy {
        app.noctorium.remote.RemoteControlServer(
            app.noctorium.remote.RemoteControlApi(this),
            log = { PlaybackLog.event("remote_control", mapOf("message" to it)) },
        )
    }
    private val mutableRemoteControl = MutableStateFlow<app.noctorium.remote.RemoteControlStatus>(app.noctorium.remote.RemoteControlStatus.Off)

    /** Whether the remote control is being served, and where, or why it could not be. Off unless switched on. */
    val remoteControl: StateFlow<app.noctorium.remote.RemoteControlStatus> = mutableRemoteControl.asStateFlow()
    private val remoteRetries = MutableStateFlow(0)

    private val accountJobs = ConcurrentHashMap<ProviderType, Job>()
    private val closed = java.util.concurrent.atomic.AtomicBoolean(false)

    /** Home being fetched. Above the block that first does, which would otherwise have it forgotten again. */
    private var homeFetch: Job? = null

    init {
        // Before anything that watches the queue starts, so the queue it first sees is the kept one.
        restoreQueue()
        ytDlp.useServiceStreams(serviceStreams)
        applyAccountPreferences(mutableSettings.value.preferences)
        describeSavedAccounts(mutableSettings.value.preferences)
        publishDeezerState()
        scrobbleManager.observe(playback, scope)
        scope.launch {
            val preferences = mutableSettings.value.preferences
            scrobbleManager.initialize(preferences.lastFmUsername, preferences.listenBrainzUsername, preferences.libreFmUsername)
            scrobbleManager.state.collect { scrobbling ->
                mutableSettings.update { it.copy(scrobbling = scrobbling) }
            }
        }
        if (refreshAtLaunch) refreshHome()
        // Wherever it was pressed, and not only on the page rooms have.
        scope.launch { together.map { it.message }.distinctUntilChanged().collect { it?.let(::likeMessage) } }
        scope.launch { playback.collect { positionSaid = System.currentTimeMillis() to it.positionMs } }
        observeTrackCompletion()
        observeLooping()
        observeEqualizer()
        observeVolumeBoost()
        observeVisualiser()
        observeSpeed()
        observeCrossfade()
        observeSleepFade()
        observeUpcoming()
        observeSuggestions()
        observeQueueForKeeping()
        observeLikesForKeeping()
        observeNonMusicSegments()
        observeOnScreen()
        if (refreshAtLaunch) warmUpForTheLikeliestPlay()
        observeDiscordPresence()
        observeRemotePresence()
        observeStreamWidgets()
        observeRemoteControl()
        observePlayingHereWhileDriving()
        observeYouTubeSignIn()
        observeYouTubeHistory()
        observeArtistFollow()
        observeLyricsLetters()
        observeLyricsPage()
        // Started from the stored key rather than waiting for the service to confirm it. Connect is
        // most wanted when the internet is not working, and a device that could not find the speaker in
        // the next room until Vercel answered would be useless exactly then.
        startConnect()
        // One quiet request now and every six hours, and only when it has been left switched on. Nothing is said
        // unless there is something to say.
        if (checkForUpdatesAtLaunch) scope.launch {
            while (true) {
                checkForUpdatesIfDue()
                delay(UpdateClock.LOOK_MS)
            }
        }
        if (refreshAtLaunch) scope.launch {
            while (true) {
                runCatching { lookForNewReleases() }
                delay(RELEASES_LOOK_MS)
            }
        }
        // Reading the stored refresh token decrypts through PowerShell, so it stays off the launch path.
        // What a sign-in begun in the first moment has already said is kept, rather than wiped by this: the message is
        // the one there when this lands, not the one there before the reading.
        scope.launch(Dispatchers.IO) {
            publishSpotifyState(atLaunch = true)
            // The followed public playlists as they were last read, from their file, so Settings can list them at once.
            publishSpotifyPublicState()
        }
        // The same for Tidal, whose app and sign-in are both in the credential store.
        scope.launch(Dispatchers.IO) {
            publishTidalState(atLaunch = true)
        }
        // And for Apple Music, whose developer token of the listener's own, if any, is there too.
        publishAppleMusicState()
        scope.launch(Dispatchers.IO) {
            appleMusicOwnDeveloperToken = runCatching { credentials.get(APPLE_MUSIC_DEVELOPER_TOKEN) }.getOrNull()?.takeIf(String::isNotBlank)
            publishAppleMusicState(atLaunch = true)
        }
        scope.launch(Dispatchers.IO) {
            // Through the same helper as everything else: the credential can be missing while the saved
            // session still holds the token, and a listener whose session works should not be told that
            // liking is unavailable. That is what the SoundCloud entry in a track's menu turns on.
            val soundCloudReady = !soundCloudToken().isNullOrBlank()
            val youTubeSignedIn = youTubeSession()?.sapisid != null
            val spotifySignedIn = spotifyAccess.isConnected()
            mutableLikes.update {
                it.copy(
                    soundCloudReady = soundCloudReady,
                    youTubeReady = youTubeSignedIn,
                    spotifyReady = spotifySignedIn,
                )
            }
            runCatching { credentials.remove(vkCookiesKey) }
            if (refreshAtLaunch && (soundCloudReady || youTubeSignedIn || spotifySignedIn)) refreshLikes()
        }
    }

    fun navigate(destination: Destination) {
        if (mutableUi.value.destination != destination) sound(app.noctorium.sound.UiSound.CLICK)
        mutableUi.update { it.copy(destination = destination) }
    }

    private val mutableUiSounds = MutableSharedFlow<app.noctorium.sound.UiSound>(extraBufferCapacity = 8, onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST)

    /** The button sounds due, for an app to play with the listener's [NoctoriumPreferences.uiSounds]; none while the pack is None. */
    val uiSounds: SharedFlow<app.noctorium.sound.UiSound> = mutableUiSounds.asSharedFlow()

    /** Asks for a button sound: a click, a like, a song queued. Nothing while sounds are off. */
    fun sound(sound: app.noctorium.sound.UiSound) {
        if (mutableSettings.value.preferences.uiSounds.pack != UiSoundPack.NONE) mutableUiSounds.tryEmit(sound)
    }
    fun setFilter(filter: ProviderFilter) = mutableUi.update { it.copy(providerFilter = filter) }
    /**
     * Music or Radio, from the search box's own menu. The words typed stay, and are searched again as the other
     * kind; radio's countries are fetched the first time Radio is chosen.
     */
    fun setSearchKind(kind: SearchKind) {
        if (mutableUi.value.searchKind == kind) return
        mutableUi.update { it.copy(searchKind = kind, errorMessage = null) }
        if (kind == SearchKind.RADIO && mutableUi.value.radioCountries.isEmpty()) {
            scope.launch {
                runCatching { radioBrowser.countries() }.onSuccess { countries ->
                    mutableUi.update { it.copy(radioCountries = countries) }
                }
            }
        }
        search(mutableUi.value.searchQuery)
    }

    /** Music, Radio, Artists, Playlists and round again: what Ctrl+F does a second time, so the switch is there without the mouse. */
    fun toggleSearchKind() = searchKinds().let { kinds -> setSearchKind(kinds[(kinds.indexOf(mutableUi.value.searchKind) + 1) % kinds.size]) }

    /** What the search can look for here: Users only once signed in to a Noctorium account, which finding people needs. */
    fun searchKinds(): List<SearchKind> =
        if (mutableAccount.value.user != null) SearchKind.entries else SearchKind.entries - SearchKind.USERS

    /** Whether a link pasted into the search box plays at once, rather than being searched for. */
    fun setPlayLinksFromSearch(enabled: Boolean) = updatePreferences { copy(playLinksFromSearch = enabled) }

    /** The country radio is looked for in, by its ISO code; null for the whole world. */
    fun setRadioCountry(code: String?) {
        if (mutableUi.value.radioCountry == code) return
        mutableUi.update { it.copy(radioCountry = code) }
        if (mutableUi.value.searchKind == SearchKind.RADIO) search(mutableUi.value.searchQuery)
    }

    /** A station picked from the radio search: played on its own, with nothing queued after a stream that does not end. */
    fun playStation(station: Track) = play(station, PlaybackOrigin.SEARCH, listOf(station))

    fun setSearchMode(mode: SearchMode) {
        if (mutableUi.value.searchMode == mode) return
        updatePreferences { copy(searchMode = mode.name) }
        // A bang in the search box outranks the page's choice, so its results stand until the bang goes.
        if (mutableUi.value.searchBang != null) {
            mutableUi.update { it.copy(searchMode = mode) }
            return
        }
        mutableUi.update { it.copy(searchMode = mode, searchResults = SearchResults(), errorMessage = null) }
        search(mutableUi.value.searchQuery)
    }
    /**
     * The play that is being set up, so the next one can replace it rather than run alongside it.
     *
     * Pressing a second track while the first is still resolving used to start both: two coroutines
     * inside the engine writing the same player handle, and whichever lost could leave the status on
     * RESOLVING for good.
     */
    private var playJob: Job? = null

    private fun startPlay(select: suspend () -> Track?) {
        playJob?.cancel()
        playJob = scope.launch { select()?.let { playEnriched(it) } }
    }

    fun togglePlayback() {
        // The music is on another device, so this is its play button: a media key, a headset or the lock
        // screen pressing play here would otherwise start the same queue a second time, in a second room.
        if (drivingAnotherDevice()) return connectPlayPause()
        if (inRoom()) return roomPlayPause()
        when (playback.value.status) {
            PlaybackStatus.PLAYING -> scope.launch { player.pause() }
            PlaybackStatus.PAUSED -> scope.launch { player.resume() }
            PlaybackStatus.IDLE, PlaybackStatus.ERROR -> queue.state.value.current?.let { track ->
                // A song that failed part-way is picked up where it failed, as the kept queue's song is picked up
                // where it was left: the failure was the stream's, not a wish to hear the song from the top.
                keepPlaceIn(track)
                startPlay { track }
            }
            /*
             * Give up on a track that is taking too long, rather than nothing at all.
             *
             * This branch did nothing, and the button was disabled while it applied -- so a resolve that
             * did not finish could only be escaped by restarting the application. The spinner is now a
             * stop button: press it and playback goes back to somewhere another press can act on.
             */
            PlaybackStatus.RESOLVING -> {
                // And the place it had reached kept for the press after this one, which starts it again there.
                playback.value.track?.let(::keepPlaceIn)
                playJob?.cancel()
                scope.launch { player.stop() }
            }
        }
    }

    /** Remembers how far [track] had got, if it is what the player holds, so its next start picks it up there. */
    private fun keepPlaceIn(track: Track) {
        // A song that played to its end, or was stopped, starts again from the top: the place it reached is
        // the end, or a place the listener chose to leave.
        if (track.queueKey == fromTheTop) return
        val now = playback.value
        if (now.track?.queueKey == track.queueKey && now.positionMs > RESUME_MIN_MS) {
            pendingResume = track.queueKey to now.positionMs
        }
    }

    /**
     * The Stop button: the song goes back to its start and waits there, paused, with the queue as it was, so
     * play starts it again from the top.
     *
     * Not [PlaybackEngine.stop], which lets go of the song altogether -- that is what clearing the queue and
     * another device taking over still use. A song still being looked up is given up on, as the spinner's own
     * press does, and starts from the top when played. Whatever the queue was going to pick up where it was
     * left, it does not: stopping is going back to the start.
     */
    fun stop() {
        // The other device's Stop: paused, back at the start of its song.
        if (drivingAnotherDevice()) {
            connectManager.controlInOrder(Command(CommandType.PAUSE), Command(CommandType.SEEK, positionMs = 0))
            return
        }
        if (inRoom()) {
            if (notTheirs()) return
            togetherManager.send(RoomAction.simple("pause"))
            togetherManager.send(RoomAction.seek(0))
            return
        }
        pendingResume = null
        when (playback.value.status) {
            PlaybackStatus.PLAYING, PlaybackStatus.PAUSED -> scope.launch {
                player.pause()
                player.seekTo(0)
            }
            PlaybackStatus.RESOLVING -> {
                playJob?.cancel()
                scope.launch { player.stop() }
            }
            PlaybackStatus.IDLE, PlaybackStatus.ERROR -> fromTheTop = queue.state.value.current?.queueKey
        }
    }

    /**
     * Stop after this song: when the song playing now ends, nothing more plays -- not the next in the queue, not
     * autoplay's songs, not the same song again on repeat-one. The queue moves on to what would have been
     * next, so play carries on from there; then this clears itself. Not kept between launches: it is about the
     * song playing now.
     */
    val stopAfterCurrent: StateFlow<Boolean> = mutableStopAfterCurrent.asStateFlow()

    fun setStopAfterCurrent(enabled: Boolean) {
        mutableStopAfterCurrent.value = enabled
    }

    fun toggleStopAfterCurrent() = mutableStopAfterCurrent.update { !it }

    fun setVolume(value: Float) {
        if (drivingAnotherDevice()) return connectSetVolume(value)
        scope.launch {
            player.setVolume(value)
        }
    }
    /**
     * The volume booster's level, from 100% (off) to 1000%: kept in the settings, and put into the player within
     * a moment (see [observeVolumeBoost]). A level is remembered as the one the boost button goes back to.
     */
    fun setVolumeBoostPercent(percent: Int) {
        val level = VolumeBoost.clamp(percent)
        updatePreferences {
            copy(
                volumeBoostPercent = level,
                lastVolumeBoostPercent = if (VolumeBoost.isOn(level)) level else lastVolumeBoostPercent,
            )
        }
    }

    /** The boost button: off when it is on, and back to the last level above 100% when it is off -- 200% the first time. */
    fun toggleVolumeBoost() {
        val preferences = mutableSettings.value.preferences
        setVolumeBoostPercent(
            if (VolumeBoost.isOn(preferences.volumeBoostPercent)) {
                VolumeBoost.OFF_PERCENT
            } else {
                VolumeBoost.clamp(preferences.lastVolumeBoostPercent).takeIf(VolumeBoost::isOn) ?: VolumeBoost.FIRST_PERCENT
            },
        )
    }
    fun toggleMute() {
        // Another device's mute is its volume at nothing, and back to where it was.
        if (drivingAnotherDevice()) {
            val volume = connect.value.remote?.volume ?: return
            if (volume > 0f) {
                remoteVolumeBeforeMute = volume
                connectSetVolume(0f)
            } else {
                connectSetVolume(remoteVolumeBeforeMute.takeIf { it > 0f } ?: 1f)
            }
            return
        }
        scope.launch { player.setMuted(!playback.value.isMuted) }
    }

    /** The other device's volume before this device's mute button turned it down, for turning it back up. */
    private var remoteVolumeBeforeMute = 0f

    fun seekTo(positionMs: Long) {
        if (drivingAnotherDevice()) return connectSeekTo(positionMs)
        if (inRoom()) return roomDo(RoomAction.seek(positionMs))
        scope.launch { player.seekTo(positionMs) }
    }

    fun next() {
        if (drivingAnotherDevice()) return connectNext()
        if (inRoom()) return roomDo(RoomAction.simple("next"))
        // At the end of a queue that carries on in Spotify's own autoplay, next is Spotify's to choose.
        if (spotifyContinues()) {
            scope.launch { spotifyPlayer.skipToSpotifysNext() }
            return
        }
        startPlay { queue.next() }
    }

    /** Whether the queue has run out here and goes on in Spotify's own autoplay. */
    private fun spotifyContinues(): Boolean = queue.state.value.let { it.upcoming == null && it.continuesElsewhere }
    /**
     * Previous, as players have long done it: five seconds or more into a song goes back to its start, sooner than
     * that to the song before. With no song before it, back to the start whatever the time, rather than nothing.
     */
    fun previous() {
        if (drivingAnotherDevice()) return connectPrevious()
        if (inRoom()) return roomDo(RoomAction.simple("previous"))
        if (restartsRatherThanGoesBack()) {
            scope.launch { player.seekTo(0) }
            return
        }
        startPlay { queue.previous() }
    }

    /** Whether [previous] would go back to the start of the song playing rather than to the song before. */
    private fun restartsRatherThanGoesBack(): Boolean {
        val now = playback.value
        val inSong = now.track != null && (now.status == PlaybackStatus.PLAYING || now.status == PlaybackStatus.PAUSED)
        return inSong && (now.positionMs >= PREVIOUS_RESTARTS_AFTER_MS || !queue.state.value.hasPrevious)
    }

    /**
     * Whether Previous does anything: there is a song before this one, or one playing to go back to the start of.
     * For the system's controls -- a lock screen or a notification greys the button out when this is false.
     */
    val canGoPrevious: Boolean get() = queue.state.value.hasPrevious || playback.value.track != null
    // The queue, as the player shows it -- which, while another device has the music, is that device's: see
    // [shownQueue]. Each of these goes to whichever queue that is.
    fun jumpToQueueItem(index: Int) {
        if (drivingAnotherDevice()) return connectManager.control { Command(CommandType.JUMP, index = index) }
        if (inRoom()) return roomItem(index) { RoomAction.item("jump", it) }
        startPlay { queue.jumpTo(index) }
    }

    fun moveQueueItem(from: Int, to: Int) {
        if (drivingAnotherDevice()) return connectManager.control { Command(CommandType.MOVE, index = from, toIndex = to) }
        if (inRoom()) return roomItem(from) { RoomAction.move(it, to) }
        queue.move(from, to)
    }

    fun removeQueueItem(index: Int) {
        if (drivingAnotherDevice()) return connectManager.control { Command(CommandType.REMOVE, index = index) }
        if (inRoom()) return roomItem(index) { RoomAction.item("remove", it) }
        queue.removeAt(index)
    }

    fun addToQueue(track: Track) {
        sound(app.noctorium.sound.UiSound.QUEUE)
        if (drivingAnotherDevice()) return connectManager.control { Command(CommandType.ADD, tracks = listOf(track.toWire()), enabled = false) }
        if (inRoom()) return addToRoom(track)
        queue.addToQueue(track)
    }

    fun playNext(track: Track) {
        sound(app.noctorium.sound.UiSound.QUEUE)
        if (drivingAnotherDevice()) return connectManager.control { Command(CommandType.ADD, tracks = listOf(track.toWire()), enabled = true) }
        if (inRoom()) return addToRoom(track, next = true)
        queue.playNext(track)
    }

    fun toggleShuffle() {
        if (drivingAnotherDevice()) return connectToggleShuffle()
        if (!notInRoom()) return
        queue.toggleShuffle()
    }

    fun cycleRepeat() {
        if (drivingAnotherDevice()) return connectCycleRepeat()
        if (!notInRoom()) return
        queue.cycleRepeat()
    }

    /** Starts the sleep timer, and remembers the length so it is the first offer next time. */
    fun startSleepTimer(minutes: Int) {
        sleeper.start(minutes)
        updatePreferences { copy(sleepTimerMinutes = minutes) }
    }

    fun sleepAtEndOfTrack() = sleeper.startAtEndOfTrack()
    fun extendSleepTimer(minutes: Int) = sleeper.extend(minutes)
    fun cancelSleepTimer() = sleeper.cancel()
    fun clearQueue() {
        if (!notInRoom()) return
        queue.clear()
        scope.launch { player.stop() }
    }

    // --- Up next: the queue's own controls, and autoplay's songs after it ---

    /** Shuffles what is still to come in the queue, once, leaving the song playing where it is. */
    fun shuffleUpcoming() {
        if (notInRoom()) queue.shuffleUpcoming()
    }

    /** Empties what is still to come, keeping the song playing. */
    fun clearUpcoming() {
        if (notInRoom()) queue.clearUpcoming()
    }

    /**
     * Clear all but this song: the queue becomes the song playing, alone -- what came before it and what was to
     * come both go -- and it plays on; autoplay finds its songs after it as usual. Beside [clearQueue], which
     * stops the music, and [clearUpcoming], which keeps what has played. Nothing happens with nothing playing.
     */
    fun clearAllButCurrent() {
        if (notInRoom()) queue.clearAllButCurrent()
    }

    /** Drops one of autoplay's songs. */
    fun removeSuggestion(index: Int) = queue.removeSuggestion(index)

    /** Keeps one of autoplay's songs in the queue proper. */
    fun keepSuggestion(index: Int) = queue.keepSuggestion(index)

    /** Plays one of autoplay's songs now; the ones before it join the queue with it. */
    fun playSuggestion(index: Int) = startPlay { queue.playSuggestion(index) }

    /** Asks for autoplay's songs again: a different radio, the same seed. */
    fun refreshSuggestions() {
        queue.clearSuggestions()
        suggestionsAsked.update { it + 1 }
    }

    fun setAutoplayFrom(source: AutoplaySource) = updatePreferences { copy(autoplayFrom = source) }

    fun setAutoplayAvoidRecent(enabled: Boolean) = updatePreferences { copy(autoplayAvoidRecent = enabled) }

    /** Whether the queue is kept when Noctorium closes. Off, the kept one is forgotten at once. */
    fun setKeepQueue(enabled: Boolean) {
        updatePreferences { copy(keepQueue = enabled) }
        if (!enabled) scope.launch(Dispatchers.IO) { queueStore.clear() }
    }

    /** The queue as a playlist made in Noctorium, every song once, in its order. */
    fun saveQueueAsPlaylist(title: String): LocalPlaylist? {
        val tracks = queue.state.value.tracks.distinctBy(Track::queueKey)
        if (tracks.isEmpty()) {
            libraryNotice(t("The queue is empty, so there is nothing to save."))
            return null
        }
        val cleanTitle = title.trim().take(120)
        if (cleanTitle.isBlank()) {
            libraryNotice(t("Give the playlist a name first."))
            return null
        }
        val created = LocalPlaylist.create(cleanTitle).copy(tracks = tracks)
        persistPlaylists(mutableLibrary.value.localPlaylists + created)
        libraryNotice(t("Saved the queue as \"{0}\", {1} songs.", cleanTitle, tracks.size))
        return created
    }

    fun setProfileName(name: String) {
        updatePreferences { copy(profileName = name.trim().take(40).ifBlank { "Noctorium Listener" }) }
    }

    fun setProgressBarStyle(style: ProgressBarStyle) = updatePreferences { copy(progressBarStyle = style) }
    fun setPlayerBarStyle(style: PlayerBarStyle) = updatePreferences { copy(playerBarStyle = style) }
    fun setPlayerBarPosition(position: PlayerBarPosition) =
        updatePreferences { copy(playerBarPosition = position) }
    fun setTaskbarClock(shown: Boolean) = updatePreferences { copy(taskbarClock = shown) }
    fun setAccent(accent: AccentPreset) = updatePreferences { copy(accent = accent) }
    fun setBackgroundDepth(depth: BackgroundDepth) = updatePreferences { copy(backgroundDepth = depth) }

    /**
     * Chooses a theme. A named accent chosen for the old theme is let go of at the same time, because a
     * theme arrives with its own and Gruvbox under a violet accent is nobody's intention; "Match the
     * artwork" is a wish about the artwork rather than about the theme, and is kept.
     */
    fun setTheme(theme: ThemePreset) = updatePreferences {
        copy(
            theme = theme,
            accent = if (accent == AccentPreset.ARTWORK) accent else AccentPreset.THEME,
            backgroundDepth = BackgroundDepth.AMOLED,
            dayAndNight = dayAndNight.picked(theme, minuteOfDay(), systemDark),
        )
    }

    /** Whether the system is dark, as the app sees it; null where it does not say. */
    @Volatile private var systemDark: Boolean? = null

    private fun minuteOfDay(): Int = java.time.LocalTime.now().let { it.hour * 60 + it.minute }

    /** Told by each app as it starts and whenever the system changes. See [ThemeMode.SYSTEM]. */
    fun setSystemDark(dark: Boolean?) {
        systemDark = dark
        turnTheme()
    }

    /** Puts on the theme that is due, if another is on. The accent is left: turning dark is not choosing a theme. */
    private fun turnTheme() {
        turnSeason()
        val now = mutableSettings.value.preferences
        // A season's theme stands while it lasts; day and night take over again after it.
        if (now.seasonApplied != null) return
        val due = now.dayAndNight.due(minuteOfDay(), systemDark) ?: return
        if (due != now.theme) updatePreferences { if (theme == now.theme && seasonApplied == null) copy(theme = due) else this }
    }

    /** Today, for the seasons; a test sets it. */
    internal var today: () -> java.time.LocalDate = { java.time.LocalDate.now() }

    /**
     * Puts the season's theme on as a season starts, keeping the one it replaces, and that one back as it ends.
     *
     * Once a season: a theme chosen by hand while it lasts is the listener's, and stays; it is put back only if the
     * season's own is still on when the season is over.
     */
    private fun turnSeason() {
        val now = mutableSettings.value.preferences
        // Decided again as it is written: a theme picked in between is the listener's, and was being replaced.
        if (now.seasonTurned() != now) updatePreferences { seasonTurned() }
    }

    private fun NoctoriumPreferences.seasonTurned(): NoctoriumPreferences {
        val season = if (seasons) Seasons.seasonFor(today()) else null
        return when {
            season != null && seasonApplied != season.name -> copy(
                themeBeforeSeason = if (theme in Seasons.THEMES) themeBeforeSeason else theme,
                theme = season.theme,
                seasonApplied = season.name,
            )
            season == null && seasonApplied != null -> seasonPutAway()
            else -> this
        }
    }

    private fun NoctoriumPreferences.seasonPutAway(): NoctoriumPreferences = copy(
        theme = if (theme in Seasons.THEMES) themeBeforeSeason ?: ThemePreset.NOCTORIUM_NIGHT else theme,
        themeBeforeSeason = null,
        seasonApplied = null,
    )

    /** Seasons on or off. Off puts the listener's own theme back at once, if a season's is on. */
    fun setSeasons(on: Boolean) {
        updatePreferences { if (on) copy(seasons = true) else copy(seasons = false).let { if (it.seasonApplied != null) it.seasonPutAway() else it } }
        turnTheme()
    }

    /** The season now, while seasons are on, and its last day: what Settings says. */
    fun seasonNow(): Pair<Season, java.time.LocalDate>? = Seasons.seasonFor(today())?.let { it to it.lastDay(today()) }

    fun setPageMotion(motion: PageMotion) = updatePreferences { copy(pageMotion = motion) }
    fun setMotionWithBeat(on: Boolean) = updatePreferences { copy(motionWithBeat = on) }
    fun setDensity(density: LayoutDensity) = updatePreferences { copy(density = density) }
    fun setQueueCovers(on: Boolean) = updatePreferences { copy(queueCovers = on) }
    fun setMiniPlayerSkin(skin: MiniPlayerSkin) = updatePreferences { copy(miniPlayerSkin = skin) }
    fun updateSidebar(transform: SidebarLook.() -> SidebarLook) = updatePreferences { copy(sidebar = sidebar.transform()) }
    fun updateUiSounds(transform: UiSoundsLook.() -> UiSoundsLook) = updatePreferences {
        copy(uiSounds = uiSounds.transform().let { it.copy(volume = it.volume.coerceIn(0, 100)) })
    }

    fun updateDayAndNight(transform: DayAndNight.() -> DayAndNight) {
        updatePreferences { copy(dayAndNight = dayAndNight.transform()) }
        turnTheme()
    }

    /** Keeps the listener's own colours under [name], in place of any kept under it before. */
    fun saveTheme(name: String, colours: ThemeColours = mutableSettings.value.preferences.customTheme) = updatePreferences {
        val kept = SavedTheme(SavedTheme.cleanName(name), colours)
        copy(savedThemes = (savedThemes.filterNot { it.name.equals(kept.name, ignoreCase = true) } + kept).takeLast(SavedTheme.MOST))
    }
    fun forgetTheme(name: String) = updatePreferences { copy(savedThemes = savedThemes.filterNot { it.name == name }) }
    fun wearSavedTheme(theme: SavedTheme) = setCustomTheme(theme.colours)

    /** The theme [code] holds, kept and put on; null, changing nothing, when it is not a theme's code. */
    fun takeThemeCode(code: String): SavedTheme? = ThemeCode.read(code)?.also { saveTheme(it.name, it.colours); setCustomTheme(it.colours) }

    /** Keeps [bytes] as the picture behind the pages. False, and nothing changed, when they are no picture. */
    fun setPagePicture(bytes: ByteArray): Boolean {
        val kept = ShadowPicture.keep(bytes, name = PageBackdrop.FILE) ?: return false
        // The same name may hold another picture now, and whoever draws it keeps it by its name.
        updatePreferences { copy(pageBackdrop = pageBackdrop.copy(picture = kept.toString(), stamp = System.currentTimeMillis())) }
        return true
    }
    fun forgetPagePicture() {
        ShadowPicture.forget(name = PageBackdrop.FILE)
        updatePreferences { copy(pageBackdrop = pageBackdrop.copy(picture = "")) }
    }
    fun updatePageBackdrop(transform: PageBackdrop.() -> PageBackdrop) = updatePreferences { copy(pageBackdrop = pageBackdrop.transform().within()) }

    fun setLikeIcon(icon: LikeIcon) = updatePreferences { copy(likeIcon = icon) }
    fun setButtonShape(shape: ButtonShape) = updatePreferences { copy(buttonShape = shape) }
    /** Moves [button] by so many places, from the order [asShown] while the listener has none of their own. */
    fun movePlayerButton(button: PlayerButton, by: Int, asShown: List<PlayerButton> = emptyList()) =
        updatePreferences { copy(playerButtonOrder = movedButton(playerButtonOrder.ifEmpty { asShown }, button, by)) }
    fun resetPlayerButtonOrder() = updatePreferences { copy(playerButtonOrder = emptyList()) }

    /** The editor's player bar, changed by [change]. */
    fun editPlayerBar(change: CustomPlayerBar.() -> CustomPlayerBar) = updatePreferences { copy(customPlayerBar = customPlayerBar.normalised().change().normalised()) }

    /** The editor's Now playing, changed by [change]. */
    fun editNowPlaying(change: CustomNowPlaying.() -> CustomNowPlaying) = updatePreferences { copy(customNowPlaying = customNowPlaying.normalised().change().normalised()) }

    fun wearLook(look: WholeLook) = updatePreferences { wearing(look) }
    fun undoLook() = updatePreferences { withoutLook() }
    fun saveLook(name: String) = updatePreferences {
        val kept = asLook(name)
        copy(savedLooks = (savedLooks.filterNot { it.name.equals(kept.name, ignoreCase = true) } + kept).takeLast(WholeLook.MOST))
    }
    fun forgetLook(name: String) = updatePreferences { copy(savedLooks = savedLooks.filterNot { it.name == name }) }

    /** The look a file's [text] holds, kept with the others; null, changing nothing, when it is not one. */
    fun takeLookFile(text: String): WholeLook? = WholeLook.read(text)?.also { look ->
        updatePreferences { copy(savedLooks = (savedLooks.filterNot { it.name.equals(look.name, ignoreCase = true) } + look).takeLast(WholeLook.MOST)) }
    }

    /** Writes the listener's own colours and switches to them. */
    fun setCustomTheme(colours: ThemeColours) = updatePreferences {
        copy(
            theme = ThemePreset.CUSTOM,
            customTheme = colours,
            accent = if (accent == AccentPreset.ARTWORK) accent else AccentPreset.THEME,
            dayAndNight = dayAndNight.picked(ThemePreset.CUSTOM, minuteOfDay(), systemDark),
        )
    }
    fun setSurfaceStyle(style: SurfaceStyle) = updatePreferences { copy(surfaceStyle = style) }

    fun setMaterialExpressive(on: Boolean) = updatePreferences { copy(materialExpressive = on) }

    /** The page behind the content as solid or as the wash glass bends, apart from the buttons' surface. */
    fun setBackgroundSurface(style: SurfaceStyle) = updatePreferences { copy(backgroundSurface = style) }
    fun setCornerStyle(style: CornerStyle) = updatePreferences { copy(cornerStyle = style) }
    fun setTextSize(size: TextSize) = updatePreferences { copy(textSize = size) }

    fun setLanguage(language: Language) = updatePreferences { copy(language = language) }

    /** Noctorium in the language the settings say, now and whenever that changes. The terminal player, which is in English only, does not ask for it. */
    fun followLanguage() {
        Languages.use(mutableSettings.value.preferences.language)
        // Home's own headings were written when it was fetched, which may have been a moment ago in English.
        if (Languages.current != Language.ENGLISH) refreshHome()
        scope.launch {
            mutableSettings.map { it.preferences.language }.distinctUntilChanged().drop(1).collect {
                val before = Languages.current
                Languages.use(it)
                if (Languages.current != before) refreshHome()
            }
        }
    }

    // --- Making it the listener's own: the accent, the typeface, the lyrics, Home, the equaliser ---

    /** The listener's own accent colour, which also chooses it. Kept opaque: an accent you can see through is no accent. */
    fun setCustomAccent(argb: Long) = updatePreferences { copy(customAccent = argb or 0xFF000000L, accent = AccentPreset.CUSTOM) }
    fun setFont(font: FontChoice) = updatePreferences { copy(font = font) }
    fun updateLyricsLook(transform: LyricsLook.() -> LyricsLook) = updatePreferences { copy(lyrics = lyrics.transform()) }
    fun setHomePartHidden(part: HomePart, hidden: Boolean) =
        updatePreferences { copy(hiddenHomeParts = if (hidden) hiddenHomeParts + part else hiddenHomeParts - part) }

    /** Changes the equaliser; the player in use follows within a moment (see the collector in init). */
    fun updateEqualizer(transform: EqualizerSettings.() -> EqualizerSettings) =
        updatePreferences { copy(equalizer = equalizer.transform().let { it.copy(customGains = Equalizer.normalise(it.customGains)) }) }

    /** Picks a preset, switching the equaliser on. */
    fun setEqualizerPreset(preset: EqualizerPreset) = updateEqualizer { copy(preset = preset, enabled = true) }

    /**
     * Moves one band, which makes the curve the listener's own: starting from whatever preset was showing,
     * so nudging Rock's bass leaves the rest of Rock where it was.
     */
    fun setEqualizerBand(index: Int, gainDb: Float) = updateEqualizer {
        val start = gains.toMutableList()
        if (index in start.indices) start[index] = gainDb.coerceIn(-Equalizer.MAX_GAIN_DB, Equalizer.MAX_GAIN_DB)
        copy(preset = EqualizerPreset.CUSTOM, customGains = start, enabled = true)
    }

    /** Voice down for singing along, out of a hundred; nought is off. */
    fun setVoiceDown(percent: Int) = updateEqualizer { copy(voiceDownPercent = percent.coerceIn(0, 100)) }
    fun setCardSize(size: CardSize) = updatePreferences { copy(cardSize = size) }
    fun setBadgePolicy(policy: BadgePolicy) = updatePreferences { copy(badgePolicy = policy) }
    fun setHoverControls(controls: HoverControls) = updatePreferences { copy(hoverControls = controls) }
    fun setTimeDisplay(display: TimeDisplay) = updatePreferences { copy(timeDisplay = display) }
    fun setAmbientBackdrop(enabled: Boolean) = updatePreferences { copy(ambientBackdrop = enabled) }
    fun setAnimations(enabled: Boolean) = updatePreferences { copy(animations = enabled) }
    fun setStartPage(page: StartPage) = updatePreferences { copy(startPage = page) }

    fun setSettingsButton(placement: SettingsButton) = updatePreferences { copy(settingsButton = placement) }
    fun setVisualiser(style: VisualiserStyle) = updatePreferences { copy(visualiser = style) }

    fun setVisualiserPlace(place: app.noctorium.settings.VisualiserPlace) = updatePreferences { copy(visualiserPlace = place) }

    /** The queue table's columns, in this order; the title is kept whatever is asked. See [QueueColumn.normalised]. */
    fun setQueueColumns(columns: List<QueueColumn>) = updatePreferences { copy(queueColumns = QueueColumn.normalised(columns)) }
    /** How the volume is shown and changed, one part of it at a time. */
    fun updateVolumeLook(transform: VolumeLook.() -> VolumeLook) = updatePreferences { copy(volumeLook = volumeLook.transform()) }
    fun setStatusBar(shown: Boolean) = updatePreferences { copy(statusBar = shown) }
    fun setIconSet(icons: IconSet) = updatePreferences { copy(iconSet = icons) }
    fun setServiceBadgeStyle(style: ServiceBadgeStyle) = updatePreferences { copy(serviceBadgeStyle = style) }
    fun setAppIconStyle(style: AppIconStyle) = updatePreferences { copy(appIconStyle = style) }

    /**
     * The phone-only settings, changed one field at a time through the block they live in.
     *
     * One entry point rather than seven setters: these are all the same shape, and the desktop has no
     * reason to call any of them.
     */
    fun updatePhone(transform: PhonePreferences.() -> PhonePreferences) =
        updatePreferences { copy(phone = phone.transform()) }

    fun updateDesktop(transform: DesktopPreferences.() -> DesktopPreferences) =
        updatePreferences { copy(desktop = desktop.transform()) }

    /**
     * Binds [action] -- the desktop's own name for it -- to [chord], in Noctorium or [global]ly. The chord is kept
     * written the one way [KeyChord] writes it; a blank one takes the shortcut away. False, and nothing kept, for
     * text that is not a chord.
     */
    fun setShortcut(action: String, chord: String, global: Boolean = false): Boolean {
        val written = if (chord.isBlank()) "" else KeyChord.normalise(chord) ?: return false
        updateDesktop {
            copy(
                shortcuts = if (global) {
                    shortcuts.copy(global = if (written.isEmpty()) shortcuts.global - action else shortcuts.global + (action to written))
                } else {
                    shortcuts.copy(inApp = shortcuts.inApp + (action to written))
                },
            )
        }
        return true
    }

    /** Puts [action]'s shortcut back as it came: its default in Noctorium, none globally. */
    fun resetShortcut(action: String, global: Boolean = false) = updateDesktop {
        copy(shortcuts = if (global) shortcuts.copy(global = shortcuts.global - action) else shortcuts.copy(inApp = shortcuts.inApp - action))
    }

    /** Whether the global shortcuts are registered at all. Off until the listener switches them on. */
    fun setGlobalShortcuts(enabled: Boolean) = updateDesktop { copy(shortcuts = shortcuts.copy(globalEnabled = enabled)) }

    /** The now playing screen's arrangement, one field at a time, the same way. */
    fun updateNowPlaying(transform: NowPlayingPreferences.() -> NowPlayingPreferences) =
        updateDesktop { copy(nowPlaying = nowPlaying.transform()) }

    /**
     * Chooses what is behind the now playing screen. Plain also switches the ambient backdrop off, and the
     * others on, so the one switch the phone reads keeps saying the same thing as the choice made here.
     */
    fun setNowPlayingBackdrop(backdrop: NowPlayingBackdrop) = updatePreferences {
        copy(
            ambientBackdrop = backdrop != NowPlayingBackdrop.PLAIN,
            desktop = desktop.copy(nowPlaying = desktop.nowPlaying.copy(backdrop = backdrop)),
        )
    }

    // --- Spotify, which is read and never played from ---

    /**
     * Signs in through a Spotify app the listener registered, or, given a blank, through Noctorium's again.
     *
     * Needed to sign in: Noctorium has no Spotify app of its own (see [SpotifyApplication]). A client id
     * identifies an application rather than authorising anything, which is why it can simply be typed in
     * and saved.
     */
    fun setSpotifyClientId(clientId: String) {
        val cleaned = clientId.trim().take(64)
        val previous = mutableSettings.value.preferences.spotifyClientId
        if (cleaned == previous) return
        updatePreferences { copy(spotifyClientId = cleaned) }
        // A different application means the stored sign-in belongs to something else and cannot be
        // refreshed against this one. Dropping it here is what stops that showing up later as a refusal.
        if (SpotifyApplication.clientId(cleaned) != SpotifyApplication.clientId(previous)) {
            scope.launch(Dispatchers.IO) { spotifyAccess.disconnect() }
            updatePreferences { copy(spotifyAccountName = "") }
        }
        publishSpotifyState(
            message = when {
                !spotifyAccess.isConfigured() -> SpotifyAuth.NO_APP
                cleaned.isBlank() -> t("Back to Noctorium's own Spotify app. Connect Spotify to read your library.")
                else -> t("Your client id is saved. Connect Spotify to sign in through your own app.")
            },
        )
        mutableLibrary.update { it.withoutProvider(ProviderType.SPOTIFY).copy(loaded = false) }
    }

    /** Takes the listener through Spotify's own consent page, then reads whose library it is. */
    /**
     * Signs in to Spotify: for the library alone, which any account can, or with [premium] for playing on
     * Spotify as well.
     *
     * The two are one sign-in asking for more or less. The Premium one asks to control the account's
     * Spotify app, and once it is made, Spotify songs play there; signing in again for the library alone
     * gives that up, because the new sign-in replaces the old one at Spotify too.
     */
    fun connectSpotify(premium: Boolean = false) {
        if (mutableSettings.value.spotify.connecting) return
        val clientId = SpotifyApplication.clientId(mutableSettings.value.preferences.spotifyClientId)
        if (clientId.isBlank()) return publishSpotifyState(message = SpotifyAuth.NO_APP)
        val level = if (premium) SpotifyAccessLevel.PLAYBACK else SpotifyAccessLevel.LIBRARY
        scope.launch {
            publishSpotifyState(connecting = true, message = t("Finish signing in to Spotify in your browser."))
            when (val result = SpotifyAuth(openBrowser = ::browseSecureUrl).authorize(clientId, level)) {
                is SpotifyAuth.Result.Success -> {
                    withContext(Dispatchers.IO) { spotifyAccess.adopt(result.tokens) }
                    val profile = spotifyClient.displayName(result.tokens.accessToken)
                    val name = profile.valueOrNull().orEmpty()
                    // Spotify says what it granted. Where it says nothing, what was asked for is assumed.
                    val canPlay = premium && (result.tokens.scopes.isEmpty() || "user-modify-playback-state" in result.tokens.scopes)
                    updatePreferences {
                        copy(
                            spotifyAccountName = name,
                            spotifyCanPlay = canPlay,
                            spotifyPlayback = if (canPlay) SpotifyPlayback.ON_SPOTIFY else SpotifyPlayback.MATCHED,
                        )
                    }
                    mutableLikes.update { it.copy(spotifyReady = true) }
                    publishSpotifyState(
                        message = when {
                            // Signed in, and still not allowed to read anything: the account is not one the app
                            // may read yet. Saying "connected" here would be the last true thing it heard.
                            profile is SpotifyRead.Failed -> spotifyRefusal(profile.detail)
                            canPlay -> t("Spotify Premium connected{0}. Spotify songs now play in your Spotify app; keep it open on this or another device.", if (name.isBlank()) "" else t(" as {0}", name))
                            name.isBlank() -> t("Spotify connected. Your playlists are in the library.")
                            else -> t("Spotify connected as {0}. Your playlists are in the library.", name)
                        },
                    )
                    refreshLibrary(force = true)
                    refreshLikes()
                    refreshHome()
                    if (canPlay) refreshSpotifyDevices()
                }
                is SpotifyAuth.Result.Failure -> publishSpotifyState(message = result.detail)
            }
        }
    }

    /** The Premium sign-in: the library, and playing Spotify songs in the account's own Spotify app. */
    fun connectSpotifyPremium() = connectSpotify(premium = true)

    /**
     * Plays Spotify songs on Spotify, or matches them on YouTube Music instead.
     *
     * Playing on Spotify needs the Premium sign-in; without it this says what to do rather than switching.
     */
    fun setSpotifyPlayback(onSpotify: Boolean) {
        if (onSpotify && !(spotifyAccess.isConfigured() && mutableSettings.value.preferences.spotifyCanPlay)) {
            publishSpotifyState(message = t("Connect Spotify Premium first: playing on Spotify needs that sign-in."))
            return
        }
        updatePreferences { copy(spotifyPlayback = if (onSpotify) SpotifyPlayback.ON_SPOTIFY else SpotifyPlayback.MATCHED) }
        publishSpotifyState(
            message = if (onSpotify) t("Spotify songs play in your Spotify app.") else t("Spotify songs are matched on YouTube Music."),
        )
        if (onSpotify) refreshSpotifyDevices()
    }

    /** Asks Spotify where the account is open, for choosing where its songs play. */
    fun refreshSpotifyDevices() {
        scope.launch {
            val token = spotifyAccessToken() ?: return@launch
            when (val devices = spotifyClient.devices(token)) {
                is SpotifyRead.Ok -> publishSpotifyState(
                    devices = devices.value,
                    message = if (devices.value.isEmpty()) t("Spotify is not open anywhere right now. Open the Spotify app on a phone or computer.") else null,
                )
                is SpotifyRead.Unauthorized -> publishSpotifyState(message = devices.detail)
                is SpotifyRead.Failed -> publishSpotifyState(message = spotifyRefusal(devices.detail))
            }
        }
    }

    /** Plays Spotify songs on this device from now on; blank for whichever one Spotify has active. */
    fun chooseSpotifyDevice(deviceId: String) {
        updatePreferences { copy(spotifyDevice = deviceId) }
        val name = mutableSettings.value.spotify.devices.firstOrNull { it.id == deviceId }?.name
        publishSpotifyState(
            devices = mutableSettings.value.spotify.devices,
            message = name?.let { t("Spotify songs will play on {0}.", it) } ?: t("Spotify songs will play wherever Spotify is active."),
        )
    }

    /** A Spotify access token, when there is a working sign-in; null otherwise. */
    private suspend fun spotifyAccessToken(): String? =
        (spotifyAccess.access() as? SpotifyAccess.Access.Ready)?.accessToken

    /** Whether Spotify songs go to the account's Spotify app rather than being matched elsewhere. */
    private fun spotifyPlaysSongs(): Boolean {
        val preferences = mutableSettings.value.preferences
        // With no app to sign in through there is nothing to tell Spotify with, so its songs are matched.
        return spotifyAccess.isConfigured() && preferences.spotifyCanPlay && preferences.spotifyPlayback == SpotifyPlayback.ON_SPOTIFY
    }

    private fun playsOnSpotify(track: Track): Boolean = track.provider == ProviderType.SPOTIFY && spotifyPlaysSongs()

    /**
     * What a refusal from Spotify means, said for the app it came through.
     *
     * A Spotify app in development mode reads only the accounts added to it by hand, and answers every other
     * account with 403. Through the listener's own app that is theirs to fix in the dashboard; through
     * Noctorium's it is not, so the way out is named instead -- and, either way, the two ways in that need no
     * sign-in at all: following public playlists by their links, and importing Spotify's data download.
     */
    private fun spotifyRefusal(detail: String): String {
        val ownApp = mutableSettings.value.preferences.usesOwnSpotifyApp
        return when {
            // Spotify's own reason, which is about the app's owner and not about the listener at all. Telling
            // them their account is missing from a list, as this once did, sends them looking for the wrong fix.
            detail.contains("(403)") && detail.contains("Premium", ignoreCase = true) -> if (ownApp) {
                t("Spotify signed you in, but it reads nothing through your Spotify app until the account that owns the app has Spotify Premium. Once it has, Spotify can take a few hours to allow it. {0}", SPOTIFY_WITHOUT_SIGN_IN)
            } else {
                t("Spotify signed you in, but it reads nothing through Noctorium's Spotify app until the account that owns that app has Spotify Premium. If yours has Premium, a Spotify app of your own works instead, under Use your own Spotify app in Settings. {0}", SPOTIFY_WITHOUT_SIGN_IN)
            }
            detail.contains("(403)") && !ownApp ->
                t("Spotify signed you in, but it only lets Noctorium's Spotify app read the accounts added to it so far, and yours is not one yet. You can use a Spotify app of your own instead, under Use your own Spotify app in Settings. {0}", SPOTIFY_WITHOUT_SIGN_IN)
            else -> detail
        }
    }

    /**
     * Forgets the Spotify sign-in.
     *
     * Nothing is revoked at Spotify because nothing was ever written there — the connection only ever read.
     * The resolved matches are kept: they cost a search each, they are still correct, and the playlists they
     * belong to will be right where they were if Spotify is connected again.
     */
    fun disconnectSpotify() {
        scope.launch {
            withContext(Dispatchers.IO) { spotifyAccess.disconnect() }
            updatePreferences {
                copy(spotifyAccountName = "", spotifyCanPlay = false, spotifyPlayback = SpotifyPlayback.MATCHED, spotifyDevice = "")
            }
            mutableLibrary.update { it.withoutProvider(ProviderType.SPOTIFY) }
            mutableLikes.update { state ->
                state.copy(spotifyReady = false, likedKeys = state.likedKeys.filterNotTo(LinkedHashSet()) { it.startsWith("spotify:") })
            }
            forgetLikeWrites("spotify:")
            publishSpotifyState(message = t("Spotify disconnected."))
        }
    }

    /** The loopback address Spotify sends its reply to, shown so it can be registered against the app. */
    fun spotifyRedirectUri(): String = SpotifyAuth.redirectUri()

    /** Opens Spotify's developer dashboard, where the client id comes from. */
    fun openSpotifyDashboard() {
        runCatching { browseSecureUrl("https://developer.spotify.com/dashboard") }
            .onFailure { publishSpotifyState(message = it.message ?: t("Could not open Spotify's dashboard.")) }
    }

    private fun publishSpotifyState(
        connecting: Boolean = false,
        message: String? = null,
        devices: List<app.noctorium.spotify.SpotifyDevice>? = null,
        atLaunch: Boolean = false,
    ) {
        val connected = spotifyAccess.isConnected()
        mutableSettings.update {
            val preferences = it.preferences
            it.copy(
                // A copy of what is there, so the public playlists and the import, which are published apart from
                // the sign-in, are left as they were.
                spotify = it.spotify.copy(
                    configured = spotifyAccess.isConfigured(),
                    ownApp = preferences.usesOwnSpotifyApp,
                    connected = connected,
                    connecting = if (atLaunch) it.spotify.connecting else connecting,
                    accountName = preferences.spotifyAccountName,
                    message = if (atLaunch) it.spotify.message else message,
                    canPlay = spotifyAccess.isConfigured() && preferences.spotifyCanPlay,
                    playsOnSpotify = spotifyPlaysSongs(),
                    devices = devices ?: it.spotify.devices,
                    device = preferences.spotifyDevice,
                ),
            )
        }
    }

    // --- Spotify without a sign-in: public playlists, and Spotify's data download ---

    /**
     * Follows a public Spotify playlist, which needs nobody signed in: from then on it is in the library with
     * Spotify's playlists, read afresh from its public page every time the library is.
     *
     * Takes whatever the listener has: the link the share button copies, `open.spotify.com/playlist/<id>?si=…`, with
     * a language in it or not; the embed page's address; a `spotify:playlist:` URI; the bare id; or a short
     * `spotify.link` share link, which is followed to see where it leads. The page is read before anything is kept,
     * so a playlist that is private, or not there, is refused in words rather than added and found empty later; and
     * what was added is said, with a note when the page showed as much as it ever does. See
     * [SPOTIFY_PUBLIC_PLAYLIST_LIMITS] for what this can and cannot do, which every player shows beside it.
     */
    fun addSpotifyPublicPlaylist(linkOrId: String) {
        if (mutableSettings.value.spotify.addingPublicPlaylist) return
        publishSpotifyPublicState(message = null, adding = true)
        scope.launch {
            try {
                val id = spotifyPlaylistIdIn(linkOrId)
                    ?: linkOrId.takeIf(::isSpotifyShortLink)?.let { short ->
                        findMusicLink(short)?.let { shortLinks.expand(it) }?.url?.let(::spotifyPlaylistIdIn)
                    }
                val said = when {
                    id == null -> if (findMusicLink(linkOrId)?.let { it.provider == ProviderType.SPOTIFY } == true) {
                        t("That Spotify link is not a playlist. Only playlists can be followed here; an album or a song opens from its link.")
                    } else {
                        t("That is not a link to a Spotify playlist. In Spotify, choose Share, then Copy link to playlist, and paste it here.")
                    }
                    spotifyPublic.isFollowed(id) -> {
                        val title = spotifyPublic.states().firstOrNull { it.id == id }?.title?.takeIf(String::isNotBlank)
                        if (title == null) t("That playlist is already in your library.") else t("“{0}” is already in your library.", title)
                    }
                    else -> when (val read = spotifyPublic.read(id, keep = true)) {
                        is SpotifyPublicRead.Ok -> {
                            updatePreferences { copy(spotifyPublicPlaylists = (spotifyPublicPlaylists - id) + id) }
                            mutableLink.update { if (it.link?.id == id) it.copy(canKeepInLibrary = false) else it }
                            mutableLibrary.update { it.copy(loaded = false) }
                            refreshLibrary(force = true)
                            addedMessage(read.list)
                        }
                        else -> read.message.orEmpty()
                    }
                }
                publishSpotifyPublicState(message = said, adding = false)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                publishSpotifyPublicState(message = readableFailure(error, t("Could not add that playlist.")), adding = false)
            }
        }
    }

    /** "Added “Name”: 42 songs.", and what was left out, and the note about the hundred songs where it applies. */
    private fun addedMessage(list: app.noctorium.spotify.SpotifyPublicList): String = listOfNotNull(
        t("Added “{0}”: {1}.", list.title, app.noctorium.domain.counted(list.tracks.size, "song")),
        when (list.leftOut) {
            0 -> null
            1 -> t("One entry that is not a song, such as a podcast episode, was left out.")
            else -> t("{0} entries that are not songs, such as podcast episodes, were left out.", list.leftOut)
        },
        t("Spotify's public page shows only a playlist's first 100 songs, so that is as far as Noctorium can read this one.")
            .takeIf { list.mayBeLonger },
    ).joinToString(" ")

    /**
     * Stops following a public Spotify playlist. Nothing at Spotify changes: following one here never touched it.
     * The account's own copy, when a working sign-in lists the same playlist, stays where it is.
     */
    fun removeSpotifyPublicPlaylist(id: String) {
        val spotifyId = spotifyPlaylistIdIn(id) ?: id.trim()
        val title = spotifyPublic.states().firstOrNull { it.id == spotifyId }?.title?.takeIf(String::isNotBlank)
        if (spotifyId !in mutableSettings.value.preferences.spotifyPublicPlaylists) return
        val fromPage = spotifyPublic.listedFromPage(spotifyId)
        updatePreferences { copy(spotifyPublicPlaylists = spotifyPublicPlaylists - spotifyId) }
        scope.launch(Dispatchers.IO) {
            spotifyPublic.forget(spotifyId)
            publishSpotifyPublicState(
                message = if (title == null) t("Removed that playlist from your library.") else t("Removed “{0}” from your library.", title),
                adding = mutableSettings.value.spotify.addingPublicPlaylist,
            )
        }
        if (fromPage) {
            mutableLibrary.update { state ->
                state.copy(playlists = state.playlists.filterNot { it.provider == ProviderType.SPOTIFY && it.id == spotifyId })
            }
        }
    }

    /**
     * What Settings says about the followed public playlists: each as last read, and with [said] -- the message, and
     * whether one is being added -- when there is something new to say. Without it the message and the flag are left
     * exactly as they are when this lands, so a library refresh finishing cannot put back what an addition begun
     * meanwhile had replaced.
     */
    private fun publishSpotifyPublicState(said: Pair<String?, Boolean>? = null) {
        val listed = spotifyPublic.states()
        mutableSettings.update {
            val (message, adding) = said ?: (it.spotify.publicMessage to it.spotify.addingPublicPlaylist)
            it.copy(spotify = it.spotify.copy(publicPlaylists = listed, addingPublicPlaylist = adding, publicMessage = message))
        }
    }

    private fun publishSpotifyPublicState(message: String?, adding: Boolean) = publishSpotifyPublicState(message to adding)

    /**
     * Imports Spotify's "Download your data" file: the .zip Spotify emails, the folder it unpacks into, or a JSON file
     * from inside it. A front end lets the listener choose it and passes it here as it is; see
     * [SPOTIFY_DATA_EXPORT_HOW], which every player shows beside the button, and [SPOTIFY_DATA_EXPORT_LIMITS].
     *
     * Each Spotify playlist becomes a playlist here of the same name, and Liked Songs becomes
     * [app.noctorium.spotify.SPOTIFY_LIKED_SONGS_TITLE]; their songs are Spotify's, played as their YouTube Music
     * matches with nobody signed in to Spotify at all. Importing again -- a newer file -- replaces the songs of what
     * the last import made rather than adding a second copy, and never touches a playlist the listener made. Runs
     * off the main thread; how far it has got, and what it made, are in [SettingsState.spotify]'s `dataImport`, and
     * what it made is said in the library too.
     */
    fun importSpotifyData(path: Path) =
        runSpotifyImport(path.fileName?.toString() ?: path.toString()) { progress -> SpotifyDataExport.read(path, progress) }

    /** The same, from the file's bytes, for a browser's upload: [fileName] is what the file was called. */
    fun importSpotifyData(bytes: ByteArray, fileName: String) =
        runSpotifyImport(fileName) { progress -> SpotifyDataExport.read(fileName, bytes, progress) }

    /**
     * The same, from a stream, for a phone's file picker. [open] is called off the main thread, once, and what it
     * opens is closed here when the import has read it -- so a content stream can be handed over as it is.
     */
    fun importSpotifyData(fileName: String, open: () -> java.io.InputStream) =
        runSpotifyImport(fileName) { progress -> open().use { SpotifyDataExport.read(fileName, it, progress) } }

    private fun runSpotifyImport(fileName: String, read: ((String) -> Unit) -> SpotifyExport) {
        if (mutableSettings.value.spotify.dataImport.importing) return
        publishSpotifyImport { it.copy(importing = true, progress = t("Opening {0}…", fileName), message = null, failed = false) }
        scope.launch(Dispatchers.IO) {
            try {
                val export = read { step -> publishSpotifyImport { it.copy(progress = step) } }
                // Merged into the playlists as they stand when the file has been read, not as they stood when it was
                // chosen: an import of a large file takes a moment, and a playlist made meanwhile must survive it.
                val imported = export.into(mutableLibrary.value.localPlaylists, Instant.now().epochSecond)
                persistPlaylists(imported.playlists)
                val summary = imported.summary
                // The library's notice first: whoever waits on the summary may take it as the sign that all is said.
                libraryNotice(summary.message)
                publishSpotifyImport { SpotifyDataImportState(message = summary.message, summary = summary) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: SpotifyExportUnreadable) {
                publishSpotifyImport { it.copy(importing = false, progress = null, message = error.message, failed = true) }
            } catch (error: Exception) {
                val said = t("Could not read {0}: {1}", fileName, error.message ?: error::class.java.simpleName)
                publishSpotifyImport { it.copy(importing = false, progress = null, message = said.take(240), failed = true) }
            }
        }
    }

    private fun publishSpotifyImport(transform: (SpotifyDataImportState) -> SpotifyDataImportState) =
        mutableSettings.update { it.copy(spotify = it.spotify.copy(dataImport = transform(it.spotify.dataImport))) }

    /**
     * The recording a reference -- a Spotify, Apple Music, Deezer or Tidal track -- stands for, found once and
     * then remembered.
     *
     * None of those services hands out its audio, so this is the only way one of their tracks can make a sound:
     * search for the song and decide whether what came back is really it. When nothing is close enough, nothing
     * is played and the reason is said out loud — substituting a remix or an hour-long loop for the song somebody
     * chose is worse than telling them it could not be found.
     *
     * Unless [quiet]: a look ahead at a song nobody has asked for yet must not put up a banner saying it could
     * not be played. The failure is not remembered, so asking to play it later looks again, and explains.
     */
    private suspend fun resolveReference(track: Track, quiet: Boolean = false): Track? {
        referenceMatches[track]?.let { known ->
            referenceOrigins[known.queueKey] = track
            return known
        }

        val query = ReferenceMatch.searchQuery(track)
        val candidates = runCatching { youTubeSongSearch(query, limit = 8) }.getOrDefault(emptyList())
            .ifEmpty {
                // The innertube search needs the page identifiers; without them, or when it simply finds
                // nothing, the yt-dlp listing is the other way to ask the same question.
                runCatching { ytDlp.search(ProviderType.YOUTUBE_MUSIC, query, limit = 8) }
                    .getOrDefault(emptyList())
            }
        val match = ReferenceMatch.choose(track, candidates)
        if (match == null) {
            if (quiet) return null
            // Said in both places a track like this can be played from, because a track that makes no sound
            // and explains nothing is the worst outcome this path has. They are started from a playlist in the
            // library far more often than from anywhere else, and the home screen's banner is not visible there.
            val explanation = t("Could not find \"{0}\" by {1} to play. {2} does not hand out its audio, so every track has to be matched elsewhere first.", track.title, track.artistLine, track.provider.displayName)
            mutableUi.update { it.copy(errorMessage = explanation) }
            libraryNotice(explanation)
            return null
        }

        return rememberMatch(track, match)
    }

    private suspend fun rememberMatch(track: Track, match: Track): Track {
        val resolved = ReferenceMatch.resolved(track, match)
        referenceOrigins[resolved.queueKey] = track
        withContext(Dispatchers.IO) { referenceMatches.put(track, resolved) }
        return resolved
    }

    /** References YouTube Music was asked for since launch and does not have. */
    private val notOnYouTubeMusic: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Whether [track] has to be matched on YouTube Music to play, and it is not known yet whether it can be. */
    private fun needsMatching(track: Track): Boolean =
        track.provider.isReference && !playsOnSpotify(track) && referenceMatches[track] == null

    /**
     * [tracks] without the references YouTube Music does not have, which could not be played. Only an answer that
     * holds songs and none of them this one hides it: no answer, or none in time, says nothing about the song.
     */
    private suspend fun findable(tracks: List<Track>): List<Track> = kotlinx.coroutines.coroutineScope {
        val gate = Semaphore(6)
        val hidden = tracks.filter(::needsMatching).map { track ->
            async {
                val missing = withTimeoutOrNull(REFERENCE_CHECK_MS) { gate.withPermit { isMissing(track) } } == true
                track.queueKey.takeIf { missing }
            }
        }.awaitAll().toSet()
        tracks.filter { it.queueKey !in hidden }
    }

    private suspend fun isMissing(track: Track): Boolean {
        if (track.queueKey in notOnYouTubeMusic) return true
        val candidates = runCatching { youTubeSongSearch(ReferenceMatch.searchQuery(track), limit = 8) }.getOrDefault(emptyList())
        if (candidates.isEmpty()) return false
        val match = ReferenceMatch.choose(track, candidates)
        if (match == null) notOnYouTubeMusic += track.queueKey else rememberMatch(track, match)
        return match == null
    }

    fun setSoundCloudUsername(username: String) {
        val cleaned = username.trim().trim('/').substringAfterLast('/').take(80)
        updatePreferences { copy(soundCloudUsername = cleaned) }
        mutableLibrary.update { it.copy(loaded = false) }
        mutableSettings.update { it.copy(message = t("SoundCloud profile name saved as \"{0}\".", cleaned)) }
        if (cleaned.isNotBlank()) refreshLibrary(force = true)
    }

    /**
     * Shows the Bandcamp collection of the fan at `bandcamp.com/<name>`, or none for a blank name.
     *
     * Takes the whole address as readily as the name, because the address is what gets copied. The name
     * is checked with Bandcamp before it is kept: a misspelt one would otherwise be an empty library with
     * no reason given.
     */
    fun setBandcampUsername(input: String) {
        val name = input.trim().substringBefore('?').trimEnd('/').substringAfterLast('/').removePrefix("@").take(64)
        if (name.isBlank()) {
            updatePreferences { copy(bandcampUsername = "") }
            mutableSettings.update { it.copy(bandcamp = BandcampConnectionState(message = t("Bandcamp collection removed."))) }
            mutableLibrary.update { it.withoutProvider(ProviderType.BANDCAMP) }
            refreshHome()
            return
        }
        mutableSettings.update { it.copy(bandcamp = it.bandcamp.copy(checking = true, message = null)) }
        scope.launch {
            val fan = try {
                bandcamp.fanNamed(name)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                mutableSettings.update {
                    it.copy(bandcamp = it.bandcamp.copy(checking = false, message = readableFailure(error, t("Could not reach Bandcamp."))))
                }
                return@launch
            }
            if (fan == null) {
                mutableSettings.update {
                    it.copy(bandcamp = it.bandcamp.copy(checking = false, message = t("Bandcamp has no fan called \"{0}\". It is the name at the end of your Bandcamp address.", name)))
                }
                return@launch
            }
            updatePreferences { copy(bandcampUsername = fan.username) }
            mutableSettings.update { it.copy(bandcamp = BandcampConnectionState(fanName = fan.name)) }
            mutableLibrary.update { it.copy(loaded = false) }
            refreshLibrary(force = true)
            refreshHome()
        }
    }

    /** The genres Home has a Bandcamp row for, in the order given. */
    fun setBandcampGenres(genres: List<BandcampGenre>) {
        updatePreferences { copy(bandcampGenres = genres.distinct()) }
        refreshHome()
    }

    // --- Deezer, which is read and never played from ---

    /**
     * Shows the public playlists, loved tracks and albums of the Deezer profile [input] names, or none for a blank.
     *
     * Takes the profile's link as readily as its number, because the link is what gets copied -- the address bar's
     * `deezer.com/en/profile/123`, or the share button's `link.deezer.com/s/…`, which is followed to see where it
     * leads. The number is checked with Deezer before it is kept: a mistyped one would otherwise be an empty
     * library with no reason given.
     */
    fun setDeezerProfile(input: String) {
        if (input.isBlank()) {
            updatePreferences { copy(deezerProfileId = "", deezerProfileName = "") }
            mutableSettings.update { it.copy(deezer = DeezerConnectionState(message = t("Deezer profile removed."))) }
            mutableLibrary.update { it.withoutProvider(ProviderType.DEEZER) }
            refreshHome()
            return
        }
        mutableSettings.update { it.copy(deezer = it.deezer.copy(checking = true, message = null)) }
        scope.launch {
            val found = try {
                val id = deezer.profileIn(input) ?: run {
                    publishDeezerState(message = t("That is not a Deezer profile. Paste the link to your profile, or the number at the end of it."))
                    return@launch
                }
                id to deezer.profile(id)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                publishDeezerState(message = readableFailure(error, t("Could not reach Deezer.")))
                return@launch
            }
            val (id, profile) = found
            if (profile == null) {
                publishDeezerState(message = t("Deezer has no profile numbered {0}. It is the number at the end of your profile's address.", id))
                return@launch
            }
            updatePreferences { copy(deezerProfileId = profile.id.toString(), deezerProfileName = profile.name) }
            publishDeezerState(message = t("Showing {0}'s playlists, loved tracks and albums from Deezer.", profile.name))
            mutableLibrary.update { it.withoutProvider(ProviderType.DEEZER).copy(loaded = false) }
            refreshLibrary(force = true)
            refreshHome()
        }
    }

    // --- Tidal, which is read and never played from ---

    /**
     * Uses a Tidal app the listener registered -- its client id, and its secret where they give it -- or, given
     * blanks, none of their own again.
     *
     * Both are kept in the credential store, as Last.fm's own keys are. The secret is what lets Tidal's catalogue
     * be searched without signing in; signing in needs only the id. A different app means the stored sign-in
     * belongs to something else and cannot be refreshed through this one, so it is let go of here, which is what
     * stops it showing up later as a refusal.
     */
    fun configureTidalApplication(clientId: String, clientSecret: String) {
        val id = clientId.trim().take(128)
        val secret = clientSecret.trim().take(256)
        scope.launch(Dispatchers.IO) {
            val before = tidalAccess.clientId()
            val stored = runCatching {
                if (id.isBlank()) {
                    credentials.remove(TIDAL_CLIENT_ID)
                    credentials.remove(TIDAL_CLIENT_SECRET)
                } else {
                    credentials.put(TIDAL_CLIENT_ID, id)
                    if (secret.isBlank()) credentials.remove(TIDAL_CLIENT_SECRET) else credentials.put(TIDAL_CLIENT_SECRET, secret)
                }
            }
            if (stored.isFailure) {
                publishTidalState(message = t("Could not keep your Tidal app securely: {0}", stored.exceptionOrNull()?.message?.take(120)))
                return@launch
            }
            tidalAccess.useApp(id.takeIf(String::isNotBlank)?.let { TidalApp(it, secret) })
            if (tidalAccess.clientId() != before && tidalAccess.isConnected()) forgetTidalSignIn()
            publishTidalState(
                message = when {
                    !tidalAccess.isConfigured() -> TidalAuth.NO_APP
                    id.isBlank() -> t("Back to Noctorium's own Tidal app. Connect Tidal to sign in.")
                    secret.isBlank() -> t("Your Tidal app is saved. Connect Tidal to sign in through it; add its secret to search Tidal without signing in.")
                    else -> t("Your Tidal app is saved. Tidal can be searched now; connect Tidal to see your collection.")
                },
            )
            mutableLibrary.update { it.withoutProvider(ProviderType.TIDAL).copy(loaded = false) }
        }
    }

    /**
     * Signs in to Tidal on its own page in the browser, and reads whose account it is.
     *
     * The reply comes back to [tidalRedirectUri] on this device, which has to be among the app's redirect URIs on
     * developer.tidal.com exactly as written; Settings shows it, and [copyTidalRedirectUri] puts it on the clipboard.
     */
    fun connectTidal() {
        if (mutableSettings.value.tidal.connecting) return
        scope.launch {
            val clientId = withContext(Dispatchers.IO) { tidalAccess.clientId() }
            if (clientId.isBlank()) return@launch publishTidalState(message = TidalAuth.NO_APP)
            publishTidalState(connecting = true, message = t("Finish signing in to Tidal in your browser."))
            when (val result = TidalAuth(openBrowser = ::browseSecureUrl).authorize(clientId)) {
                is TidalAuth.Result.Success -> {
                    withContext(Dispatchers.IO) { tidalAccess.adopt(result.tokens) }
                    val account = try {
                        tidalClient.me(result.tokens.accessToken)
                    } catch (cancellation: CancellationException) {
                        throw cancellation
                    } catch (failure: Exception) {
                        // Signed in, and still not allowed to say whose account it is: the app is not allowed to read
                        // the user. Saying "connected" here would be the last true thing it heard.
                        withContext(Dispatchers.IO) { tidalAccess.disconnect() }
                        publishTidalState(message = readableFailure(failure, t("Tidal signed you in, but would not say whose account it is.")))
                        return@launch
                    }
                    updatePreferences {
                        copy(
                            tidalUserId = result.tokens.userId ?: account.id,
                            tidalAccountName = account.name,
                            tidalCountry = account.country.orEmpty(),
                        )
                    }
                    publishTidalState(message = t("Tidal connected as {0}. Your collection is in the library.", account.name))
                    mutableLibrary.update { it.withoutProvider(ProviderType.TIDAL).copy(loaded = false) }
                    refreshLibrary(force = true)
                    refreshHome()
                }
                is TidalAuth.Result.Failure -> publishTidalState(message = result.detail)
            }
        }
    }

    /** Forgets the Tidal sign-in. Nothing is revoked at Tidal, because nothing was ever written there. */
    fun disconnectTidal() {
        scope.launch {
            forgetTidalSignIn()
            publishTidalState(message = t("Tidal disconnected."))
            refreshHome()
        }
    }

    private suspend fun forgetTidalSignIn() {
        withContext(Dispatchers.IO) { tidalAccess.disconnect() }
        updatePreferences { copy(tidalUserId = "", tidalAccountName = "", tidalCountry = "") }
        mutableLibrary.update { it.withoutProvider(ProviderType.TIDAL) }
    }

    /** The loopback address Tidal sends its reply to, shown so it can be registered for the app. */
    fun tidalRedirectUri(): String = TidalAuth.redirectUri()

    /** The same, put on the clipboard: Tidal compares it exactly, and typing it out is where this setup goes wrong. */
    fun copyTidalRedirectUri() {
        val copied = runCatching { system.copyToClipboard(TidalAuth.redirectUri()) }
        scope.launch(Dispatchers.IO) {
            publishTidalState(
                message = copied.exceptionOrNull()?.let { t("Could not reach the clipboard: {0}", it.message) }
                    ?: t("Redirect address copied. Paste it into your Tidal app's redirect URIs."),
            )
        }
    }

    /** Opens Tidal's developer dashboard, where a Tidal app of the listener's own is registered. */
    fun openTidalDeveloperPortal() {
        runCatching { browseSecureUrl(TidalApplication.DEVELOPER_PORTAL) }.onFailure { failure ->
            scope.launch(Dispatchers.IO) { publishTidalState(message = failure.message ?: t("Could not open Tidal's developer dashboard.")) }
        }
    }

    /** What Settings says about Tidal. Reads the credential store, so it is called off the main thread. */
    private fun publishTidalState(connecting: Boolean = false, message: String? = null, atLaunch: Boolean = false) {
        val connected = tidalAccess.isConnected()
        mutableSettings.update {
            val preferences = it.preferences
            it.copy(
                tidal = TidalConnectionState(
                    configured = tidalAccess.isConfigured(),
                    ownApp = tidalAccess.ownApp() != null,
                    readsCatalogue = connected || tidalAccess.readsCatalogueSignedOut(),
                    connected = connected,
                    connecting = if (atLaunch) it.tidal.connecting else connecting,
                    accountName = preferences.tidalAccountName,
                    message = if (atLaunch) it.tidal.message else message,
                ),
            )
        }
    }

    // --- Apple Music, which is read and never played from ---

    /**
     * Signs in to Apple Music with the token Apple's own web player keeps once the listener has signed in on Apple's
     * page: in whatever form it arrives -- harvested from the `media-user-token` cookie by the platform's sign-in
     * browser (see [app.noctorium.auth.APPLE_MUSIC_SIGN_IN]), or pasted.
     *
     * The token is checked with Apple, by asking which storefront the account is in, before anything is kept: a token
     * copied wrong is a message, not a library that never loads.
     */
    fun completeAppleMusicSignIn(text: String) {
        val token = AppleMusicClient.userTokenIn(text) ?: run {
            publishAppleMusicState(message = t("That is not an Apple Music sign-in. It is the media-user-token cookie on music.apple.com."))
            return
        }
        publishAppleMusicState(checking = true)
        scope.launch {
            try {
                val storefront = appleMusicClient.storefront(token)
                withContext(Dispatchers.IO) { credentials.put(APPLE_MUSIC_USER_TOKEN, token) }
                appleMusicToken = true to token
                updatePreferences { copy(appleMusicSignedIn = true, appleMusicStorefront = storefront) }
                publishAppleMusicState(message = t("Signed in to Apple Music. Your playlists and songs are in the library, and play matched on YouTube Music."))
                mutableLibrary.update { it.withoutProvider(ProviderType.APPLE_MUSIC).copy(loaded = false) }
                refreshLibrary(force = true)
                refreshHome()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                publishAppleMusicState(
                    message = if ((failure as? app.noctorium.applemusic.AppleMusicUnavailable)?.signedOut == true) {
                        t("Apple Music did not accept that sign-in. Sign in again on Apple's page.")
                    } else {
                        readableFailure(failure, t("Could not sign in to Apple Music."))
                    },
                )
            }
        }
    }

    /** Forgets the Apple Music sign-in here. Nothing at Apple changes. */
    fun disconnectAppleMusic() {
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { credentials.remove(APPLE_MUSIC_USER_TOKEN) } }
            appleMusicToken = true to null
            updatePreferences { copy(appleMusicSignedIn = false, appleMusicStorefront = "") }
            mutableLibrary.update { it.withoutProvider(ProviderType.APPLE_MUSIC) }
            publishAppleMusicState(message = t("Signed out of Apple Music."))
            refreshHome()
        }
    }

    /**
     * Reads Apple Music with a developer token of the listener's own -- one they made with a MusicKit key of their
     * own -- or, given a blank, with the one Apple's web player is served again. Kept in the credential store.
     */
    fun setAppleMusicDeveloperToken(token: String) {
        val cleaned = token.trim()
        scope.launch(Dispatchers.IO) {
            val stored = runCatching {
                if (cleaned.isBlank()) credentials.remove(APPLE_MUSIC_DEVELOPER_TOKEN) else credentials.put(APPLE_MUSIC_DEVELOPER_TOKEN, cleaned)
            }
            if (stored.isFailure) {
                publishAppleMusicState(message = t("Could not keep the token securely: {0}", stored.exceptionOrNull()?.message?.take(120)))
                return@launch
            }
            appleMusicOwnDeveloperToken = cleaned.ifBlank { null }
            publishAppleMusicState(
                message = if (cleaned.isBlank()) t("Apple Music is read the way its web player reads it again.") else t("Apple Music is read with your own developer token now."),
            )
        }
    }

    /** The listener's Apple Music token, read from the credential store once; null for nobody signed in. */
    private suspend fun appleMusicUserToken(): String? {
        if (!mutableSettings.value.preferences.appleMusicSignedIn) return null
        val (read, token) = appleMusicToken
        if (read) return token
        return withContext(Dispatchers.IO) { runCatching { credentials.get(APPLE_MUSIC_USER_TOKEN) }.getOrNull() }
            .also { appleMusicToken = true to it }
    }

    /** Where Apple Music's catalogue is read: the account's storefront, this device's country, or the United States. */
    private fun appleMusicStorefront(): String =
        mutableSettings.value.preferences.appleMusicStorefront.ifBlank { deviceCountry()?.lowercase() ?: "us" }

    private fun publishAppleMusicState(checking: Boolean = false, message: String? = null, atLaunch: Boolean = false) {
        mutableSettings.update {
            val preferences = it.preferences
            it.copy(
                appleMusic = AppleMusicConnectionState(
                    connected = preferences.appleMusicSignedIn,
                    checking = if (atLaunch) it.appleMusic.checking else checking,
                    storefront = appleMusicStorefront(),
                    ownDeveloperToken = appleMusicOwnDeveloperToken != null,
                    message = if (atLaunch) it.appleMusic.message else message,
                ),
            )
        }
    }

    /** What Settings says about Deezer: the profile kept, if any, and [message]. */
    private fun publishDeezerState(message: String? = null) {
        val preferences = mutableSettings.value.preferences
        mutableSettings.update {
            it.copy(
                deezer = DeezerConnectionState(
                    profileId = preferences.deezerProfileId,
                    found = preferences.deezerProfileId.isNotBlank(),
                    name = preferences.deezerProfileName,
                    message = message,
                ),
            )
        }
    }

    /** Loads the listener's own playlists from every provider whose session is configured. */
    fun refreshLibrary(force: Boolean = false) {
        refreshSharedPlaylists()
        val current = mutableLibrary.value
        // A forced reload -- the reload button, or an account just connected -- takes over from one already
        // under way instead of giving way to it. The one under way may have started before the account was
        // there, and would finish without it: Spotify connected while the library was loading was left out of
        // it until the listing went stale, five minutes later.
        if (current.loading && !force) return
        // Playlists change on the service too, so a listing that has sat around for a while is refetched when
        // the library is opened rather than staying as it was for the whole session.
        val stale = System.currentTimeMillis() - current.loadedAtMillis > LIBRARY_STALE_AFTER_MS
        if (!force && current.loaded && !stale) return
        libraryJob?.cancel()
        // Said here and not in the job: one replaced before it began would say it after the one that replaced it had
        // finished, and nothing was left to take it back.
        mutableLibrary.update { it.copy(loading = true, errorMessage = null) }
        libraryJob = scope.launch {
            val preferences = mutableSettings.value.preferences
            val needsSoundCloudName = preferences.soundCloudUsername.isBlank()
            // YouTube playlists come through the same session the site uses.
            val youTubeSession = youTubeSession()?.takeIf { it.sapisid != null }
            val youTube = youTubeSession?.let { session ->
                runCatching { youTubeMusic.playlists(session) }.takeIf { it.getOrNull()?.isNotEmpty() == true }
            }
            // SoundCloud's own listing is preferred over the public page: it says whether each playlist is
            // public and it includes private ones, neither of which a page listing can show.
            val soundCloudOwn = soundCloudOwnPlaylists()
            /*
             * Only ask for the profile name when it would actually help.
             *
             * The name is a way to find somebody's public sets without a session. When the session
             * itself answered -- which it just did, if this is not null -- the name buys nothing, and
             * asking for it above a list of the very playlists it would have fetched reads as though
             * the application cannot see what it is already showing.
             */
            val wantsSoundCloudName = needsSoundCloudName && soundCloudOwn == null
            val connected = providers.filter { provider ->
                provider.type != ProviderType.YOUTUBE_MUSIC &&
                    preferences.canListLibrary(provider.type) &&
                    !(provider.type == ProviderType.SOUNDCLOUD && soundCloudOwn != null)
            }
            if (connected.isEmpty() && youTube == null && soundCloudOwn == null) {
                // As below: a replaced listing found nothing because it was stopped, not because nothing is there.
                ensureActive()
                mutableLibrary.update {
                    it.copy(
                        loading = false,
                        loaded = true,
                        loadedAtMillis = System.currentTimeMillis(),
                        playlists = emptyList(),
                        needsSoundCloudUsername = wantsSoundCloudName,
                        errorMessage = if (needsSoundCloudName) {
                            null
                        } else {
                            t("Sign in with Google in Settings to see your YouTube playlists here.")
                        },
                    )
                }
                return@launch
            }
            val results = connected.map { provider ->
                async { provider.type to runCatching { provider.getLibraryPlaylists() } }
            }.awaitAll() + listOfNotNull(youTube?.let { ProviderType.YOUTUBE_MUSIC to it })
            // A Spotify sign-in Spotify refuses still lists the public playlists followed without one.
            val playlists = soundCloudOwn.orEmpty() + results.flatMap { (_, result) ->
                result.getOrNull() ?: (result.exceptionOrNull() as? SpotifyUnavailable)?.stillRead.orEmpty()
            }
            val failures = results.mapNotNull { (type, result) ->
                result.exceptionOrNull()?.let { error ->
                    val message = libraryFailureMessage(type, error).let { if (type == ProviderType.SPOTIFY) spotifyRefusal(it) else it }
                    // Named, since it may now sit above another service's playlists rather than in place of them.
                    val label = providerLabel(type.accountSlot() ?: type)
                    if (message.contains(label, ignoreCase = true)) message else "$label: $message"
                }
            } + spotifyPublic.refreshProblems().takeIf { connected.any { it.type == ProviderType.SPOTIFY } }.orEmpty()
            // The Spotify card says why as well, rather than going on reading "connected" over a library that
            // Spotify will not hand over.
            results.firstOrNull { (type, _) -> type == ProviderType.SPOTIFY }?.second?.exceptionOrNull()?.let { error ->
                publishSpotifyState(message = spotifyRefusal(libraryFailureMessage(ProviderType.SPOTIFY, error)))
            }
            // A client id of the listener's own saved but never connected is a half-finished setup, and it
            // otherwise ends in an empty library that explains nothing — the provider has no session to fail
            // with. Not connecting through Noctorium's own app is simply not using Spotify, and says nothing.
            val spotifyHalfWay = preferences.usesOwnSpotifyApp &&
                !withContext(Dispatchers.IO) { spotifyAccess.isConnected() }
            // A forced reload cancels this one, and every read above is wrapped in runCatching, which takes a
            // cancellation for an ordinary failure and carries on. Checked here, so a listing that was replaced
            // never lands on top of the one that replaced it.
            ensureActive()
            mutableLibrary.update {
                it.withRefreshedPlaylists(playlists).copy(
                    loading = false,
                    loaded = true,
                    loadedAtMillis = System.currentTimeMillis(),
                    needsSoundCloudUsername = wantsSoundCloudName,
                    // Said whether or not another service's playlists arrived. Shown only when nothing did, a
                    // Spotify that refused to be read sat silently behind a list of SoundCloud playlists, and
                    // the library looked as though Spotify had nothing in it.
                    errorMessage = failures.joinToString("\n").takeIf(String::isNotBlank)
                        ?: t("Connect Spotify under Settings › Spotify library to see your playlists here.")
                            .takeIf { spotifyHalfWay && playlists.isEmpty() },
                )
            }
            // Each followed public playlist as it was just read, and what went wrong with any that was not.
            publishSpotifyPublicState()
        }
    }

    /**
     * Loads a playlist in two passes: the flat listing appears immediately, then slices are fully resolved so
     * artwork and durations fill in while the listener can already read and play the playlist.
     */
    fun openPlaylist(playlist: Playlist) {
        playlistJob?.cancel()
        // An artist's page remembers where it was opened from -- Search's cards, a name under a song -- for Back to go
        // back to; any other page forgets it.
        // An album or playlist opened from an artist's page goes back to that page, as it was.
        val current = mutableLibrary.value
        artistBehind = if (!playlist.isArtistPage() && current.openPlaylist != null && current.openArtist != null) {
            current.openPlaylist to current.openArtist
        } else {
            null
        }
        if (playlist.isArtistPage()) artistOpenedFrom = mutableUi.value.destination.takeIf { it != Destination.LIBRARY }
        else if (artistBehind == null) artistOpenedFrom = null
        mutableLibrary.update {
            it.copy(
                openPlaylist = playlist,
                openArtist = if (playlist.isArtistPage()) {
                    ArtistDetails(
                        playlist.title, playlist.provider, picture = playlist.artworkUrl, pageUrl = artistPageUrl(playlist),
                        follow = followedArtistOf(playlist)?.let { artist -> KnownFollow(artist, followsReachAccount(artist.provider)) },
                    )
                } else {
                    null
                },
                openPlaylistLoading = true,
                openPlaylistError = null,
                openPlaylistEnriching = false,
            )
        }
        playlistJob = scope.launch {
            val provider = providers.firstOrNull { it.type == playlist.provider }
                ?: return@launch updateOpenPlaylist(playlist) {
                    it.copy(
                        openPlaylistLoading = false,
                        openPlaylistError = t("No provider for {0}", playlist.provider.displayName),
                    )
                }
            // yt-dlp reads a YouTube playlist with the same session cookies the sign-in produced. An artist opened by
            // name is found first: see artistTracks.
            val listed = runCatching {
                if (playlist.id.startsWith(ARTIST_NAMED)) artistTracks(playlist, provider)
                else provider.getPlaylistTracks(playlist)
            }
            val tracks = listed.getOrDefault(emptyList())
            updateOpenPlaylist(playlist) { state ->
                state.copy(
                    openPlaylist = state.openPlaylist?.copy(tracks = tracks),
                    openPlaylistLoading = false,
                    openPlaylistError = listed.exceptionOrNull()?.let { libraryFailureMessage(playlist.provider, it) },
                    openPlaylistEnriching = tracks.any { it.artworkUrl == null },
                )
            }
            // A followed public playlist read just now, or found not to be readable, says so in Settings.
            if (playlist.provider == ProviderType.SPOTIFY && spotifyPublic.isFollowed(playlist.id)) publishSpotifyPublicState()
            if (playlist.isArtistPage()) learnAboutArtist(playlist, tracks)
            if (tracks.none { it.artworkUrl == null }) return@launch
            resolveArtwork(playlist, provider, tracks)
        }
    }

    private suspend fun resolveArtwork(playlist: Playlist, provider: MusicProvider, tracks: List<Track>) {
        val total = tracks.size
        var start = 1
        while (start <= total) {
            val end = min(start + ARTWORK_SLICE - 1, total)
            // Only a slice with something missing is looked up. The rest cost a request and change nothing,
            // and now that a playlist is listed whole rather than cut at two hundred, that is most of them.
            val missing = tracks.subList(start - 1, end).any { it.artworkUrl == null }
            val resolved = if (!missing) null
            else runCatching { provider.resolvePlaylistTracks(playlist, start, end) }.getOrNull()
            if (!resolved.isNullOrEmpty()) {
                updateOpenPlaylist(playlist) { state ->
                    val open = state.openPlaylist ?: return@updateOpenPlaylist state
                    val merged = mergeResolvedTracks(open.tracks, resolved)
                    state.copy(
                        openPlaylist = open.copy(
                            tracks = merged,
                            artworkUrl = open.artworkUrl ?: merged.firstNotNullOfOrNull { it.artworkUrl },
                        ),
                        playlists = state.playlists.map { known ->
                            if (known.playlistKey == open.playlistKey && known.artworkUrl == null) {
                                known.copy(artworkUrl = merged.firstNotNullOfOrNull { it.artworkUrl })
                            } else known
                        },
                    )
                }
            }
            start = end + 1
        }
        updateOpenPlaylist(playlist) { it.copy(openPlaylistEnriching = false) }
    }

    /** Applies a change only while that playlist is still the open one, so stale slices cannot overwrite it. */
    private fun updateOpenPlaylist(playlist: Playlist, transform: (LibraryState) -> LibraryState) {
        mutableLibrary.update { state ->
            if (state.openPlaylist?.playlistKey != playlist.playlistKey) state else transform(state)
        }
    }

    // --- Liking on the provider itself ---

    /**
     * Likes or unlikes on the provider, not only inside Noctorium. The UI is moved first and rolled back if the
     * provider refuses, so the heart never claims something the account does not actually reflect for long.
     */
    fun toggleLike(track: Track) {
        val key = likeKey(track)
        if (key in mutableLikes.value.busyKeys) return
        if (track.provider == ProviderType.LOCAL) return likeMessage(t("Local files cannot be liked on a service."))
        if (track.provider == ProviderType.RADIO) return likeMessage(t("Radio stations cannot be liked on a service."))
        val liking = !mutableLikes.value.isLiked(track)
        if (liking) sound(app.noctorium.sound.UiSound.LIKE)
        scope.launch {
            mutableLikes.update { state ->
                state.copy(
                    busyKeys = state.busyKeys + key,
                    likedKeys = if (liking) state.likedKeys + key else state.likedKeys - key,
                    inLikes = if (liking) state.inLikes else state.inLikes - likesKey(track),
                    message = null,
                )
            }
            // Whatever was being checked about this heart is overtaken by the change just asked for.
            likeChecks.remove(key)?.cancel()
            // The service is asked even where it is not known to be signed in yet, as it is not just after opening.
            val asked = writeLike(track, liking)
            val onService = asked.outcome != LikeOutcome.NEEDS_TOKEN && asked.outcome != LikeOutcome.UNSUPPORTED_TRACK
            val result = if (onService) asked else likeHereAlone(track, liking)
            val unconfirmed = result.outcome == LikeOutcome.UNCONFIRMED
            // Remembered for a while, so the next read of the account's likes -- which can lag behind a change
            // by a minute or more -- does not take back a heart that was just given.
            if (result.succeeded || unconfirmed) {
                recentLikes[key] = RecentLike(liking, System.currentTimeMillis(), likesKey(track))
                editLikes { if (liking) it.liked(track) else it.unliked(setOf(likesKey(track))) }
            }
            mutableLikes.update { state ->
                val settled = state.copy(busyKeys = state.busyKeys - key, message = result.detail)
                when {
                    // What is liked in Noctorium alone is known by Likes, so that one taken out on another device goes here too.
                    !onService -> settled.copy(likedKeys = settled.likedKeys - key)
                    result.succeeded || unconfirmed -> settled
                    // Roll the heart back to what the account still says.
                    else -> settled.copy(
                        likedKeys = if (liking) settled.likedKeys - key else settled.likedKeys + key,
                        inLikes = likesIn(mutableLibrary.value.localPlaylists),
                    )
                }
            }
            if (result.outcome == LikeOutcome.TOKEN_REJECTED) {
                mutableLikes.update { state ->
                    when (track.provider) {
                        ProviderType.SOUNDCLOUD -> state.copy(soundCloudReady = false)
                        ProviderType.SPOTIFY -> state.copy(spotifyReady = false)

                        else -> state.copy(youTubeReady = false)
                    }
                }
            }
            ScrobbleLog.event(
                if (result.succeeded) "like_written" else "like_failed",
                mapOf(
                    "provider" to track.provider.name,
                    "outcome" to result.outcome.name,
                    "detail" to result.detail,
                ),
            )
            if (unconfirmed) confirmLike(track, liking) else if (result.succeeded && onService) refreshLikes()
        }
    }

    /** A like or unlike this device made, and when: kept until the account's own listing has caught up. */
    private data class RecentLike(val liked: Boolean, val atMillis: Long, /** What the song is in Likes. */ val inLikes: String)

    private val recentLikes = java.util.concurrent.ConcurrentHashMap<String, RecentLike>()

    /** The checks under way on likes SoundCloud never answered, so a new tap can call one off. */
    private val likeChecks = java.util.concurrent.ConcurrentHashMap<String, Job>()

    /** The recent writes still within their grace, as key to liked, with the old ones forgotten. */
    private fun recentLikeWrites(): Map<String, Boolean> {
        val cutoff = System.currentTimeMillis() - RECENT_LIKE_GRACE_MS
        recentLikes.entries.removeIf { it.value.atMillis < cutoff }
        return recentLikes.mapValues { it.value.liked }
    }

    /**
     * Finds out whether a like SoundCloud never answered was made after all.
     *
     * On the phone a like is sent through a page, and a page can be slow to hear back: SoundCloud had kept the
     * like, the answer came late, and the heart used to be taken back -- only to reappear once the app was
     * opened again. So the heart stays as asked while the account's likes are read a few times over a few
     * minutes, since the listing itself takes a moment to show a change. Seen, it stays; never seen, it is
     * taken back and the listener is told.
     */
    private fun confirmLike(track: Track, liking: Boolean) {
        val key = likeKey(track)
        likeChecks[key] = scope.launch {
            for (wait in LIKE_CHECK_DELAYS_MS) {
                delay(wait)
                val listed = soundCloudLikedIds() ?: continue
                val shown = key in listed.keys
                // A part of the listing can show a like, but cannot show that one is gone.
                if (shown == liking && (liking || listed.complete)) {
                    mutableLikes.update {
                        it.copy(message = if (liking) t("Liked on SoundCloud.") else t("Removed from your SoundCloud likes."))
                    }
                    likeChecks.remove(key)
                    return@launch
                }
            }
            recentLikes.remove(key)
            editLikes { if (liking) it.unliked(setOf(likesKey(track))) else it.liked(track) }
            mutableLikes.update { state ->
                state.copy(
                    likedKeys = if (liking) state.likedKeys - key else state.likedKeys + key,
                    message = if (liking) {
                        t("SoundCloud did not keep that like. Try again.")
                    } else {
                        t("SoundCloud still has that like. Try again.")
                    },
                )
            }
            likeChecks.remove(key)
        }
    }

    /** The account's SoundCloud likes as heart keys, or null when they could not be read at all. */
    private suspend fun soundCloudLikedIds(): ListedLikes? {
        val token = soundCloudToken()?.takeIf(String::isNotBlank) ?: return null
        val liked = likeClient.likedTrackIds(
            userId = soundCloudUserId(token).orEmpty(),
            token = token,
            clientId = soundCloudClientIds.clientId(),
            cookies = withContext(Dispatchers.IO) { soundCloudCookies() },
        )
        if (liked.status !in 200..299 && liked.ids.isEmpty()) return null
        return ListedLikes(liked.ids.mapTo(HashSet()) { "sc:$it" }, liked.complete)
    }

    private data class ListedLikes(val keys: Set<String>, val complete: Boolean)

    /** On signing out of a service: its recent writes mean nothing any more, and its checks stop. */
    private fun forgetLikeWrites(prefix: String) {
        recentLikes.keys.removeIf { it.startsWith(prefix) }
        likeChecks.entries.removeIf { (key, check) -> key.startsWith(prefix).also { if (it) check.cancel() } }
    }

    // --- Likes, Noctorium's own: see NoctoriumLikes ---

    /** A song liked where there is no account to like it on: in Likes, and said so. */
    private fun likeHereAlone(track: Track, liking: Boolean): LikeResult = LikeResult(
        if (liking) LikeOutcome.LIKED else LikeOutcome.UNLIKED,
        when {
            liking -> t("Added to Likes in Noctorium.")
            // It may be liked there too, where another device of the listener's is signed in and would bring it back.
            track.provider == ProviderType.SOUNDCLOUD || track.provider == ProviderType.YOUTUBE_MUSIC || track.provider == ProviderType.YOUTUBE_VIDEO ->
                t("Removed from Likes. Sign in to {0} here to take it out of your likes there too.", track.provider.displayName)
            else -> t("Removed from Likes.")
        },
    )

    private fun likesIn(playlists: List<LocalPlaylist>): Set<String> = playlists.firstOrNull { it.isLikes }?.likes?.at?.keys.orEmpty()

    /** Changes Likes, which is made the first time there is something for it. */
    private fun editLikes(change: (LocalPlaylist) -> LocalPlaylist) = synchronized(playlistEdits) {
        val playlists = mutableLibrary.value.localPlaylists
        val before = playlists.firstOrNull { it.isLikes }
        val after = change(before ?: emptyLikes())
        if (after === before || (before == null && after.tracks.isEmpty())) return@synchronized
        persistPlaylists(if (before == null) listOf(after) + playlists else playlists.map { if (it.isLikes) after else it })
    }

    private val seenLikes = SeenLikesStore()
    @Volatile
    private var likesReadAt = 0L
    private val readingLikes = kotlinx.coroutines.sync.Mutex()

    /**
     * Brings Likes up to date with YouTube Music and SoundCloud: the songs, and not only which hearts are on. [all] reads
     * the lists to the end, which is what a song unliked there is told by; otherwise only the latest, for what is new.
     */
    suspend fun readServiceLikes(all: Boolean = true) {
        readingLikes.withLock {
            if (all) likesReadAt = System.currentTimeMillis()
            val most = if (all) ALL_LIKES else LATEST_LIKES
            soundCloudToken()?.takeIf(String::isNotBlank)?.let { token ->
                takeLikes("SOUNDCLOUD", soundCloudUserId(token).orEmpty()) { soundCloudAccount.likesListed(token, most) }
            }
            youTubeSession()?.takeIf { it.sapisid != null }?.let { session ->
                takeLikes("YOUTUBE_MUSIC", "${session.pageId.orEmpty()}/${session.authUser}") {
                    youTubeMusic.playlistPage("LM", most, session)?.let { ServiceLikes(it.tracks, it.complete) }
                }
            }
        }
    }

    private suspend fun takeLikes(service: String, account: String, read: suspend () -> ServiceLikes?) {
        val listed = try {
            read()
        } catch (stopped: kotlinx.coroutines.CancellationException) {
            throw stopped
        } catch (failure: Exception) {
            null
        } ?: return
        recentLikeWrites() // forgets the old ones
        val recent = recentLikes.values.associate { it.inLikes to it.liked }
        val before = seenLikes.load(service)
        var seen = before
        editLikes { likes -> likes.withService(listed, account, before, recent).let { (now, then) -> seen = then; now } }
        seen?.takeIf { it != before }?.let { seenLikes.save(service, it) }
        ScrobbleLog.event("likes_read", mapOf("provider" to service, "count" to listed.tracks.size, "complete" to listed.complete))
    }

    /** The whole lists when Noctorium opens and twice a day, and every half hour what is new. */
    private fun keepReadingLikes() {
        scope.launch {
            var round = 0
            while (true) {
                runCatching { readServiceLikes(all = round % FULL_LIKES_EVERY == 0) }
                round++
                delay(LIKES_LOOK_MS)
            }
        }
    }

    private suspend fun writeLike(track: Track, liking: Boolean): LikeResult = when (track.provider) {
        ProviderType.SOUNDCLOUD -> {
            val token = soundCloudToken()
            if (token.isNullOrBlank()) {
                LikeResult(LikeOutcome.NEEDS_TOKEN, t("Sign in to SoundCloud in Settings before liking tracks."))
            } else {
                val first = soundCloudLike(track, token, liking)
                // A refused token is usually one that has run out since it was read -- they last an hour --
                // so the session is renewed and the write tried once more rather than reported as a failure.
                if (first.outcome != LikeOutcome.TOKEN_REJECTED) {
                    first
                } else {
                    val fresh = soundCloudToken(forceRenewal = true)
                    if (fresh.isNullOrBlank() || fresh == token) first else soundCloudLike(track, fresh, liking)
                }
            }
        }
        ProviderType.YOUTUBE_MUSIC, ProviderType.YOUTUBE_VIDEO -> {
            val session = youTubeSession()
            if (session?.sapisid == null) {
                LikeResult(
                    LikeOutcome.NEEDS_TOKEN,
                    t("Sign in to YouTube Music in Settings before liking YouTube tracks."),
                )
            } else {
                youTubeMusic.setLiked(track.id, liking, session)
            }
        }
        // Into Spotify's Liked Songs, or out of it.
        ProviderType.SPOTIFY -> if (!SpotifyDataExport.isSpotifyId(track.id)) {
            LikeResult(
                LikeOutcome.UNSUPPORTED_TRACK,
                t("This song came from Spotify's data download without its Spotify address, so it cannot be liked on Spotify."),
            )
        } else when (val token = spotifyAccessToken()) {
            null -> LikeResult(LikeOutcome.NEEDS_TOKEN, t("Connect Spotify in Settings before liking Spotify songs."))
            else -> when (val saved = spotifyClient.setSaved(track.id, liking, token)) {
                is SpotifyRead.Ok -> LikeResult(
                    if (liking) LikeOutcome.LIKED else LikeOutcome.UNLIKED,
                    if (liking) t("Added to your Liked Songs on Spotify.") else t("Removed from your Liked Songs on Spotify."),
                )
                is SpotifyRead.Unauthorized -> LikeResult(LikeOutcome.TOKEN_REJECTED, saved.detail)
                is SpotifyRead.Failed -> LikeResult(LikeOutcome.FAILED, spotifyRefusal(saved.detail))
            }
        }

        // Nothing to like them on: [toggleLike] puts them in Likes alone.
        ProviderType.BANDCAMP, ProviderType.APPLE_MUSIC, ProviderType.DEEZER, ProviderType.TIDAL ->
            LikeResult(LikeOutcome.UNSUPPORTED_TRACK, t("Noctorium cannot like songs on {0}.", track.provider.displayName))
        ProviderType.LOCAL -> LikeResult(LikeOutcome.UNSUPPORTED_TRACK, t("Local files cannot be liked."))
        ProviderType.RADIO -> LikeResult(LikeOutcome.UNSUPPORTED_TRACK, t("Radio stations cannot be liked."))
    }

    /**
     * The account id SoundCloud addresses a like by.
     *
     * Both shapes of token carry it and [SoundCloudToken.userIdFrom] reads either, so this is the third
     * route and rarely taken -- but it is the one that saved the day when only the dash-separated shape
     * was understood and every like failed before a request was made, saying the account id could not be
     * read, on a session that was working perfectly.
     *
     * Kept once found. Liking is the one thing somebody does over and over, and the account is not going
     * to become a different account.
     */
    @Volatile
    private var knownSoundCloudUserId: String? = null

    private suspend fun soundCloudUserId(token: String): String? {
        SoundCloudToken.userIdFrom(token)?.let { return it }
        knownSoundCloudUserId?.let { return it }
        return soundCloudAccount.profile(token)?.id?.also { knownSoundCloudUserId = it }
    }

    private suspend fun soundCloudLike(track: Track, token: String, liking: Boolean): LikeResult {
        val clientId = soundCloudClientIds.clientId()
        return likeClient.setLiked(
            // The desktop's backend gives a numeric id; the phone's gives the permalink the page carries,
            // and only SoundCloud can turn one into the other.
            trackId = track.id.takeIf { it.all(Char::isDigit) }
                ?: soundCloudAccount.trackId(track.sourceUrl, token, clientId).orEmpty(),
            userId = soundCloudUserId(token).orEmpty(),
            token = token,
            clientId = clientId,
            liked = liking,
            cookies = withContext(Dispatchers.IO) { soundCloudCookies() },
        )
    }

    /**
     * The session YouTube Music calls need: the page identifiers plus every cookie for the account, since
     * Google signs a request from several of them together rather than from one token.
     */
    /**
     * Songs for a query, straight from YouTube Music's own search.
     *
     * It runs signed out as readily as signed in, because the identifiers the interface needs are published
     * on the page itself; a session only makes the results personal. Returning nothing sends the caller back
     * to the yt-dlp listing.
     */
    private suspend fun youTubeSongSearch(query: String, limit: Int): List<Track> {
        val keys = innertubeKeys.keys() ?: return emptyList()
        val session = youTubeSession() ?: YouTubeSession(keys, null)
        return youTubeMusic.searchSongs(query, limit, session)
    }

    /**
     * One of the account's own playlists, read through YouTube Music.
     *
     * Needs a real session rather than the signed-out fallback [youTubeSongSearch] accepts: a playlist
     * belongs to somebody, and browsing Liked Music without saying who is asking returns nothing.
     */
    /**
     * YouTube Music's own home page, for whoever is signed in.
     *
     * Needs a real session: signed out, the page is the same generic thing for everybody, which is no
     * better than the fixed searches it would be replacing.
     */
    private suspend fun youTubeHomeRows(): List<HomeSection>? {
        val session = youTubeSession()?.takeIf { it.sapisid != null } ?: return null
        return youTubeMusic.homeSections(session)?.mapIndexed { index, shelf ->
            HomeSection(
                id = "${ProviderType.YOUTUBE_MUSIC.name}:home:$index",
                title = shelf.title,
                subtitle = t("On YouTube Music"),
                provider = ProviderType.YOUTUBE_MUSIC,
                tracks = shelf.tracks,
                playlists = shelf.playlists,
            )
        }
    }

    private suspend fun youTubePlaylistTracks(playlist: Playlist, limit: Int): List<Track>? {
        // Null rather than empty: no session is "cannot answer", and the caller should try the backend.
        val session = youTubeSession()?.takeIf { it.sapisid != null } ?: return null
        // The `list=` it is addressed by is what YouTube Music browses it under.
        val id = playlist.sourceUrl?.substringAfter("list=", "")?.substringBefore('&')
            ?.takeIf(String::isNotBlank)
            ?: playlist.id.takeIf(String::isNotBlank)
            ?: return null
        val page = youTubeMusic.playlistPage(id, limit, session) ?: return null
        // Whose it is and who can see it, which the page that lists the songs is the only place to say.
        // On the screen before the songs are, so the controls arrive with them rather than after.
        page.details?.let { details ->
            mutableLibrary.update { it.withPlaylistDetails(playlist.playlistKey, details) }
        }
        return page.tracks
    }

    /**
     * SoundCloud's likes and sets, read through SoundCloud's own API rather than the extractor.
     *
     * A likes page is not a playlist as far as NewPipe is concerned, and a private set's address ends in
     * its secret, which NewPipe does not expect either; both are refused before any request is made, "URL
     * not accepted". So SoundCloud is asked directly: the likes with the session, a set through the secret
     * its address carries, if it has one.
     *
     * Public sets come this way too. The extractor was thought to handle them, but it reads only the first
     * page, and for a set that is just the handful SoundCloud sends in full -- on the phone a set of four
     * hundred opened as four tracks. Paging it costs a request per fifteen tracks, fifteen seconds for that
     * set, where the API asks for fifty at a time and has the artwork already: three seconds. A null still
     * falls back to the extractor.
     */
    private suspend fun soundCloudPlaylistTracks(playlist: Playlist, limit: Int): List<Track>? {
        val url = playlist.sourceUrl ?: return null
        if (url.endsWith("/likes")) return soundCloudAccount.likes(soundCloudToken() ?: return null, limit)
        return soundCloudAccount.playlistTracks(url, soundCloudToken().orEmpty(), soundCloudClientIds.clientId(), limit)
    }

    /**
     * An address for a private SoundCloud track, which a backend's own extractor may refuse.
     *
     * Handed to the backend at construction by the platforms that need it; null for a public track, so the
     * backend's usual way is taken for everything else.
     */
    suspend fun soundCloudPrivateStream(trackUrl: String): String? {
        if (secretOf(trackUrl) == null) return null
        return soundCloudAccount.streamAddress(trackUrl, soundCloudToken().orEmpty(), soundCloudClientIds.clientId())
    }

    private suspend fun youTubeSession(): YouTubeSession? {
        // The cookies are checked first because reading the page identifiers costs a download of the whole
        // YouTube Music page; without a session there is nothing that download could be used for.
        val file = mutableSettings.value.preferences.youtubeCookies.cookieFile.takeIf(String::isNotBlank)
            ?: return null
        val header = withContext(Dispatchers.IO) { cookieHeaderFor(Path.of(file), "youtube.com") }
            ?: return null
        val keys = innertubeKeys.keys() ?: return null
        val preferences = mutableSettings.value.preferences
        return YouTubeSession(
            keys,
            header,
            preferences.youtubePageId,
            preferences.youtubeAuthUser,
            preferences.youtubeUserAgent.ifBlank { null },
        )
    }

    /** Session cookies from the exported jar, which carry the browser's bot-protection clearance. */
    private fun soundCloudCookies(): String? = soundCloudCookieFile()?.let { soundCloudCookieHeader(it) }

    /** Reads each connected account's likes so hearts reflect the services rather than only this session. */
    fun refreshLikes() {
        scope.launch {
            // One call for the whole liked set, rather than listing two hundred tracks through yt-dlp.
            val token = soundCloudToken()
            if (!token.isNullOrBlank()) {
                val liked = likeClient.likedTrackIds(
                    userId = soundCloudUserId(token).orEmpty(),
                    token = token,
                    clientId = soundCloudClientIds.clientId(),
                    cookies = withContext(Dispatchers.IO) { soundCloudCookies() },
                )
                ScrobbleLog.event(
                    "likes_synced",
                    mapOf(
                        "provider" to "SOUNDCLOUD",
                        "status" to liked.status,
                        "count" to liked.ids.size,
                        "sample" to liked.sample,
                    ),
                )
                if (liked.ids.isNotEmpty()) {
                    val keys = liked.ids.map { "sc:$it" }.toSet()
                    val recent = recentLikeWrites()
                    mutableLikes.update { state ->
                        state.copy(likedKeys = mergeLikes(state.likedKeys, "sc:", keys, liked.complete, recent))
                    }
                }
            }
            // The same for YouTube, read from the liked-songs shelf its own player uses.
            youTubeSession()?.takeIf { it.sapisid != null }?.let { session ->
                val liked = youTubeMusic.likedVideoIds(session)
                ScrobbleLog.event(
                    "likes_synced",
                    mapOf(
                        "provider" to "YOUTUBE_MUSIC",
                        "status" to liked.status,
                        "count" to liked.ids.size,
                        // Which listing answered, and a few of the ids it gave, so a set that loads but
                        // never matches a heart can be compared against the tracks on screen.
                        "source" to liked.source,
                        "ids" to liked.ids.take(3).joinToString(","),
                        "sample" to liked.sample,
                    ),
                )
                if (liked.ids.isNotEmpty()) {
                    val keys = liked.ids.map { "yt:$it" }.toSet()
                    val recent = recentLikeWrites()
                    mutableLikes.update { state ->
                        state.copy(likedKeys = mergeLikes(state.likedKeys, "yt:", keys, liked.complete, recent))
                    }
                }
            }

            // And Spotify's Liked Songs, read up to a limit: a library of ten thousand is two hundred pages,
            // and the hearts that matter are on the songs liked lately.
            spotifyAccessToken()?.let { token ->
                val liked = spotifyClient.likedSongs(token, SPOTIFY_HEARTS)
                liked.valueOrNull()?.let { songs ->
                    val keys = songs.map { "spotify:${it.id}" }.toSet()
                    val recent = recentLikeWrites()
                    mutableLikes.update { state ->
                        state.copy(likedKeys = mergeLikes(state.likedKeys, "spotify:", keys, songs.size < SPOTIFY_HEARTS, recent))
                    }
                }
            }

        }
    }

    /**
     * Lifts the SoundCloud session token out of the configured cookie source and stores it encrypted, which is
     * what lets Noctorium write likes at all. Only that one cookie is kept; any temporary jar is deleted.
     */
    fun connectSoundCloudLiking() {
        scope.launch(Dispatchers.IO) {
            val source = mutableSettings.value.preferences.soundCloudCookies
            if (!source.isConfigured) {
                return@launch likeMessage(t("Connect a SoundCloud browser session or cookies.txt first."))
            }
            val token = runCatching { readSoundCloudToken(source) }.getOrNull()
            if (token.isNullOrBlank()) {
                mutableLikes.update { it.copy(soundCloudReady = false) }
                return@launch likeMessage(
                    t("No SoundCloud session token found in {0}. Sign in to SoundCloud in that browser, then try again.", source.describe()),
                )
            }
            // A fresh session, so whatever was refused before no longer applies.
            soundCloudSessionEnded = false
            soundCloudRefreshTokenFromSession()?.let {
                runCatching { credentials.put(SOUNDCLOUD_REFRESH_TOKEN, it) }
            }
            runCatching { credentials.put(SOUNDCLOUD_TOKEN, token) }
                .onSuccess {
                    mutableLikes.update { it.copy(soundCloudReady = true) }
                    likeMessage(t("Liking is connected. Noctorium can now like tracks on your SoundCloud account."))
                    refreshLikes()
                }
                .onFailure { likeMessage(t("Could not store the token securely: {0}", it.message?.take(120))) }
        }
    }

    /**
     * Records a session captured by the in-app SoundCloud sign-in. The exported cookie file becomes the source
     * yt-dlp reads, and the session token is what authorises likes, so one sign-in covers both.
     */
    /** Records a YouTube session captured by the in-app sign-in, which replaces the OAuth client entirely. */
    fun completeYouTubeSignIn(cookieFilePath: String, userAgent: String? = null) {
        val source = CookieSource.ofFile(cookieFilePath).copy(verifiedAtEpochSeconds = Instant.now().epochSecond)
        // What the sign-in browser called itself, kept so every later request says the same.
        updatePreferences { copy(youtubeCookies = source, youtubeUserAgent = userAgent?.takeIf(String::isNotBlank) ?: youtubeUserAgent) }
        updateAccountState(
            ProviderType.YOUTUBE_MUSIC,
            AccountConnectionState(AccountConnectionStatus.CONNECTED, t("Signed in inside Noctorium.")),
        )
        scope.launch {
            val ready = youTubeSession()?.sapisid != null
            mutableLikes.update { it.copy(youTubeReady = ready) }
            likeMessage(
                if (ready) t("YouTube Music sign-in complete.")
                else t("Signed in, but no Google session cookie was found. Try signing in again."),
            )
            if (ready) {
                mutableLibrary.update { it.copy(loaded = false) }
                refreshLibrary(force = true)
            }
        }
    }

    fun completeSoundCloudSignIn(cookieFilePath: String, oauthToken: String?, permalink: String? = null) {
        val source = CookieSource.ofFile(cookieFilePath).copy(verifiedAtEpochSeconds = Instant.now().epochSecond)
        updatePreferences { copy(soundCloudCookies = source) }
        updateAccountState(
            ProviderType.SOUNDCLOUD,
            AccountConnectionState(AccountConnectionStatus.CONNECTED, t("Signed in inside Noctorium.")),
        )
        mutableLibrary.update { it.copy(loaded = false) }
        likeMessage(t("SoundCloud sign-in complete. Playback and liking both use this session now."))

        // One coroutine, in order, because the second half needs what the first half writes. Storing the
        // token and then going to look for it were two independent launches, and the look ran first: it
        // read a credential that was not there yet, found no token, and gave up without a word. Every
        // machine part worked; they simply ran in the wrong order.
        scope.launch {
            if (!oauthToken.isNullOrBlank()) {
                withContext(Dispatchers.IO) { runCatching { credentials.put(SOUNDCLOUD_TOKEN, oauthToken) } }
                    .onSuccess { mutableLikes.update { it.copy(soundCloudReady = true) } }
            }
            // Kept from the same jar as the token, one line away from it, and never read before. Without
            // it the session was good for an hour and then looked like a sign-out that nobody performed.
            withContext(Dispatchers.IO) {
                // A fresh session, so whatever was refused before no longer applies.
                soundCloudSessionEnded = false
                soundCloudRefreshTokenFromSession()?.let {
                    runCatching { credentials.put(SOUNDCLOUD_REFRESH_TOKEN, it) }
                }
            }
            // The browser may already have revealed the profile during sign-in; otherwise go and ask.
            if (!permalink.isNullOrBlank()) {
                adoptSoundCloudProfile(permalink, permalink)
            } else {
                detectSoundCloudProfile(announce = false)
            }
            refreshLikes()
        }
    }

    /**
     * Asks SoundCloud which account the stored session belongs to and remembers the profile name, which is what
     * lets the library and the personalised home rows load without any typing.
     */
    /**
     * The oauth_token out of the saved SoundCloud session, whichever host it was set on.
     *
     * No domain is named on purpose: a desktop sign-in leaves it on soundcloud.com and a phone's on
     * m.soundcloud.com, and the token is the same token either way.
     */
    /**
     * The SoundCloud token, from wherever it survives.
     *
     * The credential is the fast path and the saved session is the durable one. They come apart more
     * often than they should -- an older sign-in, or one where reading the token failed -- and every
     * caller wants the same answer, so they all ask here rather than each remembering to look twice.
     */
    private suspend fun soundCloudToken(forceRenewal: Boolean = false): String? = soundCloudTokenLock.withLock {
        // The cookie jar is never edited, so the dead token stays readable in it for as long as the file
        // lives. Without this, a refused renewal would be forgotten by the next read, which would find
        // that token again, fail to renew it -- the refresh token is gone by then -- and report the
        // account as connected.
        if (soundCloudSessionEnded) return@withLock null
        val stored = withContext(Dispatchers.IO) {
            runCatching { credentials.get(SOUNDCLOUD_TOKEN) }.getOrNull().takeUnless { it.isNullOrBlank() }
                ?: soundCloudTokenFromSession()
        }
        if (stored != null && !forceRenewal && !SoundCloudToken.hasExpired(stored)) return@withLock stored
        when (val renewal = renewSoundCloudToken(stored)) {
            is SoundCloudRefreshResult.Renewed -> renewal.session.accessToken
            // Nothing survives a refusal. Handing the old token back would have every caller make a
            // request that can only be refused, and leave the account looking connected while it is not.
            SoundCloudRefreshResult.Rejected -> null
            // Nothing was learned. Expired here is a deduction from a clock, and a token SoundCloud may
            // still honour beats none at all.
            SoundCloudRefreshResult.Unavailable -> stored
        }
    }

    /**
     * Trades the spent token for a fresh one, and remembers both halves of the reply.
     *
     * The refresh token rotates -- SoundCloud invalidates the one just used -- so the new one has to be
     * stored, and this runs under [soundCloudTokenLock] so two readers cannot spend the same one twice.
     */
    private suspend fun renewSoundCloudToken(spent: String?): SoundCloudRefreshResult {
        val refreshToken = withContext(Dispatchers.IO) {
            runCatching { credentials.get(SOUNDCLOUD_REFRESH_TOKEN) }.getOrNull().takeUnless { it.isNullOrBlank() }
                ?: soundCloudRefreshTokenFromSession()
        } ?: return SoundCloudRefreshResult.Unavailable
        // The client the refresh token belongs to, named by the token it came with rather than written
        // down here: a sign-in through a different one would be refused by a constant.
        val clientId = spent?.let { SoundCloudToken.clientIdFrom(it) }
            ?: return SoundCloudRefreshResult.Unavailable

        val result = soundCloudRefresh.refresh(refreshToken, clientId)
        when (result) {
            is SoundCloudRefreshResult.Renewed -> {
                withContext(Dispatchers.IO) {
                    runCatching { credentials.put(SOUNDCLOUD_TOKEN, result.session.accessToken) }
                    result.session.refreshToken?.let {
                        runCatching { credentials.put(SOUNDCLOUD_REFRESH_TOKEN, it) }
                    }
                }
                mutableLikes.update { it.copy(soundCloudReady = true) }
            }
            // Spent for good. Clearing both is what stops every later read retrying a refusal, and saying
            // so once is the difference between "sign in again" and a day of things quietly not working.
            SoundCloudRefreshResult.Rejected -> {
                withContext(Dispatchers.IO) {
                    runCatching { credentials.remove(SOUNDCLOUD_TOKEN) }
                    runCatching { credentials.remove(SOUNDCLOUD_REFRESH_TOKEN) }
                }
                soundCloudSessionEnded = true
                mutableLikes.update { it.copy(soundCloudReady = false) }
                likeMessage(t("Your SoundCloud session has ended. Sign in again in Settings."))
            }
            SoundCloudRefreshResult.Unavailable -> Unit
        }
        return result
    }

    private fun soundCloudTokenFromSession(): String? =
        soundCloudCookieFile()?.let { SoundCloudToken.fromCookieFile(it) }

    private fun soundCloudRefreshTokenFromSession(): String? =
        soundCloudCookieFile()?.let { SoundCloudToken.refreshTokenFromCookieFile(it) }

    private fun soundCloudCookieFile(): Path? =
        mutableSettings.value.preferences.soundCloudCookies.cookieFile
            .takeIf(String::isNotBlank)
            ?.let { Path.of(it) }

    fun detectSoundCloudProfile(announce: Boolean = true) {
        scope.launch {
            val token = soundCloudToken()
            if (token.isNullOrBlank()) {
                if (announce) likeMessage(t("Sign in to SoundCloud first so Noctorium has a session to ask about."))
                return@launch
            }
            // Three independent routes, cheapest and most direct first. Whichever answers, we only need one.
            val viaApi = soundCloudAccount.profile(token)
            val resolved = viaApi?.permalink
                ?: SoundCloudToken.userIdFrom(token)?.let { id -> ytDlp.resolveSoundCloudPermalink(id) }

            if (resolved == null) {
                if (announce) {
                    val id = SoundCloudToken.userIdFrom(token)
                    likeMessage(
                        if (id != null) {
                            t("SoundCloud would not name account {0}. Enter your profile name — the last part of your profile link — below.", id)
                        } else {
                            t("Could not work out your profile from this session. Enter your profile name below.")
                        },
                    )
                }
                return@launch
            }
            adoptSoundCloudProfile(resolved, viaApi?.displayName ?: resolved)
        }
    }

    /** Records a discovered profile name and reloads everything that depends on it. */
    private fun adoptSoundCloudProfile(permalink: String, displayName: String) {
        if (mutableSettings.value.preferences.soundCloudUsername == permalink) return
        updatePreferences { copy(soundCloudUsername = permalink) }
        mutableLibrary.update { it.copy(loaded = false, needsSoundCloudUsername = false) }
        likeMessage(t("Signed in as {0} ({1}). Your playlists and feed are loading.", displayName, permalink))
        refreshLibrary(force = true)
        refreshHome()
    }

    /** Directory Noctorium keeps its own files in, used for the embedded browser cache and exported session. */
    fun dataDirectory(): Path? = SettingsRepository.defaultSettingsPath()?.parent

    fun disconnectSoundCloudLiking() {
        runCatching { credentials.remove(SOUNDCLOUD_TOKEN) }
        runCatching { credentials.remove(SOUNDCLOUD_REFRESH_TOKEN) }
        forgetLikeWrites("sc:")
        mutableLikes.update { state ->
            state.copy(
                soundCloudReady = false,
                likedKeys = state.likedKeys.filterNot { it.startsWith("sc:") }.toSet(),
            )
        }
        likeMessage(t("Liking disconnected. Noctorium will not write to your SoundCloud account."))
    }

    fun clearLikeMessage() = mutableLikes.update { it.copy(message = null) }

    private fun likeMessage(message: String) = mutableLikes.update { it.copy(message = message) }

    private suspend fun readSoundCloudToken(source: CookieSource): String? {
        source.cookieFile.takeIf(String::isNotBlank)?.let { file ->
            return SoundCloudToken.fromCookieFile(Path.of(file))
        }
        val jar = Files.createTempFile("noctorium-session", ".txt")
        return try {
            if (!ytDlp.exportCookies(ProviderType.SOUNDCLOUD, jar)) null
            else SoundCloudToken.fromCookieFile(jar)
        } finally {
            runCatching { Files.deleteIfExists(jar) }
        }
    }

    /** The channels this Google account owns, so a brand channel can be used instead of the default one. */
    fun loadYouTubeChannels() {
        scope.launch {
            val session = youTubeSession()
            if (session?.sapisid == null) {
                return@launch likeMessage(t("Sign in to YouTube Music first."))
            }
            val channels = youTubeMusic.channels(session)
            mutableLikes.update { it.copy(youTubeChannels = channels) }
            if (channels.isEmpty()) {
                likeMessage(t("YouTube did not list any channels for this account."))
            }
        }
    }

    /** Switches which channel Noctorium acts as; every later call carries it. */
    fun setYouTubeChannel(channel: YouTubeChannel) {
        updatePreferences {
            copy(
                youtubePageId = channel.pageId,
                youtubeChannelName = channel.name,
                youtubeAuthUser = channel.authUser,
                youtubeChannelPhoto = channel.photoUrl.orEmpty(),
            )
        }
        mutableLibrary.update { it.copy(loaded = false) }
        likeMessage(t("Now acting as {0} on YouTube Music.", channel.name))
        refreshLikes()
        refreshLibrary(force = true)
    }

    // --- YouTube Music: staying signed in, a sign-in from the phone, history, following, order ---

    /**
     * Asks YouTube whether the saved session still works, renews it when it has only gone stale, and says
     * so plainly when it cannot be renewed.
     *
     * A stale session is not refused: it is answered as somebody signed out, so the only sign is the flag
     * [YouTubeMusicClient.signInState] reads. Before this, a session could be dead for days while Settings
     * went on saying "signed in" and every like and playlist quietly came back empty.
     */
    fun checkYouTubeSignIn() {
        scope.launch { verifyYouTubeSignIn() }
    }

    private suspend fun verifyYouTubeSignIn(): YouTubeSignIn {
        val file = mutableSettings.value.preferences.youtubeCookies.cookieFile.takeIf(String::isNotBlank)
            ?: return YouTubeSignIn.SIGNED_OUT
        val session = youTubeSession() ?: return YouTubeSignIn.UNKNOWN
        var state = youTubeMusic.signInState(session)
        var renewed = false
        if (state == YouTubeSignIn.SIGNED_OUT && youTubeRefresh.refresh(Path.of(file), mutableSettings.value.preferences.youtubeUserAgent)) {
            renewed = true
            state = youTubeSession()?.let { youTubeMusic.signInState(it) } ?: YouTubeSignIn.UNKNOWN
        }
        ScrobbleLog.event(
            "youtube_sign_in_checked",
            mapOf(
                "state" to state.name,
                // Whether the renewal wrote anything, which is not the same as having worked: the state says that.
                "renewalWrote" to renewed,
                "trip" to youTubeRefresh.lastTrip.joinToString(" > ").take(1_500),
            ),
        )
        when (state) {
            YouTubeSignIn.SIGNED_IN -> {
                updatePreferences {
                    copy(youtubeCookies = youtubeCookies.copy(verifiedAtEpochSeconds = Instant.now().epochSecond))
                }
                val channel = mutableSettings.value.preferences.youtubeChannelName.takeIf(String::isNotBlank)
                updateAccountState(
                    ProviderType.YOUTUBE_MUSIC,
                    AccountConnectionState(
                        AccountConnectionStatus.CONNECTED,
                        (if (channel != null) t("Signed in as {0}", channel) else t("Signed in")) +
                            (if (renewed) t(" — the session was renewed just now.") else "."),
                    ),
                )
                mutableLikes.update { it.copy(youTubeReady = true) }
                if (renewed) refreshLibrary(force = true)
            }
            YouTubeSignIn.SIGNED_OUT -> {
                updateAccountState(
                    ProviderType.YOUTUBE_MUSIC,
                    AccountConnectionState(
                        AccountConnectionStatus.ERROR,
                        t("Your YouTube Music sign-in has expired."),
                        t("Sign in again to keep your likes, playlists and history working."),
                    ),
                )
                mutableLikes.update { it.copy(youTubeReady = false) }
            }
            YouTubeSignIn.UNKNOWN -> Unit
        }
        return state
    }

    /** A check shortly after launch, and every few hours after, so a lapse is found before somebody does. */
    private fun observeYouTubeSignIn() {
        scope.launch {
            delay(SIGN_IN_CHECK_AFTER_LAUNCH_MS)
            while (true) {
                if (mutableSettings.value.preferences.youtubeCookies.isConfigured) verifyYouTubeSignIn()
                delay(SIGN_IN_CHECK_EVERY_MS)
            }
        }
    }

    /**
     * Files each YouTube song in the account's YouTube Music history, once it has really been listened to.
     *
     * Five seconds of playing first, so a skip past something is not counted as a listen, and once per play:
     * pausing and carrying on is the same play, and a repeat is a new one, as the loop counter says.
     */
    private fun observeYouTubeHistory() {
        scope.launch {
            var lastRecorded: String? = null
            playback
                .map { state ->
                    state.track
                        ?.takeIf { state.status == PlaybackStatus.PLAYING && it.provider in YOUTUBE_PROVIDERS }
                        ?.let { "${it.queueKey}#${state.loops}" to it }
                }
                .distinctUntilChanged { old, new -> old?.first == new?.first }
                .collectLatest { entry ->
                    val (key, track) = entry ?: return@collectLatest
                    if (key == lastRecorded) return@collectLatest
                    delay(HISTORY_AFTER_MS)
                    if (!mutableSettings.value.preferences.youtubeHistory) return@collectLatest
                    val session = youTubeSession()?.takeIf { it.sapisid != null } ?: return@collectLatest
                    lastRecorded = key
                    val recorded = youTubeMusic.recordPlay(track.id, session)
                    ScrobbleLog.event("youtube_history", mapOf("track" to track.queueKey, "recorded" to recorded))
                }
        }
    }

    fun setYouTubeHistory(enabled: Boolean) = updatePreferences { copy(youtubeHistory = enabled) }

    private fun observeArtistFollow() {
        scope.launch {
            playback
                .map { it.track?.takeIf { track -> track.provider in YOUTUBE_PROVIDERS || track.provider == ProviderType.SOUNDCLOUD } }
                .distinctUntilChanged { old, new -> old?.queueKey == new?.queueKey }
                .collectLatest { track ->
                    playingFollow.value = null
                    val page = track?.artists?.firstOrNull()?.let { artistPageOf(it, track) } ?: return@collectLatest
                    val artist = followedArtistOf(page) ?: return@collectLatest
                    if (artist.provider == ProviderType.SOUNDCLOUD) {
                        val reaches = followsReachAccount(artist.provider)
                        playingFollow.value = KnownFollow(artist, reaches)
                        if (!reaches || artist.page == null) return@collectLatest
                        val id = soundCloudAccount.userProfile(artist.page, soundCloudClientIds.clientId())?.id ?: return@collectLatest
                        val follows = soundCloudFollows(id)
                        playingFollow.update { it?.learning(KnownFollow(artist.copy(id = id), true, follows)) }
                    } else {
                        // Signed in, the song's own byline names the artist, which an upload's channel often is not.
                        val session = youTubeSession()?.takeIf { it.sapisid != null }
                        if (session == null) {
                            if (track.provider == ProviderType.YOUTUBE_MUSIC) playingFollow.value = KnownFollow(artist, reachesAccount = false)
                            return@collectLatest
                        }
                        playingFollow.value = youTubeMusic.artistOf(track.id, session)?.let {
                            KnownFollow(FollowedArtist(ProviderType.YOUTUBE_MUSIC, it.name, it.channelId), reachesAccount = true, onAccount = it.following)
                        }
                    }
                }
        }
    }

    /** Whether following on [provider] reaches the listener's own account there, rather than only Noctorium. */
    private fun followsReachAccount(provider: ProviderType): Boolean = when (provider) {
        ProviderType.SOUNDCLOUD -> mutableLikes.value.soundCloudReady
        ProviderType.YOUTUBE_MUSIC, ProviderType.YOUTUBE_VIDEO -> mutableLikes.value.youTubeReady
        else -> false
    }

    /** Whether the SoundCloud account follows the profile numbered [id]; null when it could not be read. */
    private suspend fun soundCloudFollows(id: String, afresh: Boolean = false): Boolean? {
        if (id.isEmpty()) return null
        val kept = knownSoundCloudFollows?.takeIf { (at, _) -> !afresh && System.currentTimeMillis() - at < FOLLOWS_KEPT_MS }
        val ids = kept?.second ?: run {
            val userId = soundCloudToken()?.takeIf(String::isNotBlank)?.let { soundCloudUserId(it) } ?: return null
            likeClient.followedIds(userId, soundCloudClientIds.clientId())?.also { knownSoundCloudFollows = System.currentTimeMillis() to it } ?: return null
        }
        return id in ids
    }

    /** Follows the playing song's artist, or stops. */
    fun toggleFollowArtist() {
        toggleFollow(artistFollow.value ?: return)
    }

    /** Follows the artist whose page is open, or stops. */
    fun toggleFollowOpenArtist() {
        toggleFollow(openArtistFollow.value ?: return)
    }

    /**
     * Follows [shown]'s artist in Noctorium, and on the account where that is reached. Shown as done at once. An account
     * that refuses a follow leaves the one in Noctorium, and says so; one that refuses to let go leaves things as they were.
     */
    private fun toggleFollow(shown: ArtistFollow) {
        val artist = shown.artist
        val follow = !shown.following
        val before = mutableSettings.value.preferences.followedArtists
        setFollowed(artist, follow)
        tellFollowButtons(artist) { it.copy(onAccount = if (shown.reachesAccount) follow else it.onAccount, note = null) }
        scope.launch {
            val service = artist.provider.displayName
            val answer = if (shown.reachesAccount) followOnAccount(artist, follow) else null
            val said = when {
                answer == null -> if (follow) t("Following {0} in Noctorium.", artist.name) else t("Stopped following {0}.", artist.name)
                answer.succeeded -> if (follow) t("Following {0} on {1}.", artist.name, service) else t("Stopped following {0}.", artist.name)
                follow -> t("{0} did not take it, so you follow {1} in Noctorium only. {2}", service, artist.name, answer.detail)
                else -> answer.detail
            }
            if (answer?.succeeded == false) {
                if (!follow && before.any(artist::isSameAs)) setFollowed(artist, true)
                tellFollowButtons(artist) { it.copy(onAccount = !follow) }
            }
            tellFollowButtons(artist) { it.copy(note = said) }
            likeMessage(said)
            runCatching { lookForNewReleases() }
        }
    }

    private fun setFollowed(artist: FollowedArtist, follow: Boolean) = updatePreferences {
        copy(followedArtists = followedArtists.filterNot(artist::isSameAs) + listOfNotNull(artist.takeIf { follow }))
    }

    /** The button by the player and the one on the open page, wherever they are this [artist]'s. */
    private fun tellFollowButtons(artist: FollowedArtist, change: (KnownFollow) -> KnownFollow) {
        playingFollow.update { known -> if (known?.artist?.isSameAs(artist) == true) change(known) else known }
        mutableLibrary.update { state ->
            val open = state.openArtist ?: return@update state
            if (open.follow?.artist?.isSameAs(artist) == true) state.copy(openArtist = open.copy(follow = change(open.follow))) else state
        }
    }

    /** The follow itself, on the account. */
    private suspend fun followOnAccount(artist: FollowedArtist, follow: Boolean): LikeResult {
        if (artist.provider != ProviderType.SOUNDCLOUD) {
            val session = youTubeSession()?.takeIf { it.sapisid != null && artist.id.isNotEmpty() }
                ?: return LikeResult(LikeOutcome.NEEDS_TOKEN, t("Sign in to YouTube Music under Settings first."))
            val result = youTubeMusic.setFollowing(artist.id, follow, session)
            return LikeResult(if (!result.ok) LikeOutcome.FAILED else if (follow) LikeOutcome.LIKED else LikeOutcome.UNLIKED, result.detail)
        }
        val clientId = soundCloudClientIds.clientId()
        val id = artist.id.ifEmpty { artist.page?.let { soundCloudAccount.userProfile(it, clientId) }?.id.orEmpty() }
        suspend fun write(token: String) =
            likeClient.setFollowing(id, token, clientId, follow, withContext(Dispatchers.IO) { soundCloudCookies() })
        val token = soundCloudToken().orEmpty()
        var result = write(token)
        // A token that ran out since it was read is renewed once, as it is for a like.
        if (result.outcome == LikeOutcome.TOKEN_REJECTED) {
            soundCloudToken(forceRenewal = true)?.takeIf { it.isNotBlank() && it != token }?.let { result = write(it) }
        }
        // Not answered in time: the account says whether it was done.
        if (result.outcome == LikeOutcome.UNCONFIRMED && soundCloudFollows(id, afresh = true) == follow) {
            result = LikeResult(if (follow) LikeOutcome.LIKED else LikeOutcome.UNLIKED, "")
        }
        if (result.succeeded) knownSoundCloudFollows = knownSoundCloudFollows?.let { (at, ids) -> at to if (follow) ids + id else ids - id }
        return result
    }
    /**
     * Moves a song within the open YouTube playlist: on screen at once, then on YouTube, and back if YouTube
     * refuses. Only for the account's own playlists, which are the only ones it can reorder.
     */
    fun moveInYouTubePlaylist(from: Int, to: Int) {
        val open = mutableLibrary.value.openPlaylist ?: return
        if (open.provider !in YOUTUBE_PROVIDERS) return
        if (from !in open.tracks.indices || to !in open.tracks.indices || from == to) return
        val before = open.tracks
        val after = before.toMutableList().apply { add(to, removeAt(from)) }
        mutableLibrary.update { state -> state.copy(openPlaylist = state.openPlaylist?.copy(tracks = after)) }
        scope.launch {
            val session = youTubeSession()?.takeIf { it.sapisid != null }
            val result = session?.let { youTubeMusic.movePlaylistItem(open.id, from, to, it) }
            if (result?.ok != true) {
                mutableLibrary.update { state ->
                    if (state.openPlaylist?.id == open.id) state.copy(openPlaylist = state.openPlaylist.copy(tracks = before)) else state
                }
                libraryNotice(result?.detail ?: t("Sign in to YouTube Music under Settings first."))
            }
        }
    }

    /** Where a sign-in coming over from the phone has got to. See [receiveYouTubeSignIn]. */
    sealed interface SignInTransfer {
        data object Idle : SignInTransfer
        data class Waiting(val code: String) : SignInTransfer
        data object Checking : SignInTransfer
        data class Done(val channel: String?) : SignInTransfer
        data class Failed(val message: String) : SignInTransfer
    }

    private val mutableTransfer = MutableStateFlow<SignInTransfer>(SignInTransfer.Idle)
    val signInTransfer: StateFlow<SignInTransfer> = mutableTransfer.asStateFlow()
    private var transferJob: Job? = null

    /**
     * Waits for Noctorium on the phone to send its YouTube Music sign-in over. [SignInTransfer.Waiting]
     * carries the code for the QR; see [SessionTransfer] for why what crosses the network cannot be read.
     */
    fun receiveYouTubeSignIn() {
        transferJob?.cancel()
        transferJob = scope.launch {
            val received = SessionTransfer.receive { invite ->
                mutableTransfer.value = SignInTransfer.Waiting(invite.code())
            }
            if (received == null) {
                mutableTransfer.value = SignInTransfer.Failed(t("Nothing arrived in time. Show a new code and scan it again."))
                return@launch
            }
            mutableTransfer.value = SignInTransfer.Checking
            val outcome = adoptYouTubeCookies(
                received.cookies.map { it.toHarvested() },
                authUser = received.authUser,
                pageId = received.pageId,
                channelName = received.channelName,
                userAgent = received.userAgent,
            )
            mutableTransfer.value = outcome?.let(SignInTransfer::Failed)
                ?: SignInTransfer.Done(received.channelName.takeIf(String::isNotBlank))
        }
    }

    fun cancelSignInTransfer() {
        transferJob?.cancel()
        mutableTransfer.value = SignInTransfer.Idle
    }

    /** On the phone: sends this device's YouTube Music sign-in to the computer showing [code]. */
    fun sendYouTubeSignIn(code: String) {
        scope.launch {
            val invite = SessionTransfer.parseInvite(code)
                ?: return@launch likeMessage(t("That is not a Noctorium sign-in code. Open the code on the computer and scan that."))
            val preferences = mutableSettings.value.preferences
            val file = preferences.youtubeCookies.cookieFile.takeIf(String::isNotBlank)
                ?: return@launch likeMessage(t("Sign in to YouTube Music on this phone first."))
            val cookies = withContext(Dispatchers.IO) { readCookieFile(Path.of(file)) }
            if (!isYouTubeSignedIn(cookies)) return@launch likeMessage(t("Sign in to YouTube Music on this phone first."))
            val problem = SessionTransfer.send(
                invite,
                TransferredSession(
                    cookies = cookies.map { it.toTransferred() },
                    authUser = preferences.youtubeAuthUser,
                    pageId = preferences.youtubePageId,
                    channelName = preferences.youtubeChannelName,
                    fromDevice = deviceName(),
                    userAgent = preferences.youtubeUserAgent,
                ),
            )
            likeMessage(problem ?: t("Sent. The computer is signed in to YouTube Music now."))
        }
    }

    /**
     * Signs in from cookies pasted in by hand: a cookies.txt, a cookie-editor export, or a request header.
     * See [parsePastedCookies]. The answer comes back through the same message as any sign-in.
     */
    fun importYouTubeCookies(text: String) {
        scope.launch {
            val cookies = parsePastedCookies(text)
            if (!isYouTubeSignedIn(cookies)) {
                return@launch likeMessage(t("Those cookies have no YouTube sign-in in them (no SAPISID). Copy them from music.youtube.com while signed in."))
            }
            likeMessage(adoptYouTubeCookies(cookies) ?: t("Signed in to YouTube Music from the pasted cookies."))
        }
    }

    /**
     * Makes [cookies] this device's YouTube sign-in, if YouTube accepts them. Null on success, or why not.
     *
     * Written beside the working file first and only moved over it once YouTube has said the session is
     * signed in, so a dead or mistyped set can never replace a session that works.
     */
    private suspend fun adoptYouTubeCookies(
        cookies: List<HarvestedCookie>,
        authUser: Int = 0,
        pageId: String = "",
        channelName: String = "",
        userAgent: String = "",
    ): String? {
        val folder = dataDirectory() ?: return t("There is nowhere to keep the session on this device.")
        val destination = folder.resolve("youtube.cookies")
        val candidate = folder.resolve("youtube.cookies.checking")
        withContext(Dispatchers.IO) { writeCookieFile(cookies, candidate) }
        val keys = innertubeKeys.keys() ?: run {
            withContext(Dispatchers.IO) { Files.deleteIfExists(candidate) }
            return t("Could not reach YouTube Music to check the session.")
        }
        val header = withContext(Dispatchers.IO) { cookieHeaderFor(candidate, "youtube.com") }
        val state = youTubeMusic.signInState(YouTubeSession(keys, header, pageId.ifBlank { null }, authUser, userAgent.ifBlank { null }))
        if (state != YouTubeSignIn.SIGNED_IN) {
            withContext(Dispatchers.IO) { Files.deleteIfExists(candidate) }
            return if (state == YouTubeSignIn.SIGNED_OUT) {
                t("YouTube did not accept that session. Sign in again where it came from, then try once more.")
            } else {
                t("Could not reach YouTube Music to check the session.")
            }
        }
        withContext(Dispatchers.IO) {
            Files.move(candidate, destination, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        }
        updatePreferences {
            copy(youtubePageId = pageId, youtubeChannelName = channelName, youtubeAuthUser = authUser, youtubeChannelPhoto = "")
        }
        completeYouTubeSignIn(destination.toString(), userAgent)
        return null
    }

    fun renameYouTubePlaylist(playlistId: String, title: String) {
        withYouTubeWrite({ reflectPlaylistChange(playlistId) { it.copy(title = title.trim()) } }) { session ->
            youTubeMusic.renamePlaylist(playlistId, title, session)
        }
    }

    fun deleteYouTubePlaylist(playlistId: String) {
        withYouTubeWrite({ reflectPlaylistChange(playlistId) { null } }) { session -> youTubeMusic.deletePlaylist(playlistId, session) }
    }

    fun setYouTubePlaylistVisibility(playlistId: String, isPublic: Boolean) = setYouTubePlaylistVisibility(
        playlistId,
        if (isPublic) PlaylistVisibility.PUBLIC else PlaylistVisibility.PRIVATE,
    )

    /** Public, unlisted or private: YouTube has all three, where SoundCloud has the first and the last. */
    fun setYouTubePlaylistVisibility(playlistId: String, visibility: PlaylistVisibility) =
        editYouTubePlaylist(playlistId, PlaylistEdit(visibility = visibility))

    /**
     * Renames, redescribes and sets the privacy of one of the account's YouTube playlists, in a single
     * request carrying only what [edit] changes. The playlist on screen shows the change as soon as YouTube
     * has taken it, and is left exactly as it was when YouTube turns it down.
     */
    fun editYouTubePlaylist(playlistId: String, edit: PlaylistEdit) {
        if (edit.isEmpty) return libraryNotice(t("Nothing was changed."))
        withYouTubeWrite({ reflectPlaylistChange(playlistId) { it.afterEdit(edit) } }) { session ->
            youTubeMusic.editPlaylist(playlistId, edit, session)
        }
    }

    fun removeTrackFromYouTubePlaylist(playlistId: String, videoId: String) {
        withYouTubeWrite { session -> youTubeMusic.removeFromPlaylist(playlistId, videoId, session) }
    }

    /**
     * Makes a playlist on whichever account was chosen.
     *
     * Here rather than in each interface, so that neither the phone nor the desktop has to carry a list
     * of which services can be written to and by what name.
     */
    fun createPlaylist(
        title: String,
        provider: ProviderType,
        tracks: List<Track> = emptyList(),
        isPublic: Boolean = false,
    ) = when (provider) {
        ProviderType.SOUNDCLOUD -> createSoundCloudPlaylist(title, tracks, isPublic)
        ProviderType.YOUTUBE_MUSIC, ProviderType.YOUTUBE_VIDEO -> createYouTubePlaylist(title, tracks, isPublic)
        ProviderType.SPOTIFY, ProviderType.BANDCAMP, ProviderType.APPLE_MUSIC, ProviderType.DEEZER,
        ProviderType.TIDAL, ProviderType.LOCAL, ProviderType.RADIO ->
            libraryNotice(t("Playlists cannot be made on {0} from Noctorium.", provider.displayName))
    }

    /** Adds a track to a playlist on the account that playlist belongs to. */
    fun addTrackToPlaylist(playlist: Playlist, track: Track) = when (playlist.provider) {
        ProviderType.SOUNDCLOUD -> addTrackToSoundCloudPlaylist(playlist.id, track)
        ProviderType.YOUTUBE_MUSIC, ProviderType.YOUTUBE_VIDEO -> addTrackToYouTubePlaylist(playlist.id, track)
        ProviderType.SPOTIFY, ProviderType.BANDCAMP, ProviderType.APPLE_MUSIC, ProviderType.DEEZER,
        ProviderType.TIDAL, ProviderType.LOCAL, ProviderType.RADIO ->
            libraryNotice(t("{0} playlists are read-only in Noctorium.", playlist.provider.displayName))
    }

    /**
     * Whether YouTube can hold this track: only its own. Anything else's id -- a SoundCloud path, a Spotify or
     * Bandcamp number, a file on this disk -- means nothing to YouTube, and sending one only fails there.
     */
    private fun livesOnYouTube(track: Track): Boolean =
        track.provider == ProviderType.YOUTUBE_MUSIC || track.provider == ProviderType.YOUTUBE_VIDEO

    /** Makes a playlist on the YouTube Music account. Private by default, as on SoundCloud. */
    fun createYouTubePlaylist(title: String, tracks: List<Track> = emptyList(), isPublic: Boolean = false) =
        createYouTubePlaylist(title, tracks, if (isPublic) PlaylistVisibility.PUBLIC else PlaylistVisibility.PRIVATE)

    /** The same, unlisted included, which only YouTube has. */
    fun createYouTubePlaylist(title: String, tracks: List<Track>, visibility: PlaylistVisibility) {
        withYouTubeWrite { session ->
            youTubeMusic.createPlaylist(
                title = title,
                videoIds = tracks.filter(::livesOnYouTube).map { it.id },
                visibility = visibility,
                session = session,
            )
        }
    }

    fun addTrackToYouTubePlaylist(playlistId: String, track: Track) {
        if (!livesOnYouTube(track)) {
            return libraryNotice(t("Only YouTube tracks can go into a YouTube Music playlist."))
        }
        withYouTubeWrite { session -> youTubeMusic.addToPlaylist(playlistId, track.id, session) }
    }

    private fun withYouTubeWrite(
        succeeded: () -> Unit = {},
        write: suspend (YouTubeSession) -> PlaylistWriteResult,
    ) {
        scope.launch {
            val session = youTubeSession()
            if (session?.sapisid == null) {
                return@launch libraryNotice(t("Sign in to YouTube Music under Settings first."), problem = true)
            }
            val result = write(session)
            libraryNotice(result.detail, problem = !result.ok)
            ScrobbleLog.event(
                if (result.ok) "youtube_playlist_written" else "youtube_playlist_failed",
                mapOf("detail" to result.detail),
            )
            if (result.ok) {
                succeeded()
                mutableLibrary.update { it.copy(loaded = false) }
                refreshLibrary(force = true)
            }
        }
    }

    /**
     * Shows a change the service has just accepted, on the open playlist and in the list, at once.
     *
     * The library is read again afterwards and will say the same, but that takes seconds, and a badge that
     * still says "Private" after the service said "public" reads as the button not having worked. [change]
     * answers null for a playlist that is gone, which also closes it if it was the one open.
     */
    private fun reflectPlaylistChange(playlistId: String, change: (Playlist) -> Playlist?) {
        mutableLibrary.update { state ->
            val open = state.openPlaylist
            state.copy(
                playlists = state.playlists.mapNotNull { if (it.id == playlistId) change(it) else it },
                openPlaylist = if (open?.id == playlistId) change(open) else open,
            )
        }
    }

    // --- Playlists on the SoundCloud account itself ---

    /**
     * Makes a playlist on SoundCloud rather than only inside Noctorium. Private by default, since a playlist made
     * in passing should not appear on a profile unless it was meant to.
     */
    fun createSoundCloudPlaylist(title: String, tracks: List<Track> = emptyList(), isPublic: Boolean = false) {
        withSoundCloudWrite { token, clientId, cookies ->
            playlistClient.create(
                title = title,
                // Numbers, for the same reason as adding one: an address in this list is dropped, and the
                // playlist arrives quietly missing whatever it was made to hold.
                trackIds = tracks.filter { it.provider == ProviderType.SOUNDCLOUD }
                    .mapNotNull { track ->
                        track.id.takeIf { it.all(Char::isDigit) }
                            ?: soundCloudAccount.trackId(track.sourceUrl, token, clientId)
                    },
                isPublic = isPublic,
                token = token,
                clientId = clientId,
                cookies = cookies,
            )
        }
    }

    /**
     * Adds one track to a SoundCloud playlist. Their API replaces a playlist's contents wholesale, so the
     * current order is read first and the new track appended to it, and a read that fails changes nothing.
     */
    fun addTrackToSoundCloudPlaylist(playlistId: String, track: Track) {
        if (track.provider != ProviderType.SOUNDCLOUD) {
            return libraryNotice(t("Only SoundCloud tracks can go into a SoundCloud playlist."))
        }
        withSoundCloudWrite { token, clientId, cookies ->
            // The number, not the address. A playlist is saved as a bare list of ids, so the phone's
            // `tooore/burial-forgive` would simply be dropped on the way and the track would go missing
            // from a save that reported success -- the same mismatch that made every like fail.
            val id = track.id.takeIf { it.all(Char::isDigit) }
                ?: soundCloudAccount.trackId(track.sourceUrl, token, clientId)
                ?: return@withSoundCloudWrite PlaylistWriteResult(
                    false,
                    t("SoundCloud would not say which track that is, so it was not added."),
                )
            playlistClient.addTrack(playlistId, id, track.title, token, clientId, cookies)
        }
    }

    fun removeTrackFromSoundCloudPlaylist(playlistId: String, trackId: String) {
        withSoundCloudWrite { token, clientId, cookies ->
            playlistClient.removeTrack(playlistId, trackId, token, clientId, cookies)
        }
    }

    fun setSoundCloudPlaylistVisibility(playlistId: String, isPublic: Boolean) {
        withSoundCloudWrite({ reflectPlaylistChange(playlistId) { it.copy(isPublic = isPublic) } }) { token, clientId, cookies ->
            playlistClient.setVisibility(playlistId, isPublic, token, clientId, cookies)
        }
    }

    fun renameSoundCloudPlaylist(playlistId: String, title: String) {
        withSoundCloudWrite({ reflectPlaylistChange(playlistId) { it.copy(title = title.trim()) } }) { token, clientId, cookies ->
            playlistClient.rename(playlistId, title, token, clientId, cookies)
        }
    }

    fun deleteSoundCloudPlaylist(playlistId: String) {
        withSoundCloudWrite({ reflectPlaylistChange(playlistId) { null } }) { token, clientId, cookies ->
            playlistClient.delete(playlistId, token, clientId, cookies)
        }
    }

    /** Copies a playlist made in Noctorium up to YouTube Music, keeping only the tracks that live there. */
    fun publishPlaylistToYouTube(playlist: LocalPlaylist, isPublic: Boolean = false) {
        val youTubeTracks = playlist.tracks.filter(::livesOnYouTube)
        if (youTubeTracks.isEmpty()) {
            return libraryNotice(t("\"{0}\" has no YouTube tracks to publish.", playlist.title))
        }
        createYouTubePlaylist(playlist.title, youTubeTracks, isPublic)
    }

    /** Copies a playlist made in Noctorium up to SoundCloud, keeping only the tracks that live there. */
    fun publishPlaylistToSoundCloud(playlist: LocalPlaylist, isPublic: Boolean = false) {
        val soundCloudTracks = playlist.tracks.filter { it.provider == ProviderType.SOUNDCLOUD }
        if (soundCloudTracks.isEmpty()) {
            return libraryNotice(t("\"{0}\" has no SoundCloud tracks to publish.", playlist.title))
        }
        createSoundCloudPlaylist(playlist.title, soundCloudTracks, isPublic)
    }

    /**
     * Runs a write against SoundCloud with the session it needs, then reports the outcome and reloads the
     * library so what the listener sees matches the account.
     */
    private fun withSoundCloudWrite(
        succeeded: () -> Unit = {},
        write: suspend (String, String?, String?) -> PlaylistWriteResult,
    ) {
        scope.launch {
            val token = soundCloudToken()
            if (token.isNullOrBlank()) {
                return@launch libraryNotice(t("Sign in to SoundCloud under Settings before editing its playlists."), problem = true)
            }
            val result = write(token, soundCloudClientIds.clientId(), withContext(Dispatchers.IO) { soundCloudCookies() })
            libraryNotice(result.detail, problem = !result.ok)
            ScrobbleLog.event(
                if (result.ok) "soundcloud_playlist_written" else "soundcloud_playlist_failed",
                mapOf("detail" to result.detail),
            )
            if (result.ok) {
                succeeded()
                mutableLibrary.update { it.copy(loaded = false) }
                refreshLibrary(force = true)
            }
        }
    }

    private fun libraryNotice(message: String, problem: Boolean = false) =
        mutableLibrary.update { it.copy(notice = message, noticeIsProblem = problem) }

    // --- Playlists the listener builds inside Noctorium ---

    /**
     * Makes a playlist: a local one, on this device only, or with [noctorium] a Noctorium playlist, on every
     * Noctorium the listener uses, through the place chosen in Settings › Noctorium playlists.
     */
    fun createPlaylist(title: String, firstTrack: Track? = null, noctorium: Boolean = false): LocalPlaylist? {
        val cleanTitle = title.trim().take(120)
        if (cleanTitle.isBlank()) {
            libraryNotice(t("Give the playlist a name first."))
            return null
        }
        val created = LocalPlaylist.create(cleanTitle, synced = noctorium).let { playlist ->
            if (firstTrack == null) playlist else playlist.copy(tracks = listOf(firstTrack))
        }
        persistPlaylists(mutableLibrary.value.localPlaylists + created)
        libraryNotice(
            if (firstTrack == null) t("Created \"{0}\".", cleanTitle) else t("Created \"{0}\" with {1}.", cleanTitle, firstTrack.title),
        )
        return created
    }

    fun renamePlaylist(id: String, title: String) {
        val cleanTitle = title.trim().take(120)
        if (cleanTitle.isBlank()) return libraryNotice(t("Give the playlist a name first."))
        if (id == LIKES_ID) return
        val shared = sharedPart(id)
        if (shared != null) {
            if (!shared.owned) return libraryNotice(t("Only the one who made it can rename it."), problem = true)
            sharedPlaylists.rename(id, cleanTitle)
        } else {
            editPlaylist(id) { it.copy(title = cleanTitle) }
        }
        libraryNotice(t("Renamed to \"{0}\".", cleanTitle))
    }

    fun deletePlaylist(id: String) {
        val removed = mutableLibrary.value.localPlaylists.firstOrNull { it.id == id && !it.isLikes } ?: return
        removed.shared?.let { part ->
            // Its owner's to delete for everybody; anybody else only leaves it.
            sharedPlaylists.quit(id, delete = part.owned)
            return libraryNotice(if (part.owned) t("Deleted \"{0}\".", removed.title) else t("You left \"{0}\".", removed.title))
        }
        persistPlaylists(mutableLibrary.value.localPlaylists.filterNot { it.id == id })
        // Gone from every device, not only this one.
        if (removed.synced) playlistSync.deleted(id, removed.updatedAtMillisOrSeconds())
        mutableLibrary.update { state ->
            if (state.openLocalPlaylist?.id == id) state.copy(openLocalPlaylist = null) else state
        }
        libraryNotice(t("Deleted \"{0}\".", removed.title))
    }

    /** A smart playlist: its songs worked out from [rules] whenever it is opened or played. See [SmartPlaylists]. */
    fun createSmartPlaylist(title: String, rules: SmartRules, noctorium: Boolean = false): LocalPlaylist? {
        val cleanTitle = title.trim().take(120)
        if (cleanTitle.isBlank()) {
            libraryNotice(t("Give the playlist a name first."))
            return null
        }
        val created = LocalPlaylist.create(cleanTitle, synced = noctorium).copy(smart = rules)
        persistPlaylists(mutableLibrary.value.localPlaylists + created)
        libraryNotice(t("Created the smart playlist \"{0}\".", cleanTitle))
        return created
    }

    /** New rules for a smart playlist; if it is the one open, its songs follow them at once (see [persistPlaylists]). */
    fun setSmartRules(id: String, rules: SmartRules) = editPlaylist(id) { it.copy(smart = rules) }

    /** The songs a smart playlist's rules choose now; a playlist's own songs for any other. */
    fun playlistTracks(playlist: LocalPlaylist): List<Track> {
        val rules = playlist.smart ?: return playlist.tracks
        return smartTracks(rules, mutableLibrary.value.localPlaylists)
    }

    private fun smartTracks(rules: SmartRules, playlists: List<LocalPlaylist>) =
        SmartPlaylists.tracks(rules, history.value, playlists, mutableLikes.value::isLiked)

    fun addTrackToPlaylist(playlistId: String, track: Track) {
        val playlist = mutableLibrary.value.localPlaylists.firstOrNull { it.id == playlistId } ?: return
        if (playlist.isLikes) return if (mutableLikes.value.isLiked(track)) libraryNotice(t("{0} is already in \"{1}\".", track.title, playlist.title)) else toggleLike(track)
        if (playlist.smart != null) return libraryNotice(t("\"{0}\" is a smart playlist: its songs come from its rules.", playlist.title))
        if (playlist.tracks.any { it.queueKey == track.queueKey }) {
            return libraryNotice(t("{0} is already in \"{1}\".", track.title, playlist.title))
        }
        if (playlist.shared != null) {
            if (!track.canBeShared) return libraryNotice(t("{0} is only on this device, so your friends could not play it.", track.title), problem = true)
            sharedPlaylists.add(playlistId, track)
        } else {
            editPlaylist(playlistId) { it.copy(tracks = it.tracks + track) }
        }
        libraryNotice(t("Added {0} to \"{1}\".", track.title, playlist.title))
    }

    fun removeTrackFromPlaylist(playlistId: String, queueKey: String) {
        if (playlistId == LIKES_ID) {
            // Out of Likes is the heart taken off, on the service too.
            val track = mutableLibrary.value.localPlaylists.firstOrNull { it.isLikes }?.tracks?.firstOrNull { it.queueKey == queueKey } ?: return
            return toggleLike(track)
        }
        if (sharedPart(playlistId) != null) return sharedPlaylists.remove(playlistId, queueKey)
        editPlaylist(playlistId) { playlist ->
            playlist.copy(tracks = playlist.tracks.filterNot { it.queueKey == queueKey })
        }
    }

    /** Moves one track of a playlist made in Noctorium from [from] to [to], both positions in its order. */
    fun moveInLocalPlaylist(playlistId: String, from: Int, to: Int) {
        if (playlistId == LIKES_ID) return
        if (sharedPart(playlistId) != null) return sharedPlaylists.move(playlistId, from, to)
        editPlaylist(playlistId) { playlist ->
            if (from == to || from !in playlist.tracks.indices || to !in playlist.tracks.indices) {
                playlist
            } else {
                playlist.copy(tracks = playlist.tracks.toMutableList().apply { add(to, removeAt(from)) })
            }
        }
    }

    fun openLocalPlaylist(playlist: LocalPlaylist) {
        // A smart playlist opens with the songs its rules choose now, the latest rules as they are kept.
        val shown = mutableLibrary.value.localPlaylists.firstOrNull { it.id == playlist.id && it.smart != null }
            ?.let { it.copy(tracks = playlistTracks(it)) } ?: playlist
        mutableLibrary.update { it.copy(openLocalPlaylist = shown, openPlaylist = null) }
        if (shown.isLikes && refreshAtLaunch && System.currentTimeMillis() - likesReadAt > LIKES_STALE_MS) scope.launch { runCatching { readServiceLikes() } }
    }

    fun closeLocalPlaylist() = mutableLibrary.update { it.copy(openLocalPlaylist = null) }

    fun playLocalPlaylist(playlist: LocalPlaylist, startAt: Track? = null) {
        val tracks = if (playlist.smart != null && playlist.tracks.isEmpty()) playlistTracks(playlist) else playlist.tracks
        if (tracks.isEmpty()) return
        play(startAt ?: tracks.first(), PlaybackOrigin.PLAYLIST, tracks)
        markPlayed(playlist.libraryKey)
    }

    /** Moves [key]'s playlist up the Library: it was played just now. */
    private fun markPlayed(key: String) = updatePreferences {
        copy(playlistPlayedAt = (playlistPlayedAt + (key to System.currentTimeMillis())).entries
            .sortedByDescending { it.value }.take(PLAYED_KEPT).associate { it.key to it.value })
    }

    /** Pins [key]'s playlist to the top of the Library, or unpins it. */
    fun togglePin(key: String) = updatePreferences {
        copy(pinnedPlaylists = if (key in pinnedPlaylists) pinnedPlaylists - key else pinnedPlaylists + key)
    }

    // --- Sharing ---

    /**
     * The address Spotify has to be told to send its reply to, put on the clipboard.
     *
     * Spotify compares this exactly, and typing it out by hand is where this setup goes wrong — one
     * character adrift and the sign-in ends on Spotify's own error page rather than back here.
     */
    fun copySpotifyRedirectUri() {
        runCatching { system.copyToClipboard(SpotifyAuth.redirectUri()) }
            .onSuccess { publishSpotifyState(message = t("Redirect address copied. Paste it into your Spotify app.")) }
            .onFailure { publishSpotifyState(message = t("Could not reach the clipboard: {0}", it.message)) }
    }

    /** Copies the provider page for one track, which anyone can open with or without Noctorium. */
    /**
     * Keeps a share card -- [png], drawn by the player from [app.noctorium.share.ShareCard] -- for [track] in the
     * export folder, or Pictures, and says where. Null when it could not be written.
     */
    fun saveShareCard(track: Track, png: ByteArray): java.nio.file.Path? = runCatching {
        val folder = exportFolder() ?: java.nio.file.Path.of(System.getProperty("user.home"), "Pictures", "Noctorium")
        java.nio.file.Files.createDirectories(folder)
        val name = (track.title + " - " + track.artistLine).replace(Regex("[\\\\/:*?\"<>|]"), "").trim().take(80).ifBlank { "Noctorium" }
        folder.resolve("$name - share card.png").also { java.nio.file.Files.write(it, png) }
    }.onSuccess { libraryNotice(t("Share card saved to {0}.", it.parent)) }
        .onFailure { libraryNotice(t("The share card could not be saved: {0}", it.message), problem = true) }
        .getOrNull()

    fun copyTrackLink(track: Track) {
        runCatching { system.copyToClipboard(track.pageUrl) }
            .onSuccess { libraryNotice(t("Link to {0} copied.", track.title)) }
            .onFailure { libraryNotice(t("Could not reach the clipboard.")) }
    }

    /** Copies a link that carries the whole playlist, so another Noctorium can rebuild it without a server. */
    fun copyPlaylistShareLink(playlist: LocalPlaylist) {
        if (playlist.tracks.isEmpty()) return libraryNotice(t("Add a track before sharing this playlist."))
        val link = PlaylistShareLink.encode(playlist.title, playlist.tracks)
        runCatching { system.copyToClipboard(link) }
            .onSuccess { libraryNotice(t("Share link copied — {0}, {1} characters.", pluralTracks(playlist.trackCount), link.length)) }
            .onFailure { libraryNotice(t("Could not reach the clipboard.")) }
    }

    /** Copies a readable track listing for sharing with people who do not run Noctorium. */
    fun copyPlaylistAsText(playlist: LocalPlaylist) {
        if (playlist.tracks.isEmpty()) return libraryNotice(t("This playlist is empty."))
        runCatching { system.copyToClipboard(shareableText(playlist.title, playlist.tracks)) }
            .onSuccess { libraryNotice(t("Track list copied as text.")) }
            .onFailure { libraryNotice(t("Could not reach the clipboard.")) }
    }

    fun importSharedPlaylist(link: String) {
        val shared = PlaylistShareLink.decode(link)
        if (shared == null) {
            libraryNotice(t("That does not look like a Noctorium playlist link."))
            return
        }
        val imported = LocalPlaylist.create(shared.title).copy(tracks = shared.tracks)
        persistPlaylists(mutableLibrary.value.localPlaylists + imported)
        libraryNotice(t("Imported \"{0}\" with {1}.", shared.title, pluralTracks(shared.tracks.size)))
    }

    fun clearLibraryNotice() = mutableLibrary.update { it.copy(notice = null, noticeIsProblem = false) }


    private fun editPlaylist(id: String, transform: (LocalPlaylist) -> LocalPlaylist) = synchronized(playlistEdits) {
        val now = Instant.now().epochSecond
        val updated = mutableLibrary.value.localPlaylists.map { playlist ->
            // Always later than the copy it changes, even where another device's clock ran ahead of this one's,
            // so an edit made here is never lost to the copy it was made to.
            val nowMillis = maxOf(System.currentTimeMillis(), playlist.updatedAtMillisOrSeconds() + 1)
            if (playlist.id == id) transform(playlist).copy(updatedAtEpochSeconds = now, updatedAtMillis = nowMillis) else playlist
        }
        persistPlaylists(updated)
    }

    // --- Playlists made together with friends ---

    private val sharedPlaylists = app.noctorium.playlists.SharedPlaylists(
        scope = scope,
        ask = { path, body ->
            val token = withContext(Dispatchers.IO) { storedNoctoriumToken() }
            if (token.isNullOrBlank()) app.noctorium.playlists.SharedReply(0, error = t("Sign in again first."))
            else accountClient.sharedPlaylists(token, path, body)
        },
        playlists = { mutableLibrary.value.localPlaylists },
        edit = { change -> synchronized(playlistEdits) { persistPlaylists(change(mutableLibrary.value.localPlaylists)) } },
        signedIn = { mutableAccount.value.user != null },
        notice = ::libraryNotice,
    )

    /** The playlists friends ask the listener into. */
    val playlistInvites: StateFlow<List<app.noctorium.playlists.SharedInvite>> get() = sharedPlaylists.invites

    private fun sharedPart(id: String) = mutableLibrary.value.localPlaylists.firstOrNull { it.id == id }?.shared

    private fun refreshSharedPlaylists() {
        if (mutableAccount.value.user != null) scope.launch { sharedPlaylists.refresh() }
    }

    /** Keeps the shared playlist on the screen up to date, for as long as it is waited for. */
    suspend fun followSharedPlaylist(id: String) = sharedPlaylists.follow(id)

    /**
     * Makes a playlist for friends to make together, of [tracks], and opens it. The playlist they came from stays as it
     * is: leaving the shared one, or its owner deleting it, takes nothing of the listener's own.
     */
    fun createSharedPlaylist(title: String, tracks: List<Track> = emptyList()) {
        val cleanTitle = title.trim().take(100)
        if (cleanTitle.isBlank()) return libraryNotice(t("Give the playlist a name first."))
        if (mutableAccount.value.user == null) return libraryNotice(t("Sign in to your Noctorium account first."), problem = true)
        val kept = tracks.filter { it.canBeShared }
        scope.launch {
            val made = sharedPlaylists.create(cleanTitle, kept) ?: return@launch
            openLocalPlaylist(made)
            libraryNotice(
                if (kept.size == tracks.size) t("\"{0}\" is ready to share. Invite your friends.", cleanTitle)
                else t("\"{0}\" is ready to share, without {1} only you could play.", cleanTitle, pluralTracks(tracks.size - kept.size)),
            )
        }
    }

    fun answerPlaylistInvite(invite: app.noctorium.playlists.SharedInvite, join: Boolean) {
        scope.launch { sharedPlaylists.answer(invite, join) }
    }

    fun inviteToPlaylist(id: String, friend: Person) = sharedPlaylists.invite(id, friend.username)

    fun removeFromPlaylist(id: String, member: app.noctorium.playlists.SharedMember) = sharedPlaylists.putOut(id, member.username)

    /** The listener's friends, to invite. */
    suspend fun friends(): PeopleReply = withPeopleToken { accountClient.people(it, PeopleList.FRIENDS) }

    // --- Noctorium playlists: on every Noctorium the listener uses ---

    /** How syncing Noctorium playlists stands, for Settings and the library. */
    val playlistSyncState: StateFlow<app.noctorium.playlists.PlaylistSyncState> get() = playlistSync.state

    /**
     * Turns a local playlist into a Noctorium playlist, so every Noctorium has it -- or, with [noctorium] false,
     * back into a local one, which takes it off the other devices and leaves it on this one.
     */
    fun setPlaylistNoctorium(id: String, noctorium: Boolean) {
        val playlist = mutableLibrary.value.localPlaylists.firstOrNull { it.id == id } ?: return
        if (playlist.synced == noctorium || playlist.shared != null || playlist.isLikes) return
        editPlaylist(id) { it.copy(synced = noctorium) }
        if (!noctorium) playlistSync.deleted(id, playlist.updatedAtMillisOrSeconds())
        libraryNotice(
            if (noctorium) t("\"{0}\" is a Noctorium playlist now: on every device you use Noctorium on.", playlist.title)
            else t("\"{0}\" is a local playlist now, on this device only.", playlist.title),
        )
    }

    /** Where Noctorium playlists are kept: [kind], and the folder for a folder. The account only once signed in to one. */
    fun setPlaylistCloud(kind: app.noctorium.playlists.PlaylistCloudKind, folder: String = "") {
        val account = if (kind == app.noctorium.playlists.PlaylistCloudKind.ACCOUNT) mutableAccount.value.user?.id ?: return else 0
        updatePreferences { copy(playlistCloud = playlistCloud.copy(kind = kind, folder = folder.trim(), accountId = account)) }
        playlistSync.configure(mutableSettings.value.preferences.playlistCloud)
    }

    /** Stops keeping playlists on the account and deletes the copies there; where that fails, nothing changes and [playlistCloudProblem] says why. */
    fun deletePlaylistsFromAccount() {
        scope.launch {
            val problem = playlistSync.forgetOnAccount()
            mutablePlaylistCloudProblem.value = problem
            if (problem == null) setPlaylistCloud(app.noctorium.playlists.PlaylistCloudKind.NONE)
        }
    }

    private val mutablePlaylistCloudProblem = MutableStateFlow<String?>(null)
    val playlistCloudProblem: StateFlow<String?> = mutablePlaylistCloudProblem.asStateFlow()

    /** Playlists kept on an account stay with that one: signed out, or in to another, this device keeps them to itself. */
    private fun playlistAccountIs(id: Long?) {
        val cloud = mutableSettings.value.preferences.playlistCloud
        if (cloud.kind != app.noctorium.playlists.PlaylistCloudKind.ACCOUNT) return
        if (cloud.accountId == id) playlistSync.changedSoon() else setPlaylistCloud(app.noctorium.playlists.PlaylistCloudKind.NONE)
    }

    /** The listener's own Google OAuth client, for keeping Noctorium playlists in their Google Drive. */
    fun setGoogleDriveApp(clientId: String, clientSecret: String) {
        if (clientSecret.isNotBlank()) playlistSync.setGoogleSecret(clientSecret)
        updatePreferences { copy(playlistCloud = playlistCloud.copy(googleClientId = clientId.trim())) }
        playlistSync.configure(mutableSettings.value.preferences.playlistCloud)
    }

    fun signInToGoogleDrive() = playlistSync.signInToGoogle()

    fun signOutOfGoogleDrive() = playlistSync.signOutOfGoogle()

    /** Syncs Noctorium playlists now, rather than at the next chance. */
    fun syncPlaylistsNow() {
        scope.launch(Dispatchers.IO) { playlistSync.syncNow() }
    }

    /**
     * What another device changed, put in place here: the same as an edit, but not synced back out again. Refused
     * where a playlist was changed here since [version], which would otherwise be lost.
     */
    private fun playlistsFromSync(playlists: List<LocalPlaylist>, version: Long): Boolean = synchronized(playlistEdits) {
        if (playlistVersion.get() != version) return false
        if (playlists != mutableLibrary.value.localPlaylists) persistPlaylists(playlists, fromSync = true)
        true
    }

    private fun persistPlaylists(playlists: List<LocalPlaylist>, fromSync: Boolean = false) = synchronized(playlistEdits) {
        val before = mutableLibrary.value.localPlaylists
        mutableLibrary.update { state ->
            state.copy(
                localPlaylists = playlists,
                openLocalPlaylist = state.openLocalPlaylist?.let { open ->
                    // A smart one open keeps the songs it chose, or chooses again under rules changed.
                    playlists.firstOrNull { it.id == open.id }?.let { kept ->
                        val rules = kept.smart ?: return@let kept
                        kept.copy(tracks = if (rules == open.smart) open.tracks else smartTracks(rules, playlists))
                    }
                },
            )
        }
        likesIn(playlists).let { keys -> if (keys != mutableLikes.value.inLikes) mutableLikes.update { it.copy(inLikes = keys) } }
        playlistVersion.incrementAndGet()
        scope.launch(Dispatchers.IO) { writePlaylists() }
        // A Noctorium playlist made, changed or taken away here goes out to the others a moment later.
        if (!fromSync) {
            fun others(all: List<LocalPlaylist>) = all.filter { it.synced && !it.isLikes }
            if (others(before) != others(playlists)) playlistSync.changedSoon()
            // Likes goes out whole for every heart, and can be thousands of songs: a run of hearts goes as one.
            else if (before.firstOrNull { it.isLikes } != playlists.firstOrNull { it.isLikes }) playlistSync.changedSoon(LIKES_SETTLE_MS)
        }
    }

    /** Writes the playlists as they stand now, unless that much has been written already. See [playlistWrites]. */
    private fun writePlaylists() {
        synchronized(playlistWrites) {
            val version = playlistVersion.get()
            if (version <= playlistsWritten) return
            runCatching { playlistRepository.save(mutableLibrary.value.localPlaylists) }
                .onSuccess { playlistsWritten = version }
        }
    }

    fun closePlaylist() {
        playlistJob?.cancel()
        artistBehind?.let { (page, artist) ->
            artistBehind = null
            mutableLibrary.update { it.copy(openPlaylist = page, openArtist = artist, openPlaylistLoading = false, openPlaylistError = null) }
            return
        }
        val wasArtist = mutableLibrary.value.openArtist != null
        mutableLibrary.update { it.copy(openPlaylist = null, openArtist = null, openPlaylistLoading = false, openPlaylistError = null) }
        // Back from an artist goes back to where their name was pressed -- Search, Now playing -- not into the library.
        val from = artistOpenedFrom
        artistOpenedFrom = null
        if (wasArtist && from != null && from != Destination.LIBRARY) navigate(from)
    }

    /** A playlist's songs, played in an order of their own: what Shuffle on a playlist's or an artist's page does. */
    fun shufflePlaylist(playlist: Playlist) {
        val shuffled = playlist.tracks.shuffled()
        if (shuffled.isEmpty()) return
        play(shuffled.first(), PlaybackOrigin.PLAYLIST, shuffled)
        markPlayed(playlist.libraryKey)
    }

    fun playPlaylist(playlist: Playlist, startAt: Track? = null) {
        val tracks = playlist.tracks
        if (tracks.isEmpty()) return
        val first = startAt ?: tracks.first()
        play(first, PlaybackOrigin.PLAYLIST, tracks)
        markPlayed(playlist.libraryKey)
    }

    /**
     * Checks a cookie source against the provider before saving it, so a session is only ever presented as
     * connected once yt-dlp has actually read the cookies and the provider has accepted them.
     */
    fun connectAccount(provider: ProviderType, source: CookieSource) {
        val slot = provider.accountSlot() ?: return
        accountJobs[slot]?.cancel()
        accountJobs[slot] = scope.launch {
            updateAccountState(
                slot,
                AccountConnectionState(AccountConnectionStatus.CHECKING, t("Checking {0}…", source.describe())),
            )
            val result = accountProbe.probe(probeRequest(slot, source))
            if (result.usable) {
                val verified = source.copy(verifiedAtEpochSeconds = Instant.now().epochSecond)
                updatePreferences { withCookies(slot, verified) }
                mutableLibrary.update { it.copy(loaded = false) }
                updateAccountState(slot, AccountConnectionState(AccountConnectionStatus.CONNECTED, result.detail))
                mutableSettings.update { it.copy(message = t("{0} is connected through {1}.", providerLabel(slot), source.describe())) }
            } else {
                updateAccountState(
                    slot,
                    AccountConnectionState(accountStatusFor(result.outcome), result.detail, result.hint),
                )
                mutableSettings.update { it.copy(message = t("{0} session was not saved: {1}", providerLabel(slot), result.detail)) }
            }
        }
    }

    /**
     * Whether a harvested session is one the provider actually accepts.
     *
     * The presence of a signing cookie is not a session. An old one sits in the browser's store looking
     * exactly like a live one, which is how signing in came to report success while every request answered
     * 401 — and why pressing sign-in again only harvested the same dead cookie and reported success again.
     * One real request settles it, which is the same check the Check connection button makes.
     */
    suspend fun sessionIsAccepted(provider: ProviderType, cookieFile: Path): Boolean {
        val slot = provider.accountSlot() ?: return false
        return accountProbe.probe(probeRequest(slot, CookieSource.ofFile(cookieFile.toString()))).usable
    }

    /** Re-checks the saved session, which is also how an expired browser login gets noticed. */
    fun verifyAccount(provider: ProviderType) {
        val slot = provider.accountSlot() ?: return
        val stored = mutableSettings.value.preferences.cookiesFor(slot)
        if (!stored.isConfigured) {
            updateAccountState(
                slot,
                AccountConnectionState(
                    AccountConnectionStatus.DISCONNECTED,
                    t("No session configured yet."),
                    t("Pick a browser or a cookies.txt file, then connect."),
                ),
            )
            return
        }
        connectAccount(slot, stored)
    }

    /** Disconnecting means Noctorium forgets the account outright: session, profile name, like token, playlists. */
    fun disconnectAccount(provider: ProviderType) {
        val slot = provider.accountSlot() ?: return
        accountJobs.remove(slot)?.cancel()
        if (slot == ProviderType.SOUNDCLOUD) {
            playlistJob?.cancel()
            updatePreferences { copy(soundCloudCookies = CookieSource(), soundCloudUsername = "") }
            runCatching { credentials.remove(SOUNDCLOUD_TOKEN) }
            runCatching { credentials.remove(SOUNDCLOUD_REFRESH_TOKEN) }
            forgetLikeWrites("sc:")
            knownSoundCloudUserId = null
            knownSoundCloudFollows = null
            mutableLikes.update { state ->
                state.copy(
                    soundCloudReady = false,
                    likedKeys = state.likedKeys.filterNot { it.startsWith("sc:") }.toSet(),
                )
            }
            mutableLibrary.update { it.withoutProvider(slot).copy(needsSoundCloudUsername = true) }
        } else {
            updatePreferences { withCookies(slot, CookieSource()) }
            mutableLibrary.update { it.withoutProvider(slot) }
        }
        updateAccountState(slot, AccountConnectionState())
        mutableSettings.update { it.copy(message = t("{0} disconnected. Its playlists are gone from your library.", providerLabel(slot))) }
    }

    fun setLastFmUsername(username: String) {
        updatePreferences { copy(lastFmUsername = username.trim().take(64)) }
    }

    fun connectListenBrainz(token: String) {
        scope.launch {
            runCatching { scrobbleManager.connectListenBrainz(token) }
                .onSuccess { username ->
                    updatePreferences { copy(listenBrainzUsername = username) }
                    mutableSettings.update { it.copy(message = t("ListenBrainz connected as {0}.", username)) }
                    saveScrobblersToAccount(lastFm = false)
                }
                .onFailure { error -> mutableSettings.update { it.copy(message = error.message ?: t("Could not connect ListenBrainz")) } }
        }
    }

    fun disconnectListenBrainz() {
        scrobbleManager.disconnectListenBrainz()
        updatePreferences { copy(listenBrainzUsername = "") }
        mutableSettings.update { it.copy(message = t("ListenBrainz disconnected.")) }
    }

    fun beginLastFmLogin() = beginScrobblerLogin(AudioscrobblerSite.LAST_FM)

    fun beginLibreFmLogin() = beginScrobblerLogin(AudioscrobblerSite.LIBRE_FM)

    /**
     * Starts signing in to [site] in the browser, and waits for Noctorium to be allowed there.
     *
     * The waiting starts whether or not a browser opened. On Linux one often did not -- the call answered and
     * nothing appeared -- and sign-in stopped there, with the page's address thrown away. Now the page stays in the
     * scrobbler's state to copy into a browser or open again ([copyScrobblerSignInLink]), and allowing Noctorium on
     * it from any browser finishes the sign-in here as it would have.
     */
    private fun beginScrobblerLogin(site: AudioscrobblerSite) {
        approvalJobs.remove(site)?.cancel()
        scope.launch {
            runCatching { scrobbleManager.beginAuthorization(site) }
                .onSuccess { authorization ->
                    watchScrobblerApproval(site, authorization.token)
                    val opened = runCatching { withContext(Dispatchers.IO) { browseSecureUrl(authorization.url) } }.isSuccess
                    mutableSettings.update {
                        it.copy(
                            message = if (opened) {
                                t("Allow Noctorium on the {0} page that just opened. No page? Copy the link and open it in your browser.", site.displayName)
                            } else {
                                t("Your browser did not open. Copy the link into it, and allow Noctorium on {0} there.", site.displayName)
                            },
                        )
                    }
                }
                .onFailure { error -> mutableSettings.update { it.copy(message = error.message ?: t("Could not start {0} sign-in", site.displayName)) } }
        }
    }

    private fun watchScrobblerApproval(site: AudioscrobblerSite, token: String) {
        approvalJobs[site] = scope.launch {
            val username = runCatching { scrobbleManager.awaitApproval(site, token) }.getOrNull() ?: return@launch
            rememberScrobblerUsername(site, username)
            mutableSettings.update { it.copy(message = t("{0} connected as {1}.", site.displayName, username)) }
            if (site == AudioscrobblerSite.LAST_FM) saveScrobblersToAccount(listenBrainz = false)
        }
    }

    private fun rememberScrobblerUsername(site: AudioscrobblerSite, username: String) = updatePreferences {
        when (site) {
            AudioscrobblerSite.LAST_FM -> copy(lastFmUsername = username)
            AudioscrobblerSite.LIBRE_FM -> copy(libreFmUsername = username)
        }
    }

    /** The page to allow Noctorium on, put on the clipboard: for a browser that did not open, or one of the listener's choosing. */
    fun copyScrobblerSignInLink(site: AudioscrobblerSite) {
        val state = scrobbleManager.state.value
        val link = (if (site == AudioscrobblerSite.LAST_FM) state.lastFm else state.libreFm).approvalUrl
            ?: return mutableSettings.update { it.copy(message = t("Start {0} sign-in first.", site.displayName)) }
        runCatching { system.copyToClipboard(link) }
            .onSuccess { mutableSettings.update { it.copy(message = t("Link copied. Open it in your browser and allow Noctorium on {0}.", site.displayName)) } }
            .onFailure { mutableSettings.update { it.copy(message = t("Could not reach the clipboard. The link is {0}", link)) } }
    }

    fun configureLastFmApplication(apiKey: String, sharedSecret: String) {
        scope.launch {
            runCatching { scrobbleManager.configureLastFmApplication(apiKey, sharedSecret) }
                .onSuccess { mutableSettings.update { it.copy(message = t("Last.fm application credentials saved securely.")) } }
                .onFailure { error -> mutableSettings.update { it.copy(message = error.message ?: t("Could not save Last.fm credentials")) } }
        }
    }

    fun finishLastFmLogin() = finishScrobblerLogin(AudioscrobblerSite.LAST_FM)

    fun finishLibreFmLogin() = finishScrobblerLogin(AudioscrobblerSite.LIBRE_FM)

    private fun finishScrobblerLogin(site: AudioscrobblerSite) {
        approvalJobs.remove(site)?.cancel()
        scope.launch {
            runCatching { scrobbleManager.completeAuthorization(site) }
                .onSuccess { username ->
                    rememberScrobblerUsername(site, username)
                    mutableSettings.update { it.copy(message = t("{0} connected as {1}.", site.displayName, username)) }
                }
                .onFailure { error -> mutableSettings.update { it.copy(message = error.message ?: t("{0} approval is not complete", site.displayName)) } }
        }
    }

    fun disconnectLastFm() = disconnectScrobbler(AudioscrobblerSite.LAST_FM)

    fun disconnectLibreFm() = disconnectScrobbler(AudioscrobblerSite.LIBRE_FM)

    private fun disconnectScrobbler(site: AudioscrobblerSite) {
        approvalJobs.remove(site)?.cancel()
        scrobbleManager.disconnect(site)
        rememberScrobblerUsername(site, "")
        mutableSettings.update { it.copy(message = t("{0} disconnected.", site.displayName)) }
    }

    /** Every Discord option funnels through here, so one path keeps the live card in step with the settings. */
    fun updateDiscord(transform: (DiscordPresenceSettings) -> DiscordPresenceSettings) {
        updatePreferences { copy(discord = transform(discord)) }
        discordPresence.apply(mutableSettings.value.preferences.discord, playback.value, scope)
    }

    fun setDiscordPresence(enabled: Boolean) = updateDiscord { it.copy(enabled = enabled) }

    fun testDiscordConnection() {
        scope.launch {
            val message = discordPresence.testConnection(mutableSettings.value.preferences.discord.resolvedApplicationId())
            mutableSettings.update { it.copy(message = message) }
            discordPresence.apply(mutableSettings.value.preferences.discord, playback.value, scope)
        }
    }

    fun clearSettingsMessage() = mutableSettings.update { it.copy(message = null) }

    fun runDiagnostics() {
        if (mutableSettings.value.diagnosticsRunning) return
        scope.launch {
            mutableSettings.update { it.copy(diagnosticsRunning = true, diagnostics = emptyList()) }
            val results = ytDlp.diagnostics() + checkStorage()
            mutableSettings.update { it.copy(diagnosticsRunning = false, diagnostics = results) }
        }
    }

    private fun updatePreferences(transform: NoctoriumPreferences.() -> NoctoriumPreferences) {
        // Read and written in one step. Some of these come from the background -- a sign-in finishing, a library
        // count -- and reading first and writing after let one of them put back the settings as they were a moment
        // before, undoing a change made in between: the booster's level, for one, and the player then told the
        // old level again.
        val updated = mutableSettings.updateAndGet { it.copy(preferences = it.preferences.transform()) }.preferences
        applyAccountPreferences(updated)
        scope.launch(Dispatchers.IO) {
            val saved = settingsSaving.withLock {
                runCatching { settingsRepository.save(mutableSettings.value.preferences) }
            }
            saved.onFailure { error ->
                // Settings that quietly fail to save are the worst kind of failure: everything works, and
                // then the next launch has forgotten every choice with no clue as to why.
                SettingsLog.event("settings_save_failed", mapOf("error" to describeFailure(error)))
                mutableSettings.update {
                    it.copy(message = t("Could not save your settings: {0}", describeFailure(error)))
                }
            }
        }
    }

    private fun applyAccountPreferences(preferences: NoctoriumPreferences) {
        ytDlp.useNoctoriumEngine(preferences.noctoriumEngine)
        chosenPlayer?.useOurs = preferences.noctoriumPlayer
        // The session itself, not the flags one backend happens to want from it: turning a CookieSource
        // into yt-dlp arguments is yt-dlp's own business, and the phone reads the same source differently.
        ytDlp.useSession(ProviderType.YOUTUBE_MUSIC, preferences.youtubeCookies)
        ytDlp.useSession(ProviderType.YOUTUBE_VIDEO, preferences.youtubeCookies)
        ytDlp.useSession(ProviderType.SOUNDCLOUD, preferences.soundCloudCookies)
        ytDlp.useSoundCloudProfile(preferences.soundCloudUsername)
    }

    /** A saved session is reported as configured, never as checked — only a probe can claim that. */
    private fun describeSavedAccounts(preferences: NoctoriumPreferences) {
        mutableSettings.update {
            it.copy(
                youtubeAccount = savedAccountState(preferences.youtubeCookies),
                soundCloudAccount = savedAccountState(preferences.soundCloudCookies),
            )
        }
    }

    private fun savedAccountState(source: CookieSource): AccountConnectionState {
        // Read once into a local: Kotlin will not smart-cast a public property from another module,
        // because nothing stops that module from making it a computed one.
        val checkedAt = source.verifiedAtEpochSeconds
        return when {
            !source.isConfigured -> AccountConnectionState()
            checkedAt != null -> AccountConnectionState(
                AccountConnectionStatus.CONNECTED,
                t("Using {0} — checked {1}", source.describe(), formatCheckTime(checkedAt)),
            )
            else -> AccountConnectionState(
                AccountConnectionStatus.WARNING,
                t("Using {0} — never checked", source.describe()),
                t("Run Check connection so Noctorium can tell you whether this session really works."),
            )
        }
    }

    private fun updateAccountState(provider: ProviderType, state: AccountConnectionState) {
        mutableSettings.update {
            if (provider == ProviderType.SOUNDCLOUD) it.copy(soundCloudAccount = state) else it.copy(youtubeAccount = state)
        }
    }

    private fun probeRequest(provider: ProviderType, source: CookieSource) = AccountProbeRequest(
        provider = provider,
        cookieArguments = source.ytDlpArguments(),
        sourceLabel = source.describe(),
        browserProcessName = source.browser?.processName,
        chromiumBrowser = source.browser?.chromium == true,
        cookieFile = source.cookieFile.takeIf(String::isNotBlank)?.let(Path::of),
        profileNamed = source.profile.isNotBlank(),
    )

    private suspend fun checkBackend(name: String, path: Path?, purpose: String): DiagnosticResult =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            if (path == null) return@withContext DiagnosticResult(name, t("{0} — not found", purpose), DiagnosticLevel.FAIL)
            val detail = runCatching {
                val process = ProcessBuilder(path.toString(), "--version").redirectErrorStream(true).start()
                if (!process.waitFor(8, TimeUnit.SECONDS)) {
                    process.destroyForcibly()
                    error("timed out")
                }
                process.inputStream.bufferedReader().useLines { lines -> lines.firstOrNull { it.isNotBlank() } }.orEmpty()
                    .take(90)
            }.getOrElse { error -> t("Found, but check failed: {0}", error.message) }
            DiagnosticResult(
                name,
                detail.ifBlank { t("Available at {0}", path) },
                if (detail.startsWith("Found, but")) DiagnosticLevel.WARNING else DiagnosticLevel.PASS,
            )
        }

    private suspend fun checkStorage(): DiagnosticResult = kotlinx.coroutines.withContext(Dispatchers.IO) {
        runCatching {
            val directory = SettingsRepository.defaultSettingsPath()?.parent ?: error("No settings directory")
            Files.createDirectories(directory)
            check(Files.isWritable(directory)) { t("Directory is read-only") }
            DiagnosticResult(t("Storage"), t("Writable: {0}", directory), DiagnosticLevel.PASS)
        }.getOrElse { DiagnosticResult(t("Storage"), it.message ?: t("Storage check failed"), DiagnosticLevel.FAIL) }
    }

    fun loadLyrics(track: Track, forceRefresh: Boolean = false) {
        val lookupKey = track.lyricsLookupKey()
        val current = mutableLyrics.value
        if (!forceRefresh && current.trackKey == lookupKey && (current.loading || current.outcomes.isNotEmpty())) return
        lyricsJob?.cancel()
        lyricsTrack = track
        mutableLyrics.value = LyricsUiState(
            trackKey = lookupKey,
            loading = true,
            outcomes = lyricsRepository.providerIds.map { provider ->
                LyricsProviderOutcome(provider, LyricsProviderStatus.SEARCHING)
            },
        )
        lyricsJob = scope.launch {
            val outcomes = lyricsRepository.findAll(track, forceRefresh)
            val opening = outcomes.firstOrNull { mutableLyricsPageHere.value && it.provider == LyricsProviderId.GENIUS && it.result != null }
                ?: openingLyrics(outcomes, mutableSettings.value.preferences.lyricsProvider)
            mutableLyrics.value = LyricsUiState(
                trackKey = lookupKey,
                loading = false,
                outcomes = outcomes,
                selectedProvider = opening?.provider,
                errorMessage = if (opening == null) t("No lyrics provider found a match for this track.") else null,
            )
        }
    }

    /**
     * Shows [provider]'s lyrics, and makes it the source every later song opens on when it has an answer.
     *
     * One choice rather than two. Picking a source only for the song in front of you, while Settings held
     * a separate preference that the next song ignored anyway, is what made switching a trip to Settings
     * that did not stick.
     */
    fun selectLyricsProvider(provider: LyricsProviderId) {
        if (provider != LyricsProviderId.GENIUS) mutableLyricsPageHere.value = false
        if (mutableLyrics.value.outcomes.any { it.provider == provider }) {
            mutableLyrics.update { it.copy(selectedProvider = provider) }
        }
        if (mutableSettings.value.preferences.lyricsProvider != provider) {
            updatePreferences { copy(lyricsProvider = provider) }
        }
    }

    /** The song the lyrics shown were looked up for. */
    @Volatile private var lyricsTrack: Track? = null
    private val mutableLyricsPageHere = MutableStateFlow(false)

    /** Whether the page Genius keeps its lyrics on is open in the lyrics panel. It stays so from song to song, until it is put away. */
    val lyricsPageHere: StateFlow<Boolean> = mutableLyricsPageHere.asStateFlow()

    fun showLyricsPageHere(show: Boolean) {
        mutableLyricsPageHere.value = show
    }

    /** Looks for the song's own page on Genius once Genius is the source shown, and never before. */
    private fun observeLyricsPage() {
        scope.launch {
            mutableLyrics.map { lyrics -> lyrics.trackKey to lyrics.outcomes.firstOrNull { it.provider == lyrics.selectedProvider && it.result?.pageSought == false } }
                .distinctUntilChanged()
                .collectLatest { (key, outcome) ->
                    val track = lyricsTrack?.takeIf { it.lyricsLookupKey() == key } ?: return@collectLatest
                    if (outcome == null) return@collectLatest
                    val sought = lyricsRepository.withPage(track, outcome)
                    mutableLyrics.update { now -> if (now.trackKey != key) now else now.copy(outcomes = now.outcomes.map { if (it.provider == sought.provider) sought else it }) }
                }
        }
    }

    private val letters = app.noctorium.lyrics.Letters()

    /** Whether lyrics in another script have a second line in Latin letters under each: see [app.noctorium.lyrics.Letters]. */
    fun setLyricsInLatin(on: Boolean) = updatePreferences { copy(lyricsInLatin = on) }

    /** Adds the Latin letters to the lyrics shown, or takes them off, so every player only has to draw what is there. */
    private fun observeLyricsLetters() {
        scope.launch {
            combine(mutableLyrics, mutableSettings.map { it.preferences.lyricsInLatin }.distinctUntilChanged()) { lyrics, on -> lyrics to on }.collectLatest { (lyrics, on) ->
                val lines = lyrics.outcomes.firstOrNull { it.provider == lyrics.selectedProvider }?.result?.lines.orEmpty()
                if (!on) return@collectLatest mutableLyrics.update { it.withLetters(null) { null } }
                if (lyrics.lettersProblem != null || !lyrics.foreign || lines.any { it.romanised != null }) return@collectLatest
                val latin = letters.of(lines.map { it.text })
                mutableLyrics.update { now ->
                    if (now.trackKey != lyrics.trackKey) now
                    else if (latin == null) now.copy(lettersProblem = t("Latin letters could not be had right now."))
                    else now.withLetters(lyrics.selectedProvider, latin::getOrNull)
                }
            }
        }
    }

    /** With [letter] for each line of [provider]'s lyrics, or of everybody's for null. */
    private fun LyricsUiState.withLetters(provider: LyricsProviderId?, letter: (Int) -> String?) = copy(
        lettersProblem = null,
        outcomes = outcomes.map { outcome ->
            val result = outcome.result
            if (result == null || (provider != null && outcome.provider != provider)) outcome
            else outcome.copy(result = result.copy(lines = result.lines.mapIndexed { index, line -> line.copy(romanised = letter(index)) }))
        },
    )

    /** Goes back to opening every song on whichever source has the best answer. */
    fun clearPreferredLyricsProvider() {
        if (mutableSettings.value.preferences.lyricsProvider != null) {
            updatePreferences { copy(lyricsProvider = null) }
        }
    }

    fun openExternalUrl(url: String) {
        scope.launch(Dispatchers.IO) {
            runCatching {
                browseSecureUrl(url)
            }.onFailure { error ->
                // Said where the lyrics are, which is where most of these opens come from, and as a notice,
                // which is shown wherever a page was opened from -- a song's menu, a playlist, Settings.
                mutableLyrics.update { it.copy(errorMessage = error.message ?: t("Could not open the lyrics source")) }
                libraryNotice(t("Could not open that page: {0}", error.message ?: t("no browser answered")))
            }
        }
    }

    private fun browseSecureUrl(url: String) = system.openUrl(url)

    fun refreshHome() {
        // An earlier fetch still running must not land on top of this one.
        homeFetch?.cancel()
        homeFetch = scope.launch {
            mutableUi.update { it.copy(homeLoading = true) }
            val homeProviders = providers.filter { it.type != ProviderType.YOUTUBE_VIDEO }
            // Personal rows first: what the account actually holds beats a canned search query.
            val personal = async { runCatching { personalHomeSections() }.getOrDefault(emptyList()) }
            val taste = async { runCatching { tasteHomeSections() }.getOrDefault(emptyList()) }
            val results = homeProviders.map { provider -> async { runCatching { provider.getHome() } } }.awaitAll()
            val discovery = results.flatMap { it.getOrDefault(emptyList()) }
            val services = personal.await() + taste.await() + discovery
            makeDiscoveryIfDue()
            playHistory.loaded.first { it }
            val sections = ownHomeSections() + services
            val error = if (services.isEmpty()) results.firstNotNullOfOrNull { it.exceptionOrNull()?.let(::explainFailure) } else null
            rawHomeSections = sections
            mutableUi.update { it.copy(homeSections = sections.map { section -> section.edited(it.trackEdits) }, homeLoading = false, errorMessage = error) }
        }
    }

    /** Home's own rows: what is new from the artists followed, and what was played on this day. */
    private fun ownHomeSections(today: java.time.LocalDate = java.time.LocalDate.now()): List<HomeSection> = buildList {
        val found = releaseBook?.found.orEmpty().map { it.release }
        val subtitle = t("From the artists you follow")
        fun row(id: String, title: String, under: String, songs: List<Track> = emptyList(), albums: List<Playlist> = emptyList()) {
            if (songs.isNotEmpty() || albums.isNotEmpty()) add(HomeSection(id, title, ProviderType.LOCAL, under, songs, albums))
        }
        row(NEW_RELEASES_ROWS + "songs", t("New songs"), subtitle, songs = found.mapNotNull { it.track })
        row(NEW_RELEASES_ROWS + "albums", t("New albums and singles"), subtitle, albums = found.mapNotNull { it.album })
        val (month, year) = onThisDayDates(today)
        fun day(id: String, title: String, date: java.time.LocalDate?) = date?.let {
            row(ON_THIS_DAY_ROWS + id, title, app.noctorium.history.historyDayLabel(it, today), songs = songsPlayedOn(it, playHistory.entries.value).take(ON_THIS_DAY_SONGS))
        }
        day("month", t("A month ago today"), month)
        day("year", t("A year ago today"), year)
    }

    /** Home's own rows again, the services' left as they are: something new was found, or it is another day. */
    private fun showOwnHomeSections() {
        if (homeFetch?.isActive == true) return
        rawHomeSections = ownHomeSections() + rawHomeSections.filterNot { it.id.startsWith(OWN_ROWS) }
        mutableUi.update { it.copy(homeSections = rawHomeSections.map { section -> section.edited(it.trackEdits) }) }
    }

    /**
     * Asks after the artists followed who have not been asked after for a day, a few at a time, and puts what is new on
     * Home. One just followed is asked after at once, so that what comes out from now on is what is new.
     */
    private suspend fun lookForNewReleases() = releasesLook.withLock {
        val followed = mutableSettings.value.preferences.followedArtists
        val kept = releaseBook ?: withContext(Dispatchers.IO) { releaseBooks.load() }.also { releaseBook = it }
        var book = NewReleases.tidied(kept, followed, System.currentTimeMillis())
        val before = book.found.mapTo(HashSet()) { it.release.id }
        NewReleases.due(book, followed, System.currentTimeMillis(), MOST_ARTISTS_ASKED).chunked(3).forEach { few ->
            val answers = supervisorScope { few.map { artist -> async { artist to runCatching { releasesOf(artist) }.getOrNull() } }.awaitAll() }
            answers.forEach { (artist, rows) -> book = NewReleases.look(book, artist, rows, System.currentTimeMillis()) }
        }
        if (book != kept) {
            releaseBook = book
            withContext(Dispatchers.IO) { runCatching { releaseBooks.save(book) } }
        }
        showOwnHomeSections()
        val new = book.found.filter { it.release.id !in before }
        if (new.isNotEmpty() && mutableSettings.value.preferences.announceReleases) mutableReleaseNews.tryEmit(new)
    }

    /** What [artist] has out, as their service lists it, or null where it cannot be asked. */
    private suspend fun releasesOf(artist: FollowedArtist): List<List<Release>>? = when (artist.provider) {
        ProviderType.SOUNDCLOUD ->
            artist.page?.let { soundCloudAccount.userTracks(it, soundCloudClientIds.clientId(), limit = 50) }?.let { songs -> listOf(songs.map { Release(track = it) }) }
        ProviderType.YOUTUBE_MUSIC -> innertubeKeys.keys()?.let { keys ->
            val session = youTubeSession() ?: YouTubeSession(keys, null)
            val channel = artist.id.ifEmpty {
                youTubeSongSearch(artist.name, 5).firstOrNull { song -> song.artists.any { namesMatch(it.name, artist.name) } }
                    ?.let { youTubeMusic.artistOf(it.id, session) }?.takeIf { namesMatch(it.name, artist.name) }?.channelId
            }
            // Their albums and singles are rows of their own; the playlists they are on are not theirs.
            channel?.let { youTubeMusic.artistPage(it, session) }?.shelves?.map { row ->
                row.playlists.filter { it.id.startsWith("OLAK") || it.id.startsWith("MPRE") }.map { Release(album = it.copy(ownerName = artist.name)) }
            }
        }
        else -> providers.firstOrNull { it.type == artist.provider }?.let { provider ->
            val page = if (artist.id.isNotEmpty()) Playlist(artist.id, artist.name, artist.provider)
            else provider.search(artist.name).playlists.filter { it.isArtistPage() }.let { pages ->
                pages.firstOrNull { it.title.equals(artist.name, ignoreCase = true) } ?: pages.firstOrNull { namesMatch(it.title, artist.name) }
            }
            page?.let { found -> provider.newestReleases(found) }
                ?.takeIf { rows -> rows.any { it.isNotEmpty() } }
                ?.map { row -> row.map { Release(album = it.copy(ownerName = it.ownerName ?: artist.name)) } }
        }
    }

    fun setAnnounceReleases(on: Boolean) = updatePreferences { copy(announceReleases = on) }

    // --- Pinned to Home, and the listener's own titles ---

    /** Pins [track] to the top of Home, or takes it off again. */
    fun togglePin(track: Track) {
        rawPinned = togglePinned(rawPinned, track)
        val pinned = rawPinned
        mutableUi.update { it.copy(pinnedTracks = pinned.edited(it.trackEdits)) }
        scope.launch(Dispatchers.IO) { runCatching { pinnedRepository.save(pinned) } }
    }

    fun isPinned(track: Track): Boolean = rawPinned.isPinned(track)

    /**
     * Writes down what [track] is really called. Blank fields keep the service's own; both blank forgets
     * the edit. Every list on screen, the queue and whatever is playing pick the change up at once, and
     * the next scrobble and listen are counted under the corrected name.
     */
    fun editTrack(track: Track, title: String?, artist: String?) {
        val edits = mutableUi.value.trackEdits.withEdit(track, TrackEdit(title, artist))
        val shown = track.edited(edits).let { edited ->
            // A cleared edit has to show the service's own words again, which the edited copy the caller
            // holds no longer has. The raw lists still do.
            if (edits[track.queueKey] == null) rawTrack(track.queueKey) ?: edited else edited
        }
        mutableUi.update {
            it.copy(
                trackEdits = edits,
                recentTracks = rawRecent.edited(edits),
                pinnedTracks = rawPinned.edited(edits),
                homeSections = rawHomeSections.map { section -> section.edited(edits) },
                searchResults = it.searchResults.copy(tracks = rawSearchTracks.edited(edits)),
            )
        }
        queue.replace(track.queueKey, shown)
        scope.launch(Dispatchers.IO) { runCatching { editsRepository.save(edits) } }
    }

    fun clearTrackEdit(track: Track) = editTrack(track, null, null)

    /** The service's own version of a track that is on screen somewhere, for undoing an edit. */
    private fun rawTrack(queueKey: String): Track? =
        rawRecent.firstOrNull { it.queueKey == queueKey }
            ?: rawPinned.firstOrNull { it.queueKey == queueKey }
            ?: rawSearchTracks.firstOrNull { it.queueKey == queueKey }
            ?: rawHomeSections.asSequence().flatMap { it.tracks }.firstOrNull { it.queueKey == queueKey }

    fun setSkipNonMusic(enabled: Boolean) = updatePreferences { copy(skipNonMusic = enabled) }

    /** Which engine finds songs: Noctorium's own, or the original. Songs found already stay as they are. */
    fun setNoctoriumEngine(enabled: Boolean) = updatePreferences { copy(noctoriumEngine = enabled) }

    /** Which player plays: Noctorium's own, or the standard one (mpv, Media3). Followed from the next song. */
    fun setNoctoriumPlayer(enabled: Boolean) = updatePreferences { copy(noctoriumPlayer = enabled) }

    /** Why the last song played on the standard player though Noctorium's was chosen; null when it did not. */
    val playerFallback: StateFlow<String?> = chosenPlayer?.fallback ?: MutableStateFlow<String?>(null).asStateFlow()

    // --- The parts of a YouTube video that are not the music ---

    private var skipJob: Job? = null

    /**
     * Follows the track that is playing and, for a YouTube video, asks SponsorBlock what to jump past.
     *
     * Only YouTube videos: a YouTube Music track is the recording and nothing else, and SoundCloud has no
     * such map. The list is fetched once per track and consulted on every position the player reports;
     * see [SegmentSkipper] for why a segment is skipped once and then left alone.
     */
    private fun observeNonMusicSegments() {
        scope.launch {
            playback
                .map { it.track?.takeIf { track -> track.provider == ProviderType.YOUTUBE_VIDEO }?.id }
                .distinctUntilChanged()
                .collect { videoId ->
                    skipJob?.cancel()
                    skipping.value = false
                    skipJob = videoId?.let { id -> launch { skipNonMusicIn(id) } }
                }
        }
    }

    /** What rests while nobody looks: how often the player says where it is, and Connect listening for other devices. */
    private fun observeOnScreen() {
        scope.launch {
            // A crossfade starts by the place in the song, skipping does too, and what streams it or shows it elsewhere reads it.
            combine(onScreen, skipping, mutableSettings.map { it.preferences.run { crossfadeSeconds > 0 || streamWidgets.enabled || remoteControl.enabled } }) { seen, skips, needed ->
                seen || skips || needed
            }.distinctUntilChanged().collect { followed -> runCatching { player.setFollowed(followed) } }
        }
        scope.launch {
            combine(onScreen, playback.map { it.isPlaying || it.status == PlaybackStatus.RESOLVING }, connect.map { it.target != null || it.controlledBy != null }) { seen, playing, busy ->
                !seen && !playing && !busy
            }.distinctUntilChanged().collect(connectManager::setQuiet)
        }
    }

    private suspend fun skipNonMusicIn(videoId: String) {
        if (!mutableSettings.value.preferences.skipNonMusic) return
        val segments = runCatching { sponsorBlock.segmentsFor(videoId) }.getOrDefault(emptyList())
        if (segments.isEmpty()) return
        PlaybackLog.event("segments_known", mapOf("video" to videoId, "count" to segments.size))
        var skipper = SegmentSkipper(segments)
        var loops = playback.value.loops
        skipping.value = true
        playback.collect { state ->
            if (!mutableSettings.value.preferences.skipNonMusic || state.status != PlaybackStatus.PLAYING) return@collect
            // Round again on repeat-one: the segments are back, so the skips are too.
            if (state.loops != loops) {
                loops = state.loops
                skipper = SegmentSkipper(segments)
            }
            // In a room the song plays through for everyone.
            val segment = skipper.skipFrom(state.positionMs)?.takeUnless { inRoom() } ?: return@collect
            PlaybackLog.event(
                "segment_skipped",
                mapOf("video" to videoId, "category" to segment.category, "from" to state.positionMs, "to" to segment.endMs),
            )
            player.seekTo(segment.endMs)
        }
    }

    /**
     * The account's own SoundCloud playlists, or null when the session cannot provide them and the public
     * page listing should be used instead.
     */
    private suspend fun soundCloudOwnPlaylists(): List<Playlist>? {
        val token = soundCloudToken()
        if (token.isNullOrBlank()) return null
        val userId = soundCloudUserId(token) ?: return null
        val own = runCatching {
            playlistClient.list(
                userId = userId,
                token = token,
                clientId = soundCloudClientIds.clientId(),
                cookies = withContext(Dispatchers.IO) { soundCloudCookies() },
            )
        }.getOrDefault(emptyList())
        if (own.isEmpty()) return null
        // The likes page is a listing rather than a playlist, so it is added alongside rather than by the API.
        val username = mutableSettings.value.preferences.soundCloudUsername
        val likes = if (username.isBlank()) emptyList() else listOf(
            Playlist(
                id = "likes",
                title = t("Liked tracks"),
                provider = ProviderType.SOUNDCLOUD,
                ownerName = username,
                sourceUrl = "https://soundcloud.com/$username/likes",
            ),
        )
        return own + likes
    }

    /** Rows built from the signed-in account rather than from a search. */
    /**
     * Rows from the taste chosen in the setup -- an artist's songs, a mood's -- for somebody new, while there is too
     * little history for Home to know them by. They step back once [TASTE_ROWS_UNTIL] songs have been played.
     */
    private suspend fun tasteHomeSections(): List<HomeSection> = supervisorScope {
        val taste = mutableSettings.value.preferences.taste
        if (taste.isEmpty || history.value.size >= TASTE_ROWS_UNTIL) return@supervisorScope emptyList()
        val artists = taste.artists.take(4).map { name ->
            async { HomeSection("taste:artist:$name", t("For you: {0}", name), ProviderType.YOUTUBE_MUSIC, t("Because you like them"), youTubeSongSearch(name, 12)) }
        }
        val moods = taste.moods.take(3).map { mood ->
            async { HomeSection("taste:mood:${mood.name}", t("{0} mix", mood.label), ProviderType.YOUTUBE_MUSIC, t("A mood you chose"), youTubeSongSearch(mood.search, 12)) }
        }
        (artists + moods).mapNotNull { runCatching { it.await() }.getOrNull()?.takeIf { row -> row.tracks.isNotEmpty() } }
    }

    private suspend fun personalHomeSections(): List<HomeSection> = supervisorScope {
        val username = mutableSettings.value.preferences.soundCloudUsername
        if (username.isBlank()) return@supervisorScope emptyList()
        val token = soundCloudToken()

        val feed = token?.takeIf(String::isNotBlank)?.let { key ->
            async { runCatching { soundCloudAccount.stream(key, limit = 20) }.getOrDefault(emptyList()) }
        }
        val likes = async {
            // The account first, the backend second, for the same reason the library reads likes that
            // way: NewPipe refuses a likes page before making a request, so on a phone this row simply
            // never appeared. yt-dlp reads it perfectly well, which is why it is still asked when the
            // account cannot answer.
            val viaApi = token?.takeIf(String::isNotBlank)?.let { key ->
                runCatching { soundCloudAccount.likes(key, limit = 20) }.getOrNull()
            }
            viaApi ?: runCatching {
                ytDlp.listTracks(ProviderType.SOUNDCLOUD, "https://soundcloud.com/$username/likes", limit = 20)
            }.getOrDefault(emptyList())
        }

        buildList {
            feed?.await()?.takeIf { it.isNotEmpty() }?.let { tracks ->
                add(
                    HomeSection(
                        id = "soundcloud:stream",
                        title = t("From the people you follow"),
                        subtitle = t("Your SoundCloud stream"),
                        provider = ProviderType.SOUNDCLOUD,
                        tracks = tracks,
                    ),
                )
            }
            likes.await().takeIf { it.isNotEmpty() }?.let { tracks ->
                add(
                    HomeSection(
                        id = "soundcloud:likes",
                        title = t("Your likes"),
                        subtitle = t("Tracks you liked on SoundCloud"),
                        provider = ProviderType.SOUNDCLOUD,
                        tracks = tracks,
                    ),
                )
            }
        }
    }

    /**
     * Searches for [text] as typed, bangs and all: `!ytm daft punk` or `daft punk !sc` searches that one service
     * for "daft punk", whatever the search page is set to, and [AppUiState.searchBang] says which bang is in
     * force. See [SearchBangs].
     */
    fun search(text: String) {
        val parsed = SearchBangs.parse(text)
        val query = parsed.query
        /*
         * A pending search counts as a loading search.
         *
         * This flag used to be raised after the debounce, which left a third of a second where the
         * query was new, the results were empty and nothing was in flight. The search screen drew that
         * state exactly as it reads: "Nothing found", flashing it on every keystroke before a single
         * request had been made.
         */
        if (mutableUi.value.searchKind == SearchKind.RADIO) {
            searchRadio(text)
            return
        }
        // A TikTok link is never searched as words: pasted, it is opened at once; typed out, it waits for Enter.
        app.noctorium.social.TikTok.findLink(text)?.let { link ->
            val before = mutableUi.value.searchQuery.trim()
            val pasted = before.isEmpty() || !text.trim().startsWith(before) || text.trim().length - before.length >= 8
            searchJob?.cancel()
            mutableUi.update { it.copy(searchQuery = text, searchBang = null, searchLoading = false, errorMessage = null, searchResults = SearchResults()) }
            if (pasted) openTikTok(link)
            return
        }
        if (playsAsLink(text)) return
        // A link still being typed out waits for Enter (see openSearchLink): searched as words it finds only junk.
        if (playsLinksFromSearch(text)) {
            searchJob?.cancel()
            mutableUi.update { it.copy(searchQuery = text, searchBang = null, searchLoading = false, errorMessage = null, searchResults = SearchResults()) }
            return
        }
        if (mutableUi.value.searchKind == SearchKind.ARTISTS) {
            searchArtists(text)
            return
        }
        if (mutableUi.value.searchKind == SearchKind.PLAYLISTS) {
            searchPlaylistsNamed(text)
            return
        }
        if (mutableUi.value.searchKind == SearchKind.LYRICS) {
            searchLyricsLine(text)
            return
        }
        // People are found by the account's own search, shown from [people] rather than the search results.
        if (mutableUi.value.searchKind == SearchKind.USERS) {
            searchJob?.cancel()
            mutableUi.update { it.copy(searchQuery = text, searchBang = null, searchLoading = false, errorMessage = null, searchResults = SearchResults()) }
            searchPeople(text)
            return
        }
        mutableUi.update { it.copy(searchQuery = text, searchBang = parsed.bang, searchLoading = query.isNotBlank()) }
        searchJob?.cancel()
        searchJob = scope.launch {
            if (query.isBlank()) {
                mutableUi.update { it.copy(searchResults = SearchResults(), searchLoading = false, errorMessage = null) }
                return@launch
            }
            val mode = parsed.mode ?: mutableUi.value.searchMode
            val cacheKey = "$mode\u0000$query"
            // The same words again a moment later -- going back, a letter typed and deleted -- answer at once.
            searchCache[cacheKey]?.takeIf { System.currentTimeMillis() - it.first < SEARCH_CACHE_MS }?.let { (_, kept) ->
                rawSearchTracks = kept.tracks
                mutableUi.update { it.copy(searchLoading = false, errorMessage = null, searchResults = kept.copy(tracks = kept.tracks.edited(it.trackEdits))) }
                return@launch
            }
            kotlinx.coroutines.delay(350)
            mutableUi.update { it.copy(errorMessage = null) }
            val selectedProviders = searchProviders(mode)
            val answered = MutableList<Result<SearchResults>?>(selectedProviders.size) { null }
            val arrivals = kotlinx.coroutines.channels.Channel<Pair<Int, Result<SearchResults>>>(selectedProviders.size)
            selectedProviders.forEachIndexed { at, provider ->
                launch { arrivals.send(at to runCatching { kotlinx.coroutines.withTimeout(SEARCH_SERVICE_TIMEOUT_MS) { provider.search(query) } }) }
            }
            // Each service's songs shown as it answers, rather than all of them once the slowest has.
            repeat(selectedProviders.size) {
                val (at, attempt) = arrivals.receive()
                answered[at] = attempt
                if (answered.any { it == null }) {
                    val sofar = answered.map { it?.getOrNull() ?: SearchResults() }
                    val playable = interleave(sofar.map(SearchResults::tracks)).filterNot { needsMatching(it) }
                    rawSearchTracks = playable
                    mutableUi.update {
                        it.copy(
                            searchLoading = true,
                            searchResults = SearchResults(
                                tracks = playable.edited(it.trackEdits),
                                artists = interleave(sofar.map(SearchResults::artists)),
                                albums = interleave(sofar.map(SearchResults::albums)),
                                playlists = interleave(sofar.map(SearchResults::playlists)),
                            ),
                        )
                    }
                }
            }
            val attempts = answered.map { it!! }
            val results = attempts.map { it.getOrDefault(SearchResults()) }
            val found = interleave(results.map(SearchResults::tracks))
            val unsure = found.filter { needsMatching(it) }
            // What can be played is shown at once; the rest once YouTube Music is known to have it.
            rawSearchTracks = found - unsure.toSet()
            mutableUi.update {
                it.copy(
                    searchLoading = unsure.isNotEmpty(),
                    errorMessage = if (results.all { result -> result.tracks.isEmpty() })
                        attempts.firstNotNullOfOrNull { attempt -> attempt.exceptionOrNull()?.let(::explainFailure) }
                    else null,
                    searchResults = SearchResults(
                        tracks = rawSearchTracks.edited(it.trackEdits),
                        artists = interleave(results.map(SearchResults::artists)),
                        albums = interleave(results.map(SearchResults::albums)),
                        playlists = interleave(results.map(SearchResults::playlists)),
                    ),
                )
            }
            if (unsure.isNotEmpty()) {
                rawSearchTracks = findable(found)
                mutableUi.update {
                    it.copy(searchLoading = false, searchResults = it.searchResults.copy(tracks = rawSearchTracks.edited(it.trackEdits)))
                }
            }
            // Only a search every service answered is kept: one that failed is asked again next time.
            if (attempts.all { it.isSuccess }) {
                val kept = mutableUi.value.searchResults.copy(tracks = rawSearchTracks)
                searchCache[cacheKey] = System.currentTimeMillis() to kept
                if (searchCache.size > SEARCH_CACHE_SIZE) searchCache.remove(searchCache.keys.first())
            }
        }
    }

    /** Recent searches by mode and words, with when they were made. See [SEARCH_CACHE_MS]. */
    private val searchCache = java.util.Collections.synchronizedMap(LinkedHashMap<String, Pair<Long, SearchResults>>())

    /**
     * A link pasted into the search box, played at once when the listener has said so: what the Link page does, with
     * no page in between. Only a paste -- the box empty, or the whole link arriving at once -- so a link being typed
     * out is not played half way. True when it was taken as a link.
     */
    private fun playsAsLink(text: String): Boolean {
        if (!mutableSettings.value.preferences.playLinksFromSearch) return false
        val before = mutableUi.value.searchQuery.trim()
        val trimmed = text.trim()
        if (!(trimmed.startsWith("http://") || trimmed.startsWith("https://") || trimmed.startsWith("www."))) return false
        if (findMusicLink(trimmed) == null) return false
        // Typing is the box's words growing a little; a link pasted over another link replaces them whole.
        if (before.isNotEmpty() && trimmed.startsWith(before) && trimmed.length - before.length < 8) return false
        searchJob?.cancel()
        mutableUi.update { it.copy(searchQuery = text, searchBang = null, searchLoading = false, errorMessage = null, searchResults = SearchResults()) }
        openLink(trimmed, LinkAction.PLAY)
        // What came of it, said where the search was: the Link page is not open to say it.
        searchJob = scope.launch {
            val done = linkState.first { it.status == LinkStatus.DONE || it.status == LinkStatus.FAILED }
            if (done.status == LinkStatus.FAILED) mutableUi.update { it.copy(errorMessage = done.message) }
        }
        return true
    }

    /**
     * Artists for [text]: each service's own artists where it has them, as the pages [openArtist] opens, and for the
     * rest the artists of the songs found, so every service in the search has its artists here.
     */
    private fun searchArtists(text: String) {
        val parsed = SearchBangs.parse(text)
        val query = parsed.query
        mutableUi.update { it.copy(searchQuery = text, searchBang = parsed.bang, searchLoading = query.isNotBlank(), errorMessage = null) }
        searchJob?.cancel()
        searchJob = scope.launch {
            if (query.isBlank()) {
                mutableUi.update { it.copy(searchResults = SearchResults(), searchLoading = false) }
                return@launch
            }
            kotlinx.coroutines.delay(350)
            val mode = parsed.mode ?: mutableUi.value.searchMode
            val found = searchProviders(mode)
                .map { provider -> async { runCatching { artistPagesFor(provider, query) }.getOrDefault(emptyList()) } }
                .awaitAll()
            val pages = interleave(found).distinctBy { it.playlistKey }
            mutableUi.update {
                it.copy(
                    searchLoading = false,
                    errorMessage = null,
                    searchResults = SearchResults(
                        artists = pages.map { page -> Artist(page.id, page.title, page.provider) },
                        playlists = pages,
                    ),
                )
            }
        }
    }

    /**
     * Songs for a line of their words. YouTube Music's own search matches lyrics as well as names -- "waiting in a car
     * waiting for a ride in the dark" finds Midnight City first -- so the line goes there, whatever service the search
     * page is set to: no other service matches words inside songs.
     */
    private fun searchLyricsLine(text: String) {
        val line = text.trim()
        mutableUi.update { it.copy(searchQuery = text, searchBang = null, searchLoading = line.isNotBlank(), errorMessage = null) }
        searchJob?.cancel()
        searchJob = scope.launch {
            if (line.isBlank()) {
                mutableUi.update { it.copy(searchResults = SearchResults(), searchLoading = false) }
                return@launch
            }
            kotlinx.coroutines.delay(350)
            val found = runCatching { youTubeSongSearch(line, 30) }
            rawSearchTracks = found.getOrDefault(emptyList())
            mutableUi.update {
                it.copy(
                    searchLoading = false,
                    errorMessage = found.exceptionOrNull()?.let(::explainFailure),
                    searchResults = SearchResults(tracks = rawSearchTracks.edited(it.trackEdits)),
                )
            }
        }
    }

    /** Playlists for [text] from the services the search page asks, as the results' playlists. */
    private fun searchPlaylistsNamed(text: String) {
        val parsed = SearchBangs.parse(text)
        val query = parsed.query
        mutableUi.update { it.copy(searchQuery = text, searchBang = parsed.bang, searchLoading = query.isNotBlank(), errorMessage = null) }
        searchJob?.cancel()
        searchJob = scope.launch {
            if (query.isBlank()) {
                mutableUi.update { it.copy(searchResults = SearchResults(), searchLoading = false) }
                return@launch
            }
            kotlinx.coroutines.delay(350)
            // Each service's playlists appear as they come: one slow service holds up none of the others.
            val mode = parsed.mode ?: mutableUi.value.searchMode
            val providers = searchProviders(mode)
            val answers = arrayOfNulls<List<Playlist>>(providers.size)
            val lock = Any()
            providers.mapIndexed { index, provider ->
                async {
                    val found = withTimeoutOrNull(PLAYLIST_SEARCH_WAIT_MS) { runCatching { playlistsFor(provider, query) }.getOrNull() }.orEmpty()
                    val sofar = synchronized(lock) {
                        answers[index] = found
                        interleave(answers.map { it.orEmpty() }).distinctBy { it.playlistKey }
                    }
                    mutableUi.update { it.copy(errorMessage = null, searchResults = SearchResults(playlists = sofar)) }
                }
            }.awaitAll()
            mutableUi.update { it.copy(searchLoading = false) }
        }
    }

    /** Playlists for [text], from the services the search page asks, without the search page: for a car or a TV too. */
    suspend fun searchPlaylistsQuietly(text: String): List<Playlist> {
        val parsed = SearchBangs.parse(text)
        if (parsed.query.isBlank()) return emptyList()
        val mode = parsed.mode ?: mutableUi.value.searchMode
        val found = kotlinx.coroutines.coroutineScope {
            searchProviders(mode).map { provider ->
                async { withTimeoutOrNull(PLAYLIST_SEARCH_WAIT_MS) { runCatching { playlistsFor(provider, parsed.query) }.getOrNull() }.orEmpty() }
            }.awaitAll()
        }
        return interleave(found).distinctBy { it.playlistKey }
    }

    /** One service's playlists for [query]: its own playlist search where it has one, else the playlists a search finds. */
    private suspend fun playlistsFor(provider: MusicProvider, query: String): List<Playlist> = when (provider.type) {
        ProviderType.YOUTUBE_MUSIC -> {
            val keys = innertubeKeys.keys()
            if (keys == null) emptyList() else youTubeMusic.searchPlaylists(query, PLAYLISTS_PER_SERVICE, youTubeSession() ?: YouTubeSession(keys, null))
        }
        ProviderType.SOUNDCLOUD -> soundCloudAccount.searchPlaylists(query, soundCloudClientIds.clientId(), PLAYLISTS_PER_SERVICE)
        // YouTube Music's answer already holds YouTube's playlists.
        ProviderType.YOUTUBE_VIDEO, ProviderType.LOCAL, ProviderType.RADIO -> emptyList()
        else -> provider.search(query).playlists.filter { !it.isArtistPage() && !it.isAlbumPage() }.take(PLAYLISTS_PER_SERVICE)
    }

    /** One service's artists for [query], as pages. */
    private suspend fun artistPagesFor(provider: MusicProvider, query: String): List<Playlist> = when (provider.type) {
        // SoundCloud's people search lists anybody near the words: only those who are the artist asked for.
        ProviderType.SOUNDCLOUD -> soundCloudAccount.searchUsers(query, soundCloudClientIds.clientId()).filter { namesMatch(it.name, query) }.map { user ->
            artistNamed(user.name, ProviderType.SOUNDCLOUD).copy(
                sourceUrl = "${user.permalinkUrl.trimEnd('/')}/tracks",
                artworkUrl = user.avatarUrl,
            )
        }
        ProviderType.SPOTIFY, ProviderType.APPLE_MUSIC, ProviderType.DEEZER, ProviderType.TIDAL, ProviderType.BANDCAMP ->
            provider.search(query).playlists.filter { it.isArtistPage() }.take(ARTISTS_PER_SERVICE)
        ProviderType.LOCAL, ProviderType.RADIO -> emptyList()
        // YouTube Music and YouTube find songs, not artists: their songs' artists are who they found.
        else -> provider.search(query).tracks
            .flatMap { track -> track.artists.map { it to track } }
            .distinctBy { (artist, _) -> artist.name.lowercase() }
            .filter { (artist, _) -> artist.name.isNotBlank() && namesMatch(artist.name, query) }
            .take(ARTISTS_PER_SERVICE)
            .map { (artist, track) -> artistNamed(artist.name, provider.type).copy(artworkUrl = track.artworkUrl) }
    }

    // --- Artists ---

    /**
     * Opens [artist]'s page on their service -- the YouTube Music artist of a YouTube Music song, the SoundCloud profile
     * of a SoundCloud one, and so on for every service -- as their songs, the way a playlist opens: in the library, with
     * play and shuffle and everything a playlist has. [from] is their song it was opened from, where there is one,
     * which for SoundCloud says whose profile it is.
     */
    fun openArtist(artist: Artist, from: Track? = null) {
        val page = artistPageOf(artist, from)
            ?: return libraryNotice(t("{0} has no page for {1}.", artist.provider.displayName, artist.name), problem = true)
        openPlaylist(page)
        navigate(Destination.LIBRARY)
    }

    /** Where an artist's page was opened from, for Back to go back to: see [closePlaylist]. */
    private var artistOpenedFrom: Destination? = null

    /** The artist's page an album or playlist was opened from, to go back to: see [openPlaylist]. */
    private var artistBehind: Pair<Playlist, ArtistDetails>? = null

    /**
     * Their page on the service itself, for "Open on …": by their own id where the page has one, the SoundCloud profile,
     * and otherwise the service's own search for their name.
     */
    internal fun artistPageUrl(page: Playlist): String? {
        val name = java.net.URLEncoder.encode(page.title, Charsets.UTF_8)
        val ownId = page.id.removePrefix("artist:").takeIf { page.id.startsWith("artist:") && it.isNotBlank() }
        return when (page.provider) {
            ProviderType.SPOTIFY -> ownId?.let { "https://open.spotify.com/artist/$it" } ?: "https://open.spotify.com/search/$name"
            ProviderType.DEEZER -> ownId?.let { "https://www.deezer.com/artist/$it" } ?: "https://www.deezer.com/search/$name"
            ProviderType.TIDAL -> ownId?.let { "https://tidal.com/browse/artist/$it" } ?: "https://tidal.com/search?q=$name"
            ProviderType.APPLE_MUSIC -> ownId?.let { "https://music.apple.com/artist/$it" } ?: "https://music.apple.com/search?term=$name"
            ProviderType.SOUNDCLOUD -> page.sourceUrl?.removeSuffix("/tracks") ?: "https://soundcloud.com/search/people?q=$name"
            ProviderType.BANDCAMP -> page.sourceUrl?.takeIf { it.startsWith("http") } ?: "https://bandcamp.com/search?q=$name&item_type=b"
            ProviderType.YOUTUBE_MUSIC -> "https://music.youtube.com/search?q=$name"
            ProviderType.YOUTUBE_VIDEO -> "https://www.youtube.com/results?search_query=$name"

            ProviderType.LOCAL, ProviderType.RADIO -> null
        }
    }

    /**
     * What more there is to say about the artist whose page is open, once their songs are in: a SoundCloud profile's
     * picture, followers and bio, and a YouTube Music artist's own channel page, found from one of their songs.
     */
    private suspend fun learnAboutArtist(page: Playlist, songs: List<Track>) {
        val known = mutableLibrary.value.openArtist?.takeIf { mutableLibrary.value.openPlaylist?.playlistKey == page.playlistKey } ?: return
        val (learned, top) = describeArtist(page, songs, known)
        // Their most played first, then the rest of their songs, each once.
        val merged = (top + songs).distinctBy { it.queueKey }.edited(mutableUi.value.trackEdits)
        val popular = top.count { picked -> merged.take(top.size).any { it.queueKey == picked.queueKey } }
        mutableLibrary.update { state ->
            if (state.openPlaylist?.playlistKey != page.playlistKey) state
            else state.copy(
                // The button as it is now, which may have been pressed while this was being read.
                openArtist = learned.copy(popular = popular, follow = state.openArtist?.follow?.learning(learned.follow)),
                openPlaylist = state.openPlaylist.copy(tracks = merged),
            )
        }
        val artist = learned.follow?.takeIf { it.reachesAccount && it.onAccount == null && it.artist.provider == ProviderType.SOUNDCLOUD }?.artist ?: return
        val follows = soundCloudFollows(artist.id)
        mutableLibrary.update { state ->
            val open = state.openArtist?.takeIf { it.follow?.artist?.isSameAs(artist) == true } ?: return@update state
            state.copy(openArtist = open.copy(follow = open.follow?.learning(KnownFollow(artist, true, follows))))
        }
    }

    /** With what has been found out since, and nothing the listener has done meanwhile undone. */
    private fun KnownFollow.learning(found: KnownFollow?): KnownFollow =
        if (found == null) this else copy(artist = found.artist, onAccount = onAccount ?: found.onAccount)

    /**
     * What an artist's page shows besides their songs -- their picture, their line, followers, their albums and
     * playlists row by row -- without opening it: for a TV, which shows artists' pages of its own.
     */
    suspend fun artistDetailsQuietly(page: Playlist, songs: List<Track>): ArtistDetails =
        describeArtist(page, songs, ArtistDetails(page.title, page.provider, picture = page.artworkUrl, pageUrl = artistPageUrl(page))).first

    /** [known], filled in from the artist's page on their service; with their most played songs, where it says. */
    private suspend fun describeArtist(page: Playlist, songs: List<Track>, known: ArtistDetails): Pair<ArtistDetails, List<Track>> {
        var top = emptyList<Track>()
        val learned = when (page.provider) {
            ProviderType.SOUNDCLOUD -> {
                val profile = page.sourceUrl?.removeSuffix("/tracks")
                    ?: songs.firstOrNull()?.sourceUrl?.let(::soundCloudProfileOf)
                val clientId = soundCloudClientIds.clientId()
                val user = profile?.let { runCatching { soundCloudAccount.userProfile(it, clientId) }.getOrNull() }
                val collections = profile?.let { runCatching { soundCloudAccount.userCollections(it, clientId) }.getOrNull() }
                top = collections?.popular.orEmpty().take(POPULAR_SONGS)
                val sections = listOfNotNull(
                    collections?.albums?.takeIf { it.isNotEmpty() }?.let { HomeSection("artist:albums", t("Albums"), ProviderType.SOUNDCLOUD, tracks = emptyList(), playlists = it) },
                    collections?.playlists?.takeIf { it.isNotEmpty() }?.let { HomeSection("artist:playlists", t("Playlists"), ProviderType.SOUNDCLOUD, tracks = emptyList(), playlists = it) },
                )
                val base = if (user == null) known.copy(pageUrl = profile ?: known.pageUrl)
                else known.copy(picture = user.avatarUrl ?: known.picture, about = user.about, followers = user.followers, pageUrl = user.permalinkUrl)
                val page = profile ?: known.follow?.artist?.page
                base.copy(
                    sections = sections,
                    follow = known.follow?.let { it.copy(artist = it.artist.copy(id = user?.id.orEmpty(), page = page)) },
                )
            }
            ProviderType.YOUTUBE_MUSIC -> {
                val theirs = songs.firstOrNull { song -> song.artists.any { namesMatch(it.name, page.title) } }
                val keys = runCatching { innertubeKeys.keys() }.getOrNull()
                val session = keys?.let { youTubeSession() ?: YouTubeSession(it, null) }
                val channel = if (theirs != null && session != null) runCatching { youTubeMusic.artistOf(theirs.id, session) }.getOrNull() else null
                val artistPage = if (channel != null && session != null) runCatching { youTubeMusic.artistPage(channel.channelId, session) }.getOrNull() else null
                top = artistPage?.shelves?.firstOrNull { it.tracks.isNotEmpty() }?.tracks.orEmpty().take(POPULAR_SONGS)
                val sections = artistPage?.shelves.orEmpty()
                    .filter { it.tracks.isEmpty() && it.playlists.isNotEmpty() }
                    .mapIndexed { i, shelf -> HomeSection("artist:ytm:$i", shelf.title, ProviderType.YOUTUBE_MUSIC, tracks = emptyList(), playlists = shelf.playlists) }
                known.copy(
                    pageUrl = channel?.let { "https://music.youtube.com/channel/${it.channelId}" } ?: known.pageUrl,
                    banner = artistPage?.picture,
                    about = artistPage?.about ?: known.about,
                    followersText = artistPage?.followers,
                    sections = sections,
                    follow = known.follow?.let { it.copy(artist = it.artist.copy(id = channel?.channelId.orEmpty()), onAccount = channel?.following) },
                )
            }
            ProviderType.LOCAL, ProviderType.RADIO -> known
            // The services that list albums by name: theirs, from a search for them.
            else -> {
                val provider = providers.firstOrNull { it.type == page.provider }
                val albums = provider?.let { found -> runCatching { found.search(page.title).playlists }.getOrDefault(emptyList()) }
                    .orEmpty()
                    .filter { it.isAlbumPage() && (it.ownerName == null || namesMatch(it.ownerName!!, page.title)) }
                known.copy(sections = listOfNotNull(albums.takeIf { it.isNotEmpty() }?.let { HomeSection("artist:albums", t("Albums"), page.provider, tracks = emptyList(), playlists = it) }))
            }
        }
        return learned to top
    }

    /** The first artist of [track]'s, opened: what pressing the artist's name under a song does. */
    fun openArtistOf(track: Track) {
        val artist = track.artists.firstOrNull()
            ?: Artist("${track.provider.name}:${track.artistLine}", track.artistLine, track.provider).takeIf { track.artistLine.isNotBlank() }
            ?: return
        openArtist(artist, track)
    }

    /** The page [openArtist] opens, or null for a service with no artists (radio, songs on this device). */
    internal fun artistPageOf(artist: Artist, from: Track? = null): Playlist? {
        val provider = artist.provider
        if (provider == ProviderType.RADIO || provider == ProviderType.LOCAL || artist.name.isBlank()) return null
        // The service's own id, where the song carried one: only these services give an artist one worth having.
        val ownId = artist.id.removePrefix("${provider.name}:").takeIf { it.isNotBlank() && it != artist.name }
        return when (provider) {
            ProviderType.SPOTIFY, ProviderType.APPLE_MUSIC, ProviderType.DEEZER, ProviderType.TIDAL ->
                if (ownId != null && !ownId.startsWith(ARTIST_NAMED) && !ownId.startsWith("artist:")) {
                    Playlist(id = "artist:$ownId", title = artist.name, provider = provider)
                } else if (ownId != null && ownId.startsWith("artist:")) {
                    Playlist(id = ownId, title = artist.name, provider = provider)
                } else {
                    artistNamed(artist.name, provider)
                }
            // A SoundCloud song's uploader is the profile in its address: soundcloud.com/<profile>/<song>.
            ProviderType.SOUNDCLOUD -> artistNamed(artist.name, provider).copy(
                sourceUrl = from?.takeIf { song -> song.artists.firstOrNull()?.name == artist.name }
                    ?.let { soundCloudProfileOf(it.sourceUrl) }?.let { "$it/tracks" },
            )
            else -> artistNamed(artist.name, provider)
        }
    }

    /** An artist's page found by their name when opened: see [artistTracks]. */
    private fun artistNamed(name: String, provider: ProviderType) =
        // The service, under the name on Search's cards, so the same artist on two services can be told apart.
        Playlist(id = "$ARTIST_NAMED${name.trim()}", title = name.trim(), provider = provider, ownerName = provider.displayName)

    /**
     * The songs of an artist's page found by name: their profile's tracks on SoundCloud; their own page on a service
     * that has one, found by searching for them; and otherwise the songs a search for them finds that are theirs.
     */
    private suspend fun artistTracks(page: Playlist, provider: MusicProvider): List<Track> {
        val name = page.title
        return when (page.provider) {
            ProviderType.SOUNDCLOUD -> {
                val profile = page.sourceUrl
                    ?: soundCloudAccount.searchUsers(name, soundCloudClientIds.clientId()).firstOrNull { namesMatch(it.name, name) }
                        ?.let { "${it.permalinkUrl.trimEnd('/')}/tracks" }
                    ?: return songsBy(name, provider)
                soundCloudAccount.userTracks(profile.removeSuffix("/tracks"), soundCloudClientIds.clientId())
                    ?: ytDlp.listTracks(ProviderType.SOUNDCLOUD, profile, ARTIST_SONGS)
            }
            ProviderType.SPOTIFY, ProviderType.APPLE_MUSIC, ProviderType.DEEZER, ProviderType.TIDAL, ProviderType.BANDCAMP -> {
                val pages = provider.search(name).playlists.filter { it.isArtistPage() }
                val own = pages.firstOrNull { it.title.equals(name, ignoreCase = true) } ?: pages.firstOrNull { namesMatch(it.title, name) }
                own?.let { provider.getPlaylistTracks(it) }?.takeIf { it.isNotEmpty() } ?: songsBy(name, provider)
            }
            ProviderType.YOUTUBE_MUSIC -> {
                val found = runCatching { youTubeSongSearch(name, ARTIST_SONGS) }.getOrDefault(emptyList())
                    .ifEmpty { provider.search(name).tracks }
                found.filter { song -> song.artists.any { namesMatch(it.name, name) } }.ifEmpty { found }
            }
            else -> songsBy(name, provider)
        }
    }

    /** The songs a search for [name] finds that are theirs, or every song found when none says it is. */
    private suspend fun songsBy(name: String, provider: MusicProvider): List<Track> {
        val found = provider.search(name).tracks
        return found.filter { song -> song.artists.any { namesMatch(it.name, name) } }.ifEmpty { found }
    }

    /** The services a search in [mode] asks. */
    private fun searchProviders(mode: SearchMode) = when (mode) {
        // Spotify answers here only when its songs play on Spotify. Matched, each one would be a
        // slower, less certain copy of the YouTube Music result beside it.
        SearchMode.HYBRID -> providers.filter {
            it.type in mutableSettings.value.preferences.hybridSearch &&
                (it.type != ProviderType.SPOTIFY || spotifyPlaysSongs())
        }
        SearchMode.SOUNDCLOUD -> providers.filter { it.type == ProviderType.SOUNDCLOUD }
        SearchMode.YOUTUBE_MUSIC -> providers.filter { it.type == ProviderType.YOUTUBE_MUSIC }
        SearchMode.YOUTUBE_VIDEO -> providers.filter { it.type == ProviderType.YOUTUBE_VIDEO }
        SearchMode.BANDCAMP -> providers.filter { it.type == ProviderType.BANDCAMP }
        SearchMode.SPOTIFY -> providers.filter { it.type == ProviderType.SPOTIFY }

        SearchMode.DEEZER -> providers.filter { it.type == ProviderType.DEEZER }
        SearchMode.TIDAL -> providers.filter { it.type == ProviderType.TIDAL }
        SearchMode.APPLE_MUSIC -> providers.filter { it.type == ProviderType.APPLE_MUSIC }
    }

    /**
     * Songs for [text], from the services the search page asks, without the search page: for a car's screen or its
     * voice search, which must not change what the phone shows. Bangs work as they do in the search box.
     */
    suspend fun searchQuietly(text: String): List<Track> {
        val parsed = SearchBangs.parse(text)
        if (parsed.query.isBlank()) return emptyList()
        val mode = parsed.mode ?: mutableUi.value.searchMode
        val results = kotlinx.coroutines.coroutineScope {
            searchProviders(mode).map { provider -> async { runCatching { provider.search(parsed.query) }.getOrDefault(SearchResults()) } }.awaitAll()
        }
        return findable(interleave(results.map(SearchResults::tracks))).edited(mutableUi.value.trackEdits)
    }

    /**
     * Radio stations for [query] in the country chosen on the search page, without changing that page: for a car's
     * Radio. Nothing asked for is the country's most listened-to stations.
     */
    suspend fun radioStationsQuietly(query: String = ""): List<Track> = radioBrowser.search(query, mutableUi.value.radioCountry)

    /** A service playlist's songs, read without opening it on the phone's screen: for a car's library. */
    suspend fun playlistTracks(playlist: Playlist): List<Track> {
        val provider = providers.firstOrNull { it.type == playlist.provider } ?: return emptyList()
        return if (playlist.id.startsWith(ARTIST_NAMED)) artistTracks(playlist, provider) else provider.getPlaylistTracks(playlist)
    }

    /**
     * [artist]'s page, as [openArtist] would open it, without opening anything: for a car's or a TV's own screens. Its
     * songs are read with [playlistTracks]. Null for an artist with no page (a station, a file on this device).
     */
    fun artistPageQuietly(artist: Artist, from: Track? = null): Playlist? = artistPageOf(artist, from)

    /** Artists for [text], as pages, from the services the search page asks, without the search page. */
    suspend fun searchArtistsQuietly(text: String): List<Playlist> {
        val parsed = SearchBangs.parse(text)
        if (parsed.query.isBlank()) return emptyList()
        val mode = parsed.mode ?: mutableUi.value.searchMode
        val found = kotlinx.coroutines.coroutineScope {
            searchProviders(mode).map { provider -> async { runCatching { artistPagesFor(provider, parsed.query) }.getOrDefault(emptyList()) } }.awaitAll()
        }
        return interleave(found).distinctBy { it.playlistKey }
    }

    /**
     * Enter in a search box: a music link in it is opened and played, whatever the paste setting says, since Enter is
     * the listener asking. True when it was a link; otherwise the box searches as usual.
     */
    fun openSearchLink(text: String): Boolean {
        if (app.noctorium.social.TikTok.findLink(text) != null) {
            openTikTok(text)
            return true
        }
        if (mutableUi.value.searchKind == SearchKind.RADIO || findMusicLink(text.trim()) == null) return false
        searchJob?.cancel()
        mutableUi.update { it.copy(searchLoading = false, errorMessage = null, searchResults = SearchResults()) }
        openLink(text.trim(), LinkAction.PLAY)
        searchJob = scope.launch {
            val done = linkState.first { it.status == LinkStatus.DONE || it.status == LinkStatus.FAILED }
            if (done.status == LinkStatus.FAILED) mutableUi.update { it.copy(errorMessage = done.message) }
        }
        return true
    }

    /** Whether a link typed into a search box plays at once: the listener's setting, for a car's or a TV's search. */
    fun playsLinksFromSearch(text: String): Boolean =
        mutableSettings.value.preferences.playLinksFromSearch &&
            text.trim().let { it.startsWith("http://") || it.startsWith("https://") || it.startsWith("www.") } &&
            findMusicLink(text.trim()) != null

    /**
     * Radio stations for what was typed, in the country chosen. Nothing typed is still a search: the country's --
     * or the world's -- most listened-to stations, so Radio is something to browse as well as to look things up in.
     * Bangs belong to the music services and mean nothing here; they are searched as the words they are.
     */
    private fun searchRadio(text: String) {
        mutableUi.update { it.copy(searchQuery = text, searchBang = null, searchLoading = true, errorMessage = null) }
        searchJob?.cancel()
        searchJob = scope.launch {
            if (text.isNotBlank()) kotlinx.coroutines.delay(350)
            val country = mutableUi.value.radioCountry
            val found = runCatching { radioBrowser.search(text, country) }
            mutableUi.update {
                it.copy(
                    searchLoading = false,
                    radioStations = found.getOrDefault(emptyList()),
                    errorMessage = found.exceptionOrNull()?.let { why ->
                        why.message?.takeIf { why is app.noctorium.radio.RadioUnavailable } ?: t("Radio Browser could not be reached.")
                    },
                )
            }
        }
    }

    private fun <T> interleave(groups: List<List<T>>): List<T> {
        val largestGroup = groups.maxOfOrNull(List<T>::size) ?: return emptyList()
        return buildList {
            repeat(largestGroup) { index ->
                groups.forEach { group -> group.getOrNull(index)?.let(::add) }
            }
        }
    }

    /**
     * A song picked on Home -- from a service's shelf, Pinned or Played lately -- played the way the listener
     * chose in [NoctoriumPreferences.homePlay]: by default the song alone, with autoplay's songs after it, as a
     * radio started from it; or, the old way, with the rest of its [shelf] after it.
     *
     * With autoplay switched off there is no radio to start, and a song that played and stopped would read as
     * Home being broken, so the rest of the shelf follows it instead, as it always did.
     */
    fun playFromHome(track: Track, shelf: List<Track> = listOf(track)) = playStartingAutoplay(track, PlaybackOrigin.HOME, shelf)

    /**
     * A song picked from a search's results, played as a song picked on Home is: by default alone, with autoplay's
     * songs after it, rather than with every other result queued behind it -- results are a list of guesses at one
     * song, not an album. The same choice, [NoctoriumPreferences.homePlay], brings the rest of the [results] back.
     */
    fun playFromSearch(track: Track, results: List<Track> = listOf(track)) = playStartingAutoplay(track, PlaybackOrigin.SEARCH, results)

    /** A song Song Find heard, as something to play here: YouTube Music's best match for its artist and title. */
    suspend fun playableFound(song: app.noctorium.songfind.FoundSong): Track? =
        runCatching { youTubeSongSearch(song.query, 3) }.getOrDefault(emptyList()).firstOrNull()
            ?: runCatching { searchQuietly(song.query) }.getOrDefault(emptyList()).firstOrNull()

    // --- TikTok links ---

    /**
     * Turns a sound saved on this device into 16 kHz mono samples (twelve seconds is plenty) for Shazam: mpv on the
     * desktop, Android's own decoder on a phone. Left null where nothing can, and the Shazam step is then skipped.
     */
    var soundDecoder: (suspend (Path) -> ShortArray?)? = null

    private val mutableTikTok = MutableStateFlow<app.noctorium.social.TikTokFinding>(app.noctorium.social.TikTokFinding.Idle)

    /** What the TikTok link pasted last is doing. */
    val tikTok: StateFlow<app.noctorium.social.TikTokFinding> = mutableTikTok.asStateFlow()

    private var tikTokJob: Job? = null

    /**
     * A TikTok link: the song in it found, downloaded and put in the "From TikTok" playlist. TikTok's own name for the
     * sound first, when it is a song it knows; then Shazam on the sound itself; and when neither knows it, the sound is
     * kept as it is and the listener is asked what to call it ([keepTikTokSound]).
     */
    fun openTikTok(text: String) {
        val link = app.noctorium.social.TikTok.findLink(text) ?: return
        tikTokJob?.cancel()
        mutableTikTok.value = app.noctorium.social.TikTokFinding.Working(t("Reading the TikTok…"))
        tikTokJob = scope.launch {
            mutableTikTok.value = try {
                val sound = app.noctorium.social.TikTok.open(link)
                var found: Track? = null
                if (!sound.original) {
                    mutableTikTok.value = app.noctorium.social.TikTokFinding.Working(t("Looking for “{0}”…", sound.title))
                    found = playableFound(app.noctorium.songfind.FoundSong(title = sound.title, artist = sound.author))
                }
                val keptAs = soundTrack(sound, sound.title)
                val file = if (found == null && sound.audioUrl != null) {
                    downloads.stemFor(keptAs)?.let { stem -> app.noctorium.social.TikTok.download(sound, stem.resolveSibling(stem.fileName.toString() + ".mp3")) }
                } else {
                    null
                }
                val decode = soundDecoder
                if (found == null && file != null && decode != null) {
                    mutableTikTok.value = app.noctorium.social.TikTokFinding.Working(t("Asking Shazam…"))
                    val samples = runCatching { decode(file) }.getOrNull()
                    val heard = samples?.let { runCatching { app.noctorium.songfind.Shazam().identify(it) }.getOrNull() }
                    found = heard?.let { playableFound(it) }
                }
                when {
                    found != null -> {
                        file?.let { withContext(Dispatchers.IO) { Files.deleteIfExists(it) } }
                        keepFromTikTok(found)
                        if (canKeep(found)) downloadTrack(found)
                        app.noctorium.social.TikTokFinding.Done(t("{0} by {1} is in “{2}”.", found.title, found.artistLine, FROM_TIKTOK), found)
                    }
                    file != null -> app.noctorium.social.TikTokFinding.Naming(sound, file)
                    else -> app.noctorium.social.TikTokFinding.Failed(t("Nobody knows that TikTok's sound, and TikTok gives no audio for it to keep."))
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: app.noctorium.social.TikTokException) {
                app.noctorium.social.TikTokFinding.Failed(error.message.orEmpty())
            } catch (error: Exception) {
                app.noctorium.social.TikTokFinding.Failed(readableFailure(error, t("Could not open that TikTok.")))
            }
        }
    }

    /** The sound nobody knew, kept under the name the listener gave it, as a song of its own in "From TikTok". */
    fun keepTikTokSound(name: String) {
        val naming = mutableTikTok.value as? app.noctorium.social.TikTokFinding.Naming ?: return
        val title = name.trim().take(120).ifBlank { naming.sound.caption.take(60).ifBlank { naming.sound.title } }
        val track = soundTrack(naming.sound, title)
        scope.launch {
            mutableTikTok.value = if (downloads.keep(track, naming.file)) {
                keepFromTikTok(track)
                app.noctorium.social.TikTokFinding.Done(t("“{0}” is in “{1}”.", title, FROM_TIKTOK), track)
            } else {
                app.noctorium.social.TikTokFinding.Failed(t("The sound could not be kept: there is no downloads folder here."))
            }
        }
    }

    /** Back to nothing; a sound waiting for a name is thrown away. */
    fun clearTikTok() {
        tikTokJob?.cancel()
        (mutableTikTok.value as? app.noctorium.social.TikTokFinding.Naming)?.let { naming ->
            scope.launch(Dispatchers.IO) { Files.deleteIfExists(naming.file) }
        }
        mutableTikTok.value = app.noctorium.social.TikTokFinding.Idle
    }

    /** A TikTok sound as a song of its own, played from the file kept for it. */
    private fun soundTrack(sound: app.noctorium.social.TikTokSound, title: String): Track {
        val by = sound.author.ifBlank { "TikTok" }
        return Track(
            provider = ProviderType.LOCAL,
            id = "tiktok-${sound.soundId.ifBlank { sound.videoUrl.hashCode().toUInt().toString() }}",
            title = title,
            artists = listOf(Artist("${ProviderType.LOCAL.name}:$by", by, ProviderType.LOCAL)),
            durationMs = sound.durationSeconds?.times(1000L),
            artworkUrl = sound.coverUrl,
            sourceUrl = sound.videoUrl,
        )
    }

    /** Into "From TikTok", made the first time it is needed. */
    private fun keepFromTikTok(track: Track) {
        val playlist = mutableLibrary.value.localPlaylists.firstOrNull { it.title == FROM_TIKTOK && it.smart == null && it.shared == null }
        if (playlist == null) createPlaylist(FROM_TIKTOK, track) else addTrackToPlaylist(playlist.id, track)
    }

    private fun playStartingAutoplay(track: Track, origin: PlaybackOrigin, around: List<Track>) {
        val preferences = mutableSettings.value.preferences
        if (preferences.homePlay == HomePlay.SHELF || !preferences.autoplay) {
            play(track, origin, around)
        } else {
            play(track, origin, listOf(track))
        }
    }

    // --- Radio: from a song, an artist or a mood, with some of the listener's own songs mixed in ---

    /** Songs thumbed down in the radio playing: skipped, and kept out of it until another radio starts. */
    private val radioOut: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private val mutableRadio = MutableStateFlow(RadioState())

    /** The radio playing or starting, for a player to name and to show its thumbs down ([notForThisRadio]) beside. */
    val radio: StateFlow<RadioState> = mutableRadio.asStateFlow()

    /** A radio from [track]: it, then what its service (or YouTube Music) suggests after it. */
    fun startRadio(track: Track) = startRadioWith(t("{0} radio", track.title), track) {
        suggestionsAfter(track, mutableSettings.value.preferences.autoplayFrom).first
    }

    /** A radio from an artist, by name: YouTube Music's radio from their best-known song. */
    fun startArtistRadio(name: String) = startRadioWith(t("{0} radio", name), null) {
        youTubeSongSearch(name, 1).firstOrNull()?.let { listOf(it) + youTubeRadio(it.id) }.orEmpty()
    }

    /** A radio for a [Mood]: YouTube Music's radio from one of the songs its search finds for it. */
    fun startMoodRadio(mood: Mood) = startRadioWith(t("{0} radio", mood.label), null) {
        youTubeSongSearch(mood.search, 5).randomOrNull()?.let { listOf(it) + youTubeRadio(it.id) }.orEmpty()
    }

    private fun startRadioWith(name: String, seed: Track?, songs: suspend () -> List<Track>) {
        mutableRadio.value = RadioState(name, starting = true)
        scope.launch {
            radioOut.clear()
            val found = try {
                songs()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                emptyList()
            }
            val mixed = RadioMix.mix(found.filterNot { it.queueKey == seed?.queueKey }, familiarSongs(), mutableSettings.value.preferences.radioFamiliarPercent)
            val list = listOfNotNull(seed) + mixed
            if (list.isEmpty()) {
                mutableRadio.value = RadioState(problem = t("Nothing came back for {0}. Is the internet there?", name))
                return@launch
            }
            play(list.first(), PlaybackOrigin.QUEUE, list)
            mutableRadio.value = RadioState(name)
        }
    }

    /** The listener's own songs, for a radio's familiar share: liked first, then the most played, then the rest kept. */
    private fun familiarSongs(): List<Track> {
        val likes = mutableLikes.value
        val heard = history.value.groupBy { it.track.queueKey }.values.sortedByDescending { it.size }.map { it.first().track }
        val kept = mutableLibrary.value.localPlaylists.filter { it.smart == null }.flatMap { it.tracks }
        return (heard + kept).distinctBy(Track::queueKey).sortedByDescending { likes.isLiked(it) }
    }

    /** Thumbs down in a radio: [track] is skipped if it is playing, taken out of what is to come, and kept out of it. */
    fun notForThisRadio(track: Track) {
        radioOut += track.queueKey
        val state = queue.state.value
        state.tracks.withIndex().filter { (at, it) -> at > state.currentIndex && it.queueKey == track.queueKey }
            .map { it.index }.sortedDescending().forEach(queue::removeAt)
        if (state.current?.queueKey == track.queueKey) next()
    }

    /** How much of a radio is the listener's own songs, out of a hundred: 0, the default, is all new. */
    fun setRadioFamiliar(percent: Int) = updatePreferences { copy(radioFamiliarPercent = percent.coerceIn(0, 100)) }

    fun setHomePlay(choice: HomePlay) = updatePreferences { copy(homePlay = choice) }

    /** How Home is laid out: see [HomeLayout]. */
    fun setHomeLayout(choice: app.noctorium.settings.HomeLayout) = updatePreferences { copy(homeLayout = choice) }

    /** The first-time setup, finished or skipped: it is not offered again. See [NoctoriumPreferences.setupDone]. */
    fun finishSetup() = updatePreferences { copy(setupDone = true, setupStep = SetupStep.WELCOME) }

    /** The setup is at [step], on the quick way or the whole one: kept, so closing Noctorium halfway comes back there. */
    fun setSetupStep(step: SetupStep, quick: Boolean) = updatePreferences { copy(setupStep = step, setupQuick = quick) }

    /** Settings' "Redo first-time setup": from the start, with everything chosen so far kept. */
    fun redoSetup() = updatePreferences { copy(setupDone = false, setupStep = SetupStep.WELCOME) }

    fun setTaste(taste: Taste) = updatePreferences { copy(taste = taste) }
    fun toggleTasteArtist(name: String) = updatePreferences { copy(taste = taste.toggleArtist(name)) }
    fun toggleTasteMood(mood: Mood) = updatePreferences { copy(taste = taste.toggleMood(mood)) }

    fun applySoundPreset(preset: SoundPreset) = updatePreferences { preset.applied(this) }

    /**
     * The setup's last button: it is finished, and a mix of the artists and moods the listener chose starts playing --
     * a few songs from each one's radio, taken in turn. With nothing chosen, nothing starts; Home is there instead.
     */
    fun startFirstMix() {
        finishSetup()
        val taste = mutableSettings.value.preferences.taste
        if (taste.isEmpty) return
        // Home was read before there was a taste to make rows from.
        refreshHome()
        startRadioWith(t("Your first mix"), null) {
            supervisorScope {
                val fromArtists = taste.artists.take(4).map { name ->
                    async { runCatching { youTubeSongSearch(name, 1).firstOrNull()?.let { listOf(it) + youTubeRadio(it.id).take(6) } }.getOrNull().orEmpty() }
                }
                val fromMoods = taste.moods.take(3).map { mood ->
                    async { runCatching { youTubeSongSearch(mood.search, 6) }.getOrDefault(emptyList()) }
                }
                interleave((fromArtists + fromMoods).awaitAll())
            }
        }
    }

    /** Weekly discovery on or off; on, it is made at once when this week's is not there yet. */
    fun setDiscoverWeekly(on: Boolean) {
        updatePreferences { copy(discoverWeekly = on) }
        if (on) makeDiscoveryIfDue()
    }

    /**
     * Makes "Discover weekly" again when it is on and this week's is not made yet: radios of the most played artists
     * (or the ones in the taste), without anything heard, liked or kept. Its songs replace the last week's.
     */
    fun makeDiscoveryIfDue(today: java.time.LocalDate = java.time.LocalDate.now()) {
        val preferences = mutableSettings.value.preferences
        if (!preferences.discoverWeekly || !Discovery.due(preferences.discoverWeek, today)) return
        scope.launch {
            val seeds = Discovery.seeds(history.value.mapNotNull { it.track.artists.firstOrNull()?.name ?: it.track.artistLine }, preferences.taste.artists)
            if (seeds.isEmpty()) return@launch
            val radios = supervisorScope {
                seeds.map { name -> async { runCatching { youTubeSongSearch(name, 1).firstOrNull()?.let { youTubeRadio(it.id) } }.getOrNull().orEmpty() } }.awaitAll()
            }
            val heard = buildSet {
                history.value.forEach { add(it.track.queueKey) }
                mutableLibrary.value.localPlaylists.forEach { playlist -> if (playlist.title != Discovery.TITLE) playlist.tracks.forEach { add(it.queueKey) } }
            }
            val likes = mutableLikes.value
            val songs = Discovery.pick(radios.map { radio -> radio.filterNot(likes::isLiked) }, heard, seeds)
            if (songs.isEmpty()) return@launch
            val existing = mutableLibrary.value.localPlaylists.firstOrNull { it.title == Discovery.TITLE && it.smart == null && it.shared == null }
            if (existing == null) {
                persistPlaylists(mutableLibrary.value.localPlaylists + LocalPlaylist.create(Discovery.TITLE).copy(tracks = songs))
            } else {
                editPlaylist(existing.id) { it.copy(tracks = songs) }
            }
            updatePreferences { copy(discoverWeek = Discovery.week(today)) }
        }
    }

    fun play(
        track: Track,
        origin: PlaybackOrigin = PlaybackOrigin.HOME,
        sourceQueue: List<Track> = listOf(track),
    ) {
        // Chosen in a room, a song is the room's next, and its next is now for whoever has the controls.
        if (inRoom()) return addToRoom(track, now = true)
        // Anything else chosen ends a radio; a radio names itself again once its songs are playing.
        if (mutableRadio.value.name != null) mutableRadio.value = RadioState()
        val index = sourceQueue.indexOfFirst { it.queueKey == track.queueKey }.coerceAtLeast(0)
        val station = track.provider == ProviderType.RADIO
        queue.playQueue(
            sourceQueue.ifEmpty { listOf(track) },
            index,
            PlaybackContext(track.provider, origin, seedTrackId = track.id, autoplayEnabled = !station),
        )
        startPlay { track }
        // A song picked on an open playlist's page moves that playlist up the Library, as Play does. Known by the list
        // it was played from being that playlist's songs (filtered or sorted), not by the origin, which a page's rows
        // do not always say.
        mutableLibrary.value.let { open ->
            fun fromIt(tracks: List<Track>): Boolean {
                val keys = tracks.mapTo(HashSet()) { it.queueKey }
                return track.queueKey in keys && sourceQueue.all { it.queueKey in keys }
            }
            open.openLocalPlaylist?.takeIf { fromIt(it.tracks) }?.let { markPlayed(it.libraryKey) }
                ?: open.openPlaylist?.takeIf { !it.isArtistPage() && fromIt(it.tracks) }?.let { markPlayed(it.libraryKey) }
        }
        // Radio Browser orders stations by how often they are played, and asks to be told.
        if (station) scope.launch { radioBrowser.played(track) }
    }

    private suspend fun playEnriched(track: Track) {
        // A song chosen while another device has the music is played there, as the player here is its remote
        // control: the queue it was chosen from goes with it. Every way of starting a song comes through here,
        // so this is the one place that has to know. Taking the music back, and being handed it, both let go of
        // the other device first.
        if (drivingAnotherDevice()) {
            val queued = queue.state.value
            val tracks = queued.tracks.ifEmpty { listOf(track) }
            val index = tracks.indexOfFirst { it.queueKey == track.queueKey }.takeIf { it >= 0 } ?: queued.currentIndex
            connect.value.target?.let { connectManager.transferTo(it, tracks, index.coerceAtLeast(0), 0) }
            return
        }
        // Everything plays through here — pressing a track, and the queue moving on by itself — which is why
        // this is where a reference -- a Spotify, Apple Music, Deezer or Tidal song -- becomes a real recording. A
        // track that cannot be matched is not played at all, and the queue is left holding the entry so trying
        // again is possible.
        val referenced = if (track.provider.isReference && !playsOnSpotify(track)) {
            resolveReference(track)?.also { queue.replace(track.queueKey, it) } ?: return
        } else {
            track
        }
        val playable = playableElsewhereIfRefused(referenced)
        // Spotify's own app reads its own songs; there is nothing for the backend to fill in.
        val enriched = if (playsOnSpotify(playable)) playable else runCatching { ytDlp.enrichMetadata(playable) }.getOrDefault(playable)
        // The listener's own title and artist go on last, over whatever the page said, so they are what
        // the player shows, the scrobbler sends and the notification reads out.
        val shown = enriched.edited(mutableUi.value.trackEdits)
        // Another song was chosen while this one was looked up: the lookups above swallow the cancelling.
        currentCoroutineContext().ensureActive()
        if (shown != playable) queue.replace(playable.queueKey, shown)
        rememberRecent(enriched)
        // Or since: whoever watches the list just written may have chosen another already.
        currentCoroutineContext().ensureActive()
        fromTheTop = null
        player.play(shown)
        // The song the queue was left in last time, picked up where it was left.
        pendingResume?.let { (key, at) ->
            pendingResume = null
            if (key == shown.queueKey) seekAfterHandover(at)
        }
    }

    /**
     * A SoundCloud track SoundCloud will not play here -- locked, Go+ only, not offered in this country, or gone --
     * as the same song from YouTube Music, said so; the track itself for everything else.
     *
     * Its address is asked for now rather than by the player, which is free: the backend keeps the answer, and the
     * player's own ask a moment later is answered from it. A track saved on this device plays from the file and is
     * not asked about. When no match is found the track is played as it was, and fails in SoundCloud's own words.
     */
    private suspend fun playableElsewhereIfRefused(track: Track): Track {
        if (track.provider != ProviderType.SOUNDCLOUD || downloads.localFile(track) != null) return track
        // A Go+ track resolves without complaint -- to its thirty-second preview -- so it is taken as refused here.
        val preview = isSoundCloudPreview(track.durationMs)
        val failure = if (preview) {
            BackendException(soundCloudRefusal("go+")!!, unavailableHere = true)
        } else {
            try {
                withContext(Dispatchers.IO) { ytDlp.resolveAudio(track.sourceUrl) }
                return track
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                error
            }
        }
        // Before anything else: SoundCloud's own API, which serves streams the extractors do not read -- on the phone,
        // a track whose only stream is 96k AAC over HLS -- the way SoundCloud's own site plays them.
        val viaApi = runCatching {
            withContext(Dispatchers.IO) { soundCloudAccount.streamAddress(track.sourceUrl, soundCloudToken().orEmpty(), soundCloudClientIds.clientId()) }
        }.getOrNull()
        if (viaApi != null) {
            soundCloudByApi += track.sourceUrl
            ytDlp.forgetAudio(track.sourceUrl)
            return track
        }
        val refusal = (failure as? BackendException)?.takeIf { it.unavailableHere }?.message ?: return track
        val query = ReferenceMatch.searchQuery(track)
        val candidates = runCatching { youTubeSongSearch(query, limit = 8) }.getOrDefault(emptyList())
            .ifEmpty { runCatching { ytDlp.search(ProviderType.YOUTUBE_MUSIC, query, limit = 8) }.getOrDefault(emptyList()) }
        // A preview's thirty seconds say nothing about the song's real length.
        val match = ReferenceMatch.choose(if (preview) track.copy(durationMs = null) else track, candidates) ?: return track
        val elsewhere = ReferenceMatch.resolved(track, match)
        queue.replace(track.queueKey, elsewhere)
        likeMessage(t("{0} Playing it from YouTube Music instead.", refusal))
        return elsewhere
    }

    /** Records what was played so Home can open with it next time. Kept as the service named it. */
    private fun rememberRecent(track: Track) {
        if (!keepRecent(recentWith(rawRecent, track))) return
        // To the account once it has played a while, so a skip does not reach every other device's Jump back in.
        recentPush?.cancel()
        recentPush = scope.launch {
            delay(RECENT_SETTLE_MS)
            if (mutableAccount.value.user == null) return@launch
            val token = withContext(Dispatchers.IO) { storedNoctoriumToken() } ?: return@launch
            accountClient.addRecentSong(token, track, Instant.now().minusMillis(RECENT_SETTLE_MS))?.let { keepRecent(recentWithAccount(it, rawRecent)) }
        }
    }

    private var recentPush: Job? = null

    /** The account's Jump back in, at start and on signing in, so every device opens Home with the same songs. */
    private suspend fun pullRecent(token: String) {
        accountClient.recentSongs(token)?.let { keepRecent(recentWithAccount(it, rawRecent)) }
    }

    /** Shows and keeps [updated] as Jump back in; false when it is what was there. */
    private fun keepRecent(updated: List<Track>): Boolean {
        if (updated == rawRecent) return false
        rawRecent = updated
        mutableUi.update { it.copy(recentTracks = updated.edited(it.trackEdits)) }
        scope.launch(Dispatchers.IO) { runCatching { recentRepository.save(updated) } }
        return true
    }

    // --- The history: what was played here, kept on this device ---

    /**
     * Every listen on this device, newest first, with the listener's own titles and artists over them as everywhere
     * else. It is kept in a file of its own here and goes nowhere: see [PlayHistory].
     */
    val history: StateFlow<List<HistoryEntry>> = combine(
        playHistory.entries,
        mutableUi.map { it.trackEdits }.distinctUntilChanged(),
    ) { entries, edits ->
        if (edits.isEmpty()) entries
        else entries.map { entry -> if (entry.track.queueKey in edits) entry.copy(track = entry.track.edited(edits)) else entry }
    }.stateIn(scope, SharingStarted.Eagerly, playHistory.entries.value)

    init {
        // This device's own player, never what it shows of another: the device that is playing keeps the history
        // of it. A Spotify song played in Spotify's own app from here is in it, since the listener played it here.
        playHistory.follow(
            playback,
            scope,
            recording = { mutableSettings.value.preferences.keepHistory && !drivingAnotherDevice() },
            // Kept as the service named it, as Played lately is, so an edit taken back is taken back here too.
            named = { playing -> rawRecent.firstOrNull { it.queueKey == playing.queueKey } ?: playing },
        )
    }

    /** Whether what is played here goes on being added to the history. Off keeps what is there. */
    fun setKeepHistory(enabled: Boolean) = updatePreferences { copy(keepHistory = enabled) }

    /** Takes one listen out of the history; any other listen of the same song stays. */
    fun removeFromHistory(entry: HistoryEntry) = playHistory.remove(entry)

    /** Forgets the whole history. */
    fun clearHistory() {
        playHistory.clear()
        // Home's On this day rows are read from it, and go with it.
        scope.launch {
            playHistory.entries.first { it.isEmpty() }
            showOwnHomeSections()
        }
    }

    private fun Track.lyricsLookupKey(): String = "$queueKey|$title|$artistLine|${durationMs ?: 0}"

    private fun observeTrackCompletion() {
        scope.launch {
            // The whole previous state, not only its status: once playback has gone idle the position is
            // back at zero, and how far the track actually got is the one thing a listen is measured by.
            var previous = playback.value
            // Not drop(1): a song that started between these two lines would be the one dropped, and its end missed.
            playback.collect { current ->
                val finished = previous.status in setOf(PlaybackStatus.PLAYING, PlaybackStatus.PAUSED) &&
                    current.status == PlaybackStatus.IDLE && current.track != null
                if (finished) {
                    previous.track?.let { recordListen(it, previous.positionMs, previous.durationMs) }
                    // Played to its end, so played again it starts from the top, not from its last second.
                    fromTheTop = previous.track?.queueKey
                    // Both asked: a sleep timer set for the end of the track and stop-after-this-song are
                    // each used up here, whichever of them there is.
                    val sleepEnded = sleeper.trackEnded()
                    val stopHere = mutableStopAfterCurrent.value
                    when {
                        // Stopped here, with the queue on what would have played next, so play goes on from
                        // there. The same song on repeat-one; the end of a queue with nothing after it stays put.
                        // The queue moves before the flag clears, so nothing watching ever sees the flag gone and
                        // the song that ended still the current one.
                        stopHere -> {
                            queue.next(respectRepeatOne = true)
                            mutableStopAfterCurrent.value = false
                        }
                        // A sleep timer set to the end of the track ends here. The listen is still counted;
                        // the queue is left where it is rather than moved on for nobody.
                        sleepEnded -> Unit
                        // What plays next is the room's to say.
                        inRoom() -> togetherManager.ended()
                        else -> queue.next(respectRepeatOne = true)?.let { playEnriched(it) } ?: carryOn(previous.track)
                    }
                }
                // The player went round again on its own. That is a whole listen, counted as one; and
                // if a sleep timer or stop-after-this-song was waiting for the end of the track, this was it.
                // Looping is switched off while either is set, so this second part is belt and braces.
                val looped = current.track != null &&
                    current.track?.queueKey == previous.track?.queueKey &&
                    current.loops > previous.loops
                if (looped) {
                    val heard = if (previous.durationMs > 0) previous.durationMs else previous.positionMs
                    previous.track?.let { recordListen(it, heard, previous.durationMs) }
                    val sleepEnded = sleeper.trackEnded()
                    val stopHere = mutableStopAfterCurrent.compareAndSet(true, false)
                    if (sleepEnded || stopHere) player.pause()
                }
                previous = current
            }
        }
    }

    /**
     * Tells the player to loop exactly when repeat-one is on and nothing is waiting for the track to end.
     *
     * A sleep timer set to "end of track", and stop-after-this-song, need the track to actually end, so
     * looping is lifted for as long as either is set and put back when it is cancelled or used up. The engine
     * is told on every change rather than once, because it forgets nothing but a new track starts from
     * whatever it was last told.
     */
    private fun observeLooping() {
        scope.launch {
            combine(queue.state, sleeper.state, mutableStopAfterCurrent) { queued, timer, stopAfter ->
                queued.repeatMode == RepeatMode.ONE && timer != SleepTimerState.EndOfTrack && !stopAfter
            }.distinctUntilChanged().collect { looping ->
                runCatching { player.setLooping(looping) }
            }
        }
    }

    /**
     * Keeps the player's equaliser in step with the settings: told once at start, and again on every change.
     * A player that has no equaliser leaves it alone.
     */
    // --- Ways of listening the listener chooses ---

    /** Plays faster or slower, keeping the pitch: from half to double the recorded speed. */
    fun setPlaybackSpeed(speed: Float) {
        val rounded = (Math.round(speed.coerceIn(MIN_SPEED, MAX_SPEED) * 20) / 20f)
        updatePreferences { copy(playbackSpeed = rounded) }
    }

    /** Whether the queue running out carries on with similar songs or stops. */
    fun setAutoplay(enabled: Boolean) = updatePreferences { copy(autoplay = enabled) }

    /** The code "sh@d0w": the secret Shadow theme, kept like any theme until another is chosen. */
    fun unlockShadowTheme() = setTheme(ThemePreset.SHADOW)

    /** The second Experimental secret; uses the same saved-theme and takeover flow. */
    fun unlockShadowChaosTheme() = setTheme(ThemePreset.SHADOW_CHAOS)

    /** The listener's own picture behind the Shadow theme, as this device's copy of it; blank for none. */
    fun setShadowPicture(path: String) = updatePreferences { copy(shadowPicture = path) }

    /** Whether lyrics found by a close match say so above them. See [NoctoriumPreferences.lyricsCloseMatchWarning]. */
    fun setLyricsCloseMatchWarning(enabled: Boolean) = updatePreferences { copy(lyricsCloseMatchWarning = enabled) }

    /** Includes a service in Hybrid search, or leaves it out. At least one always stays. */
    fun setHybridSearchService(provider: ProviderType, included: Boolean) {
        val current = mutableSettings.value.preferences.hybridSearch
        val next = if (included) current + provider else current - provider
        if (next.isEmpty()) return
        updatePreferences { copy(hybridSearch = next) }
        if (mutableUi.value.activeSearchMode == SearchMode.HYBRID) search(mutableUi.value.searchQuery)
    }

    /** How many seconds a sleep timer spends lowering the volume before it pauses; zero for none. */
    fun setSleepFade(seconds: Int) = updatePreferences { copy(sleepFadeSeconds = seconds.coerceIn(0, MAX_SLEEP_FADE_SECONDS)) }

    /** Lower-quality audio to use less data, where the platform can choose. */
    fun setDataSaver(saver: DataSaver) = updatePreferences { copy(phone = phone.copy(dataSaver = saver)) }

    /** How many seconds one song fades into the next; 0 for none. See [Crossfade]. */
    fun setCrossfade(seconds: Int) = updatePreferences { copy(crossfadeSeconds = seconds.coerceIn(0, Crossfade.MAX_SECONDS)) }

    /**
     * Tells the player how long a crossfade is, and starts the next song that long before this one ends, for
     * a player that can overlap them. What the end of a song does otherwise -- the listen counted, the queue
     * moved on -- is done here instead, a few seconds early. Not in a room, whose songs change together, and
     * not while a sleep timer or stop-after-this-song is waiting for the song to end.
     */
    fun setSongCache(on: Boolean) = updatePreferences { copy(songCache = on) }
    fun setSongCacheSize(megabytes: Long) = updatePreferences { copy(songCacheMb = megabytes.coerceIn(64L, 65_536L)) }
    fun setLoadNextAhead(on: Boolean) = updatePreferences { copy(loadNextAhead = on) }
    fun setSameLoudness(on: Boolean) = updatePreferences { copy(sameLoudness = on) }

    /** How much the kept songs take now, read from the disk: call off the main thread. */
    fun songCacheBytes(): Long = runCatching { player.songCacheBytes() }.getOrDefault(0L)

    fun clearSongCache() {
        runCatching { player.clearSongCache() }
    }

    private fun observeCrossfade() {
        scope.launch {
            mutableSettings.map { it.preferences.songCache to it.preferences.songCacheMb }.distinctUntilChanged()
                .collect { (on, mb) -> runCatching { player.setSongCache(on, mb * app.noctorium.playback.SongCache.MB) } }
        }
        scope.launch {
            mutableSettings.map { it.preferences.sameLoudness }.distinctUntilChanged()
                .collect { on -> runCatching { player.setSameLoudness(on) } }
        }
        scope.launch {
            combine(mutableSettings.map { it.preferences.crossfadeSeconds }, together.map { it.inRoom }) { seconds, room -> if (room) 0 else seconds }
                .distinctUntilChanged().collect { seconds -> runCatching { player.setCrossfade(seconds * 1_000L) } }
        }
        scope.launch {
            var startedEarlyFor: String? = null
            playback.collect { now ->
                val key = now.track?.queueKey ?: return@collect
                if (key == startedEarlyFor || !player.crossfades || inRoom() || drivingAnotherDevice()) return@collect
                val queued = queue.state.value
                val go = Crossfade.startNextNow(
                    now,
                    seconds = mutableSettings.value.preferences.crossfadeSeconds,
                    hasNext = queued.upcoming != null,
                    inAlbum = queued.context?.originType == PlaybackOrigin.ALBUM,
                    repeatOne = queued.repeatMode == RepeatMode.ONE,
                ) && sleeper.state.value != SleepTimerState.EndOfTrack && !mutableStopAfterCurrent.value
                if (!go) return@collect
                startedEarlyFor = key
                now.track?.let { recordListen(it, now.durationMs, now.durationMs) }
                fromTheTop = key
                queue.next(respectRepeatOne = true)?.let { playEnriched(it) }
            }
        }
    }

    private fun observeSpeed() {
        scope.launch {
            // In a room everyone hears the song as fast as everyone else does.
            combine(mutableSettings.map { it.preferences.playbackSpeed }, together.map { it.inRoom }) { speed, room -> if (room) 1f else speed }
                .distinctUntilChanged().collect { speed ->
                runCatching { player.setSpeed(speed) }
            }
        }
    }

    /**
     * Lowers the volume over the last seconds of a sleep timer, so sleep comes as a fade rather than a cut.
     *
     * The volume goes back to where it was once the timer has paused the music -- or at once, if the timer
     * is cancelled or moved on halfway -- so the next song in the morning is not silent.
     */
    private fun observeSleepFade() {
        scope.launch {
            sleeper.state.collectLatest { timer ->
                val countdown = timer as? SleepTimerState.Countdown ?: return@collectLatest
                val fadeMs = mutableSettings.value.preferences.sleepFadeSeconds * 1_000L
                if (fadeMs <= 0) return@collectLatest
                delay((countdown.endsAtEpochMs - fadeMs - System.currentTimeMillis()).coerceAtLeast(0))
                val from = playback.value.volume
                var reachedEnd = false
                try {
                    while (true) {
                        val left = countdown.endsAtEpochMs - System.currentTimeMillis()
                        if (left <= 0) {
                            reachedEnd = true
                            break
                        }
                        player.setVolume(from * (left.toFloat() / fadeMs).coerceIn(0f, 1f))
                        delay(SLEEP_FADE_STEP_MS)
                    }
                } finally {
                    withContext(NonCancellable) {
                        if (reachedEnd) withTimeoutOrNull(3_000) { playback.first { !it.isPlaying } }
                        player.setVolume(from)
                    }
                }
            }
        }
    }

    /**
     * What plays when the queue runs out: songs like the one that just ended, when the listener wants that.
     *
     * Bandcamp suggests its own; for everything else, YouTube Music's radio after the same song --
     * the song itself where it is YouTube's, or its match there where it is not.
     */
    private fun carryOn(after: Track?) {
        if (inRoom()) return
        // A station has no songs like it to find; whatever it was playing, the station chose.
        val seed = after?.takeUnless { it.provider == ProviderType.RADIO } ?: return
        val preferences = mutableSettings.value.preferences
        if (!preferences.autoplay) return
        // Spotify playing on Spotify carries on by itself, and is followed; see followSpotify.
        if (playsOnSpotify(seed) && preferences.autoplayFrom == AutoplaySource.SAME_SERVICE) return
        scope.launch {
            val (songs, from) = suggestionsAfter(seed, preferences.autoplayFrom)
            val chosen = suggestible(songs, seed, preferences.autoplayAvoidRecent)
            if (chosen.isEmpty()) return@launch
            PlaybackLog.event("autoplay", mapOf("after" to seed.queueKey, "count" to chosen.size, "from" to from.orEmpty()))
            queue.setSuggestions("${seed.queueKey}|${preferences.autoplayFrom}", chosen, from, continuesElsewhere = from == SPOTIFY_CHOOSES)
            queue.next()?.let { playEnriched(it) }
        }
    }

    /**
     * What autoplay is asked for. [autoplay] is part of it even though [seed] is already null without it:
     * switched off far from the queue's end, the request would otherwise look exactly like the last one --
     * nothing to ask for -- and the songs already lined up would stay, still played when the queue ran out.
     */
    private data class SuggestionRequest(
        val autoplay: Boolean,
        val seed: Track?,
        val from: AutoplaySource,
        val avoidRecent: Boolean,
        val asked: Int,
    )

    /**
     * Lines up what autoplay will play after the queue, from the service of the song that ends it.
     *
     * Asked for while the queue's last song, or the one before it, is playing: early enough to be shown
     * under the queue and to be waiting when the queue runs out, and not after every song of a long
     * playlist. A queue that repeats never runs out, and asks for nothing.
     */
    private fun observeSuggestions() {
        scope.launch {
            combine(
                queue.state,
                mutableSettings.map { Triple(it.preferences.autoplay, it.preferences.autoplayFrom, it.preferences.autoplayAvoidRecent) }
                    .distinctUntilChanged(),
                suggestionsAsked,
                together.map { it.inRoom }.distinctUntilChanged(),
            ) { state, (autoplay, from, avoidRecent), asked, room ->
                // A room's queue is everyone's: nothing is lined up after it.
                val nearEnd = !room && state.repeatMode == RepeatMode.OFF && state.tracks.isNotEmpty() &&
                    state.currentIndex >= state.tracks.lastIndex - 1
                SuggestionRequest(
                    autoplay,
                    state.tracks.lastOrNull()?.takeIf { autoplay && nearEnd && it.provider != ProviderType.RADIO },
                    from,
                    avoidRecent,
                    asked,
                )
            }
                .distinctUntilChanged()
                .collectLatest { request ->
                    val seed = request.seed
                    if (seed == null) {
                        // Autoplay switched off, or songs added after the ones these followed: either way they
                        // are not what comes next any more.
                        val kept = queue.state.value
                        val followsLast = kept.suggestionsSeed?.startsWith("${kept.tracks.lastOrNull()?.queueKey}|") == true
                        if (!mutableSettings.value.preferences.autoplay || !followsLast) queue.clearSuggestions()
                        return@collectLatest
                    }
                    val key = "${seed.queueKey}|${request.from}"
                    if (queue.state.value.suggestionsSeed == key) return@collectLatest
                    // Let the song that just started have the connection first.
                    delay(SUGGESTIONS_DELAY_MS)
                    val (songs, from) = suggestionsAfter(seed, request.from)
                    queue.setSuggestions(key, suggestible(songs, seed, request.avoidRecent), from, continuesElsewhere = from == SPOTIFY_CHOOSES)
                }
        }
    }

    /** Autoplay's songs without the seed, and without what was played lately when that is asked. */
    private fun suggestible(songs: List<Track>, seed: Track, avoidRecent: Boolean): List<Track> {
        val recent = if (avoidRecent) rawRecent.mapTo(HashSet(), Track::queueKey) else emptySet()
        return songs.filterNot { it.queueKey == seed.queueKey || it.queueKey in recent || it.queueKey in radioOut }
            .distinctBy(Track::queueKey)
            .take(AUTOPLAY_BATCH)
    }

    /**
     * The songs to carry on with after [seed], and where they come from, as the queue says it.
     *
     * From the seed's own service where it has something to give, which is what makes autoplay sound like
     * the service the listener chose: YouTube Music's radio, SoundCloud's related tracks, Bandcamp's
     * more-from-the-artist. Spotify gives apps no recommendations any more, so after a
     * Spotify song it is more from the same artists, on Spotify -- or, playing on Spotify itself, Spotify's
     * own autoplay, which is followed rather than lined up here. After an Apple Music, Deezer or Tidal song it is
     * whatever that service suggests after it. Anything that comes back empty falls back to YouTube Music's
     * radio, because silence is the one outcome nobody asked for.
     */
    private suspend fun suggestionsAfter(seed: Track, from: AutoplaySource): Pair<List<Track>, String?> {
        val songs: Pair<List<Track>, String?> = try {
            val context = PlaybackContext(seed.provider, PlaybackOrigin.QUEUE, seedTrackId = seed.id)
            val origin = referenceOrigins[seed.queueKey]
            when {
                from == AutoplaySource.YOUTUBE_MUSIC -> youTubeRadioFor(seed) to YOUTUBE_RADIO
                origin?.provider == ProviderType.SPOTIFY -> spotifyMore(origin)
                origin != null -> referenceMore(origin)
                playsOnSpotify(seed) -> return emptyList<Track>() to SPOTIFY_CHOOSES
                seed.provider == ProviderType.SPOTIFY -> spotifyMore(seed)
                seed.provider.isReference -> referenceMore(seed)
                seed.provider == ProviderType.YOUTUBE_MUSIC || seed.provider == ProviderType.YOUTUBE_VIDEO ->
                    youTubeRadio(seed.id) to YOUTUBE_RADIO
                seed.provider == ProviderType.SOUNDCLOUD ->
                    soundCloudClientIds.clientId()?.let { soundCloudRelated.related(seed, it, AUTOPLAY_BATCH + 5) }.orEmpty() to
                        t("Related on SoundCloud")
                seed.provider == ProviderType.BANDCAMP ->
                    bandcamp.getRecommendations(context) to t("More from {0} on Bandcamp", seed.artistLine)

                else -> youTubeRadioFor(seed) to YOUTUBE_RADIO
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            emptyList<Track>() to null
        }
        if (songs.first.isNotEmpty() || from == AutoplaySource.YOUTUBE_MUSIC) return songs
        return runCatching { youTubeRadioFor(seed) }.getOrDefault(emptyList()) to YOUTUBE_RADIO
    }

    /** YouTube Music's radio after [seed]: the song itself where it is YouTube's, its match there otherwise. */
    private suspend fun youTubeRadioFor(seed: Track): List<Track> = when (seed.provider) {
        ProviderType.YOUTUBE_MUSIC, ProviderType.YOUTUBE_VIDEO -> youTubeRadio(seed.id)
        else -> youTubeSongSearch("${seed.artistLine} ${seed.title}", 1).firstOrNull()
            ?.let { match -> youTubeRadio(match.id) }.orEmpty()
    }

    /**
     * More from the artist of a Spotify song, on Spotify: their newest releases' songs, shuffled.
     *
     * What Spotify still lets an app ask about. Its recommendations and related artists were closed to new
     * apps in 2024 and its artists' top songs in 2026, so this is the most Spotify there is to carry on with.
     */
    private suspend fun spotifyMore(seed: Track): Pair<List<Track>, String?> {
        val token = spotifyAccessToken() ?: return emptyList<Track>() to null
        val artist = seed.artists.firstOrNull() ?: return emptyList<Track>() to null
        val albums = spotifyClient.artistAlbums(artist.id, token).valueOrNull().orEmpty().take(SPOTIFY_AUTOPLAY_ALBUMS)
        val songs = kotlinx.coroutines.coroutineScope {
            albums.map { album ->
                async { spotifyClient.albumTracks(album.id.removePrefix(SpotifyClient.ALBUM_PREFIX), token).valueOrNull().orEmpty() }
            }.awaitAll().flatten()
        }
        return songs.filterNot { it.id == seed.id }.shuffled() to t("More from {0} on Spotify", artist.name)
    }

    /**
     * What Apple Music, Deezer or Tidal suggests after one of its songs, through its provider's recommendations:
     * songs of its own, matched on YouTube Music in turn as each is played. Empty where the service has nothing to
     * say, which hands autoplay to YouTube Music's radio.
     */
    private suspend fun referenceMore(seed: Track): Pair<List<Track>, String?> {
        val provider = providers.firstOrNull { it.type == seed.provider } ?: return emptyList<Track>() to null
        val context = PlaybackContext(seed.provider, PlaybackOrigin.QUEUE, seedTrackId = seed.id)
        return provider.getRecommendations(context).filterNot { it.id == seed.id } to
            t("Suggested by {0}", seed.provider.displayName)
    }

    /**
     * Whether to stay with Spotify when it carries on by itself after a song Noctorium asked it to play.
     *
     * Yes when nothing else is waiting here and autoplay is to come from the same service: Spotify's own
     * autoplay is then the queue, and each song it chooses joins Noctorium's as it starts -- listened to,
     * remembered, likeable -- exactly as if it had been chosen here.
     */
    private fun followSpotify(next: Track): Boolean {
        val preferences = mutableSettings.value.preferences
        if (!preferences.autoplay || preferences.autoplayFrom != AutoplaySource.SAME_SERVICE) return false
        val state = queue.state.value
        if (state.upcoming != null) return false
        // As far as it got: the whole song at its end, less where Spotify was asked to move on early.
        state.current?.let { ended -> recordListen(ended, playback.value.positionMs, ended.durationMs ?: 0) }
        queue.addToQueue(next)
        queue.next()
        rememberRecent(next)
        PlaybackLog.event("spotify_followed", mapOf("track" to next.queueKey))
        return true
    }

    /** The queue from the last session, put back at launch, when the listener keeps it. */
    private fun restoreQueue() {
        if (!storedPreferences.keepQueue) return
        val saved = queueStore.load() ?: return
        queue.restore(saved.tracks, saved.index, null, saved.repeatMode)
        saved.tracks.getOrNull(saved.index)?.let { current ->
            if (saved.positionMs > RESUME_MIN_MS) pendingResume = current.queueKey to saved.positionMs
        }
    }

    /**
     * Writes the queue down when it is kept: as it changes, when playback pauses or stops, and once a
     * minute while a song plays -- so a phone that ends the app without warning loses a minute at most,
     * without the file being rewritten every few seconds.
     */
    private fun observeQueueForKeeping() {
        scope.launch {
            combine(
                queue.state,
                playback.map { it.status to it.positionMs / KEEP_POSITION_STEP_MS }.distinctUntilChanged(),
                mutableSettings.map { it.preferences.keepQueue }.distinctUntilChanged(),
            ) { state, _, keep -> state to keep }
                .collectLatest { (state, keep) ->
                    delay(KEEP_QUEUE_PAUSE_MS)
                    withContext(Dispatchers.IO) {
                        if (!keep || state.tracks.isEmpty()) queueStore.clear()
                        else queueStore.save(keptQueue(state))
                    }
                }
        }
    }

    /** Writes the hearts down whenever they change -- a like, an unlike, a sync, a sign-out -- a moment after. */
    private fun observeLikesForKeeping() {
        scope.launch {
            mutableLikes.map { it.likedKeys }.distinctUntilChanged().drop(1).collectLatest { liked ->
                delay(KEEP_QUEUE_PAUSE_MS)
                withContext(Dispatchers.IO) { likesStore.save(liked) }
            }
        }
    }

    private fun keptQueue(state: app.noctorium.playback.QueueState) = app.noctorium.playback.SavedQueue(
        tracks = state.tracks,
        index = state.currentIndex.coerceAtLeast(0),
        // Where the song playing has got to; or, before anything has played since launch, where it was left
        // last time -- writing nothing played yet as "from the top" would lose that the moment it is restored.
        positionMs = when {
            playback.value.track?.queueKey == state.current?.queueKey -> playback.value.positionMs
            pendingResume?.first == state.current?.queueKey -> pendingResume?.second ?: 0
            else -> 0
        },
        repeatMode = state.repeatMode,
    )

    private suspend fun youTubeRadio(videoId: String): List<Track> {
        val keys = innertubeKeys.keys() ?: return emptyList()
        val session = youTubeSession() ?: YouTubeSession(keys, null)
        return youTubeMusic.radio(videoId, AUTOPLAY_BATCH + 5, session)
    }

    private fun observeEqualizer() {
        scope.launch {
            mutableSettings.map { it.preferences.equalizer }.distinctUntilChanged().collect { equalizer ->
                runCatching { player.setEqualizer(equalizer) }
            }
        }
    }

    /** Tells the player how much of the sound to measure for the visualiser chosen: once at start, and on every change. */
    private fun observeVisualiser() {
        scope.launch {
            combine(mutableSettings.map { it.preferences.visualiser }, visualiserOpen) { style, open -> if (open) style.orBars() else style }
                .distinctUntilChanged()
                .collect { style -> runCatching { player.setAnalysis(style.wants) } }
        }
    }

    /**
     * The player's visualiser button: the visualiser large, over the cover, while [open] -- measured for Bars even
     * where Settings has the visualiser off, since the button asked for it.
     */
    fun setVisualiserOpen(open: Boolean) {
        visualiserOpen.value = open
    }

    /**
     * Keeps the player's booster at the level in the settings: told once at start, which is what brings a boost
     * back after a restart, and again on every change. A player that cannot boost leaves it alone.
     */
    private fun observeVolumeBoost() {
        scope.launch {
            mutableSettings.map { VolumeBoost.clamp(it.preferences.volumeBoostPercent) }.distinctUntilChanged().collect { level ->
                runCatching { player.setVolumeBoostPercent(level) }
            }
        }
    }

    /**
     * Fetches the address of whatever is coming next while the current track is still playing.
     *
     * Finding where a track's audio is was the whole of the wait between one track and the next -- and
     * the whole of the wait after pressing next. Done a few seconds into the current track, once its own
     * buffering has had the connection to itself, the answer is sitting in the backend when the queue asks
     * for it. Re-run whenever the upcoming track changes: a track slipped in with "play next", shuffle
     * switched on, repeat switched off at the last song.
     */
    private fun observeUpcoming() {
        scope.launch {
            combine(playback, queue.state) { playing, queued ->
                val settled = playing.status == PlaybackStatus.PLAYING || playing.status == PlaybackStatus.PAUSED
                queued.upcoming?.takeIf { settled && it.queueKey != playing.track?.queueKey }
            }.distinctUntilChanged { old, new -> old?.queueKey == new?.queueKey }.collect { upcoming ->
                prefetchJob?.cancel()
                prefetchJob = upcoming?.let { track ->
                    launch {
                        delay(PREFETCH_AFTER_MS)
                        val playable = prefetch(track) ?: return@launch
                        loadAhead(playable)
                    }
                }
            }
        }
    }

    private var prefetchJob: Job? = null

    /**
     * Looks up the track played last, shortly after launch, when the connection is not paid for by the
     * megabyte.
     *
     * Two things are bought with one request. The track at the front of "Where you left off" is the
     * likeliest first tap, and it then starts at once. And on the phone the first look at any YouTube page
     * after a cold start is nearly two seconds slower than every one after it -- the player's own
     * JavaScript has to be fetched and read before a single address can be worked out -- so whichever
     * track is tapped first is faster for this having run. On mobile data that megabyte or two is not
     * spent on a guess.
     */
    private fun warmUpForTheLikeliestPlay() {
        scope.launch {
            delay(WARM_UP_AFTER_MS)
            if (system.isConnectionMetered()) return@launch
            val likeliest = rawRecent.firstOrNull() ?: return@launch
            if (likeliest.provider.isReference) return@launch
            prefetch(likeliest)
        }
    }

    /** The address for [track], looked up now and remembered by the backend; the track it is for. Quiet about failure. */
    private suspend fun prefetch(track: Track): Track? {
        // A downloaded track needs no address, and a reference -- a Spotify, Apple Music, Deezer or Tidal track --
        // needs matching first, which is done here too, since the match is remembered and is the slower half of
        // playing one.
        if (downloads.localFile(track) != null) return null
        // Played by Spotify's app, which needs nothing looked up in advance.
        if (playsOnSpotify(track)) return null
        val playable = if (track.provider.isReference) {
            runCatching { resolveReference(track, quiet = true) }.getOrNull() ?: return null
        } else {
            track
        }
        if (playable.sourceUrl.isBlank()) return null
        PlaybackLog.event("prefetch", mapOf("track" to playable.queueKey))
        ytDlp.prefetchAudio(playable.sourceUrl)
        return playable
    }

    /**
     * The whole of the next song saved into the song cache while this one plays, when asked for in Settings: skipping
     * to it then starts from the disk. Not on a metered connection, and not with the song cache off. Cancelled with
     * the prefetch when the next song changes.
     */
    private suspend fun loadAhead(track: Track) {
        val preferences = settings.value.preferences
        if (!preferences.loadNextAhead || !preferences.songCache || system.isConnectionMetered()) return
        val address = runCatching { withContext(Dispatchers.IO) { ytDlp.resolveAudio(track.sourceUrl) } }.getOrNull() ?: return
        PlaybackLog.event("load_ahead", mapOf("track" to track.queueKey))
        runCatching { player.loadAhead(track, address) }.onFailure { if (it is CancellationException) throw it }
    }

    /**
     * A failure worded for the listener, with the platform's view of the network when it has one.
     *
     * The generic wording says "no internet" for every failed lookup. A phone can often say more -- that
     * it has no connection, that its Wi-Fi leads nowhere, or that this app in particular has been cut off
     * while everything else is online -- and that last one is the case somebody cannot work out alone.
     */
    private fun explainFailure(error: Throwable): String =
        if (networkFailureMessage(error) != null) {
            system.describeNetworkProblem() ?: readableFailure(error)
        } else {
            readableFailure(error)
        }


    // --- Noctorium account, and the listening it counts ---

    /** Picks a saved session back up, so signing in is something done once rather than every launch. */
    private fun restoreNoctoriumAccount() {
        scope.launch {
            val token = withContext(Dispatchers.IO) { storedNoctoriumToken() }
            if (token.isNullOrBlank()) return@launch
            val user = accountClient.whoAmI(token)
            if (user == null) {
                // Unreachable and rejected look the same from here, so the token is kept: dropping it on a
                // moment of no connectivity would sign the listener out for being offline.
                mutableAccount.update { it.copy(message = null) }
                return@launch
            }
            mutableAccount.update { it.copy(user = user, message = null) }
            prepareConnect()
            refreshListeningStats()
            pullRecent(token)
        }
    }

    fun signUpToNoctorium(email: String, password: String, displayName: String, inviteCode: String = "") =
        authenticateNoctorium { accountClient.signUp(email.trim(), password, displayName.trim(), inviteCode) }

    /** Looks for the server at [typed], for the listener to see what it is before they use it: [server]'s `found`. */
    fun findServer(typed: String) {
        if (mutableAccount.value.signedIn) return
        serverJob?.cancel()
        mutableServer.update { it.copy(looking = true, found = null, problem = null) }
        serverJob = scope.launch {
            when (val answer = findNoctoriumServer(typed)) {
                is ServerAnswer.Found -> mutableServer.update { it.copy(looking = false, found = answer.server) }
                is ServerAnswer.No -> mutableServer.update { it.copy(looking = false, problem = answer.why) }
                ServerAnswer.OurOwn ->
                    if (mutableServer.value.current != null) useServer(null)
                    else mutableServer.update { it.copy(looking = false, problem = t("That is Noctorium's own server, which you are using.")) }
            }
        }
    }

    fun forgetFoundServer() {
        serverJob?.cancel()
        mutableServer.update { ServerChoice(it.current) }
    }

    /** Signs in to [other] from now on, or to Noctorium's own with null. Only while signed out, and not in the middle of signing in: an account is on one server. */
    fun useServer(other: NoctoriumServer?) {
        if (mutableAccount.value.signedIn || mutableAccount.value.busy) return
        mutableServer.update { it.copy(looking = true, problem = null) }
        scope.launch {
            // Nobody is signed in, but a sign-in may be kept from when the server before could not be reached.
            cancelDeviceSignIn()
            signOutOfNoctorium()
            val kept = withContext(Dispatchers.IO) {
                runCatching {
                    credentials.remove(NOCTORIUM_TOKEN)
                    if (other == null) credentials.remove(NOCTORIUM_SERVER)
                    else credentials.put(NOCTORIUM_SERVER, SERVER_JSON.encodeToString(NoctoriumServer.serializer(), other))
                }
            }
            kept.onFailure { problem ->
                mutableServer.update { it.copy(looking = false, problem = t("The server could not be saved: {0}", describeFailure(problem))) }
                return@launch
            }
            clearNoctoriumMessage()
            goToServer(other)
        }
    }

    private fun goToServer(other: NoctoriumServer?) {
        accountClient.server = other
        togetherClient.server = other
        togetherManager.moved()
        mutableServer.value = ServerChoice(other)
    }

    /** Whether which server the kept sign-in is for is known. Where it cannot be read, the sign-in is not used at all. */
    private fun serverKnown(): Boolean = synchronized(mutableServer) {
        if (serverRead) return true
        val kept = runCatching { credentials.get(NOCTORIUM_SERVER) }.getOrElse { return false }
        if (!kept.isNullOrBlank()) {
            goToServer(runCatching { SERVER_JSON.decodeFromString(NoctoriumServer.serializer(), kept) }.getOrElse { return false })
        }
        serverRead = true
        true
    }

    fun logInToNoctorium(email: String, password: String) =
        authenticateNoctorium { accountClient.logIn(email.trim(), password) }

    /**
     * Signs in with a session somebody already has, rather than with a password.
     *
     * The phone's debug build is handed one through adb, so that a made-up account on a service running on
     * the computer is used without its password ever being typed into the phone. Asked of the service before
     * it is kept, exactly as a stored session is at launch.
     */
    fun useNoctoriumSession(token: String) = authenticateNoctorium {
        val user = accountClient.whoAmI(token.trim())
        if (user == null) AccountResult.Refused(t("The service did not recognise that session."))
        else AccountResult.Success(user, token.trim())
    }

    private fun authenticateNoctorium(attempt: suspend () -> AccountResult) {
        if (mutableAccount.value.busy) return
        scope.launch {
            mutableAccount.update { it.copy(busy = true, message = null) }
            when (val result = attempt()) {
                is AccountResult.Success -> signedInToNoctorium(result)
                is AccountResult.Refused -> mutableAccount.update { it.copy(busy = false, message = result.message, verification = null) }
                is AccountResult.Unreachable -> mutableAccount.update { it.copy(busy = false, message = result.message) }
                is AccountResult.Verify -> mutableAccount.update { it.copy(busy = false, verification = result.challenge, message = result.challenge.message) }
            }
        }
    }

    /**
     * The codes two-step verification asks for after the password: an authenticator app's, Telegram's, or a backup code.
     * Whichever are given count; in strict mode both ways are needed, and they may come one at a time.
     */
    fun verifyNoctorium(totp: String? = null, telegram: String? = null, backup: String? = null) {
        val waiting = mutableAccount.value.verification ?: return
        authenticateNoctorium { accountClient.verify(waiting, totp, telegram, backup) }
    }

    /** Asks the login bot to send this sign-in's code on Telegram. */
    fun sendNoctoriumTelegramCode() {
        val waiting = mutableAccount.value.verification ?: return
        scope.launch {
            val problem = accountClient.sendTelegramCode(waiting)
            mutableAccount.update { it.copy(message = problem ?: t("Sent. Check Telegram for the code.")) }
        }
    }

    fun cancelNoctoriumVerification() = mutableAccount.update { it.copy(verification = null, message = null) }

    private suspend fun signedInToNoctorium(result: AccountResult.Success) {
        // Before the new sign-in is kept: no sync in between may take one account's playlists to another.
        playlistAccountIs(result.user.id)
        val kept = withContext(Dispatchers.IO) { runCatching { credentials.put(NOCTORIUM_TOKEN, result.token) } }
        kept.onFailure { problem ->
            // Everything the account does reads the token back from there, so without it this is not signed in.
            SettingsLog.event("session_not_kept", mapOf("error" to describeFailure(problem)))
            mutableAccount.update {
                it.copy(busy = false, deviceSignIn = null, verification = null, message = t("Your sign-in could not be saved: {0}", describeFailure(problem)))
            }
            return
        }
        mutableAccount.update {
            it.copy(
                user = result.user, busy = false, deviceSignIn = null, verification = null,
                message = t("Signed in as {0}.", result.user.displayName),
            )
        }
        prepareConnect()
        reportPlays()
        refreshListeningStats()
        scope.launch { syncScrobblersWithAccount(result.token) }
        scope.launch { pullRecent(result.token) }
        // Signing in answers only the name and address; the username, picture and the rest are asked for.
        scope.launch {
            accountClient.whoAmI(result.token)?.let { whole -> mutableAccount.update { if (it.user?.id == whole.id) it.copy(user = whole) else it } }
        }
        mutableSettings.value.preferences.let { if (!it.settingsSync && !it.settingsSyncAsked) mutableSettingsSync.value = SettingsSyncState(offer = true) }
    }

    /**
     * Last.fm and ListenBrainz, kept with the Noctorium account: on signing in, what the account has linked is connected
     * here, unless this app is connected already; and what is connected here but not on the account is saved to it, so
     * the next app signed in takes it too. Disconnecting here leaves the account's link alone.
     */
    private suspend fun syncScrobblersWithAccount(token: String) {
        val linked = accountClient.scrobblers(token) ?: return
        val here = scrobbleManager.state.value
        val lastFmUser = linked.lastFmUsername
        val lastFmKey = linked.lastFmSessionKey
        if (lastFmUser != null && lastFmKey != null && here.lastFm.status != ScrobbleConnectionStatus.CONNECTED) {
            if (runCatching { scrobbleManager.adoptLastFm(lastFmUser, lastFmKey) }.getOrDefault(false)) {
                rememberScrobblerUsername(AudioscrobblerSite.LAST_FM, lastFmUser)
            }
        }
        val listenBrainzUser = linked.listenBrainzUsername
        val listenBrainzToken = linked.listenBrainzToken
        if (listenBrainzUser != null && listenBrainzToken != null && here.listenBrainz.status != ScrobbleConnectionStatus.CONNECTED) {
            runCatching { scrobbleManager.adoptListenBrainz(listenBrainzUser, listenBrainzToken) }
                .onSuccess { updatePreferences { copy(listenBrainzUsername = listenBrainzUser) } }
        }
        if (lastFmKey == null || listenBrainzToken == null) saveScrobblersToAccount(token, lastFm = lastFmKey == null, listenBrainz = listenBrainzToken == null)
    }

    /** What this app is connected to, saved to the Noctorium account when signed in to one. */
    private suspend fun saveScrobblersToAccount(token: String? = null, lastFm: Boolean = true, listenBrainz: Boolean = true) {
        val signedIn = token ?: withContext(Dispatchers.IO) { storedNoctoriumToken() } ?: return
        if (mutableAccount.value.user == null && token == null) return
        if (lastFm) {
            val user = mutableSettings.value.preferences.lastFmUsername.ifBlank { scrobbleManager.state.value.lastFm.username.orEmpty() }
            val key = scrobbleManager.lastFmSessionForAccount()
            if (key != null && user.isNotBlank()) accountClient.saveLastFm(signedIn, user, key)
        }
        if (listenBrainz) scrobbleManager.listenBrainzTokenForAccount()?.let { accountClient.saveListenBrainz(signedIn, it) }
    }

    private var deviceSignInJob: Job? = null

    /**
     * Signs in from a browser -- with Discord, Telegram or email, whichever the listener has -- for screens
     * where typing a password is no fun or there is none to type. The service hands over a code; this opens its page
     * where there is a browser (a TV or a terminal shows the code to use on a phone instead) and asks every few
     * seconds until the listener has allowed it there, then signs in exactly as a password would.
     */
    fun startDeviceSignIn() {
        if (mutableAccount.value.busy || deviceSignInJob?.isActive == true) return
        deviceSignInJob = scope.launch {
            mutableAccount.update { it.copy(busy = true, message = null) }
            val start = accountClient.startDeviceSignIn()
            if (start == null) {
                mutableAccount.update { it.copy(busy = false, message = t("Could not reach the Noctorium service.")) }
                return@launch
            }
            val expires = System.currentTimeMillis() + start.expiresInSeconds * 1000
            mutableAccount.update { it.copy(busy = false, deviceSignIn = DeviceSignInWaiting(start.code, start.url, expires)) }
            runCatching { system.openUrl(start.url) }
            while (System.currentTimeMillis() < expires) {
                kotlinx.coroutines.delay(start.intervalSeconds * 1000)
                when (val poll = accountClient.pollDeviceSignIn(start.pollToken)) {
                    is DeviceSignInPoll.SignedIn -> return@launch signedInToNoctorium(poll.result)
                    is DeviceSignInPoll.Over -> {
                        mutableAccount.update { it.copy(deviceSignIn = null, message = poll.message) }
                        return@launch
                    }
                    DeviceSignInPoll.Waiting, DeviceSignInPoll.Unreachable -> Unit
                }
            }
            mutableAccount.update { it.copy(deviceSignIn = null, message = t("The code expired. Start again for a new one.")) }
        }
    }

    /** Opens the sign-in page again, for somebody who closed the tab. */
    fun openDeviceSignInPage() {
        mutableAccount.value.deviceSignIn?.let { runCatching { system.openUrl(it.url) } }
    }

    fun cancelDeviceSignIn() {
        deviceSignInJob?.cancel()
        mutableAccount.update { it.copy(deviceSignIn = null, busy = false) }
    }

    fun signOutOfNoctorium() {
        scope.launch(Dispatchers.IO) {
            runCatching { credentials.remove(NOCTORIUM_TOKEN) }
            // Every name. Clearing only the current one would leave an old session to be adopted
            // again on the next launch, signing the listener back in after they asked to be out.
            LEGACY_NOCTORIUM_TOKENS.forEach { legacy -> runCatching { credentials.remove(legacy) } }
        }
        // The key goes with the account. Leaving it behind would keep this device answering commands
        // from an account it is no longer signed in to.
        connectManager.forgetKey()
        leaveRoom()
        // The next account is asked about its own settings.
        settingsSync.forget()
        mutableSettingsSync.value = SettingsSyncState()
        updatePreferences { copy(settingsSync = false, settingsSyncAsked = false) }
        mutableFriendsPlaying.value = emptyList()
        peopleJob?.cancel()
        mutablePeople.value = PeopleState()
        unreportedPlays.clear()
        mutableAccount.value = NoctoriumAccountState(message = t("Signed out of your Noctorium account."))
        sharedPlaylists.signedOut()
        playlistAccountIs(null)
    }

    fun clearNoctoriumMessage() = mutableAccount.update { it.copy(message = null) }

    /**
     * One change on the account screen, as the service's `/api/account/profile` takes it: [action] is `name`, `email`,
     * `password`, `delete`, `avatar-discord`, `avatar-telegram` or `avatar-remove`, and [fields] its `name`, `email`,
     * `password`, `current`, `code` and `confirm`. An email or password change signs the other devices out and hands
     * this one a new token, which is kept; deleting signs out here too.
     */
    fun changeNoctoriumProfile(action: String, fields: Map<String, String> = emptyMap()) =
        profileChange { token -> accountClient.changeProfile(token, action, fields) }

    /** A new profile picture: a JPEG the app has already cropped and shrunk to 256 pixels. */
    fun uploadNoctoriumAvatar(jpeg: ByteArray) = profileChange { token -> accountClient.uploadAvatar(token, jpeg) }

    /** Asks the login bot for a code to prove a change with, when the account's two-step verification uses Telegram. */
    fun sendNoctoriumProfileTelegramCode() = profileChange { token ->
        accountClient.sendProfileTelegramCode(token)?.let { ProfileChange(error = it) } ?: ProfileChange(error = t("Sent. Check Telegram for the code."))
    }

    fun clearNoctoriumProfileError() = mutableAccount.update { it.copy(profileError = null) }

    // --- Settings: a backup file, and the same on every device ---

    private val settingsSync = SettingsSync()
    private val mutableSettingsSync = MutableStateFlow(SettingsSyncState())
    val settingsSyncState: StateFlow<SettingsSyncState> = mutableSettingsSync.asStateFlow()

    /** The offer after signing in, answered with no: not asked again until somebody signs in anew. */
    fun declineSettingsSync() {
        mutableSettingsSync.value = SettingsSyncState()
        updatePreferences { copy(settingsSyncAsked = true) }
    }

    /**
     * Keeps settings with the account, or stops. Switched on with settings on the account already, it first asks whose to
     * keep ([SettingsSyncState.choose]), answered by [chooseSettings]. Switched off, the account's stay for the others.
     */
    fun setSettingsSync(on: Boolean) {
        if (!on) {
            settingsSync.forget()
            mutableSettingsSync.value = SettingsSyncState()
            updatePreferences { copy(settingsSync = false, settingsSyncAsked = true) }
            return
        }
        settingsSyncStep { account, token ->
            val kept = accountClient.settingsStore(token).kept() ?: return@settingsSyncStep t("Could not reach your account.")
            if (kept.settings != null) mutableSettingsSync.update { it.copy(choose = true) }
            else if (!settingsSync.sendAll(account, accountClient.settingsStore(token), mutableSettings.value.preferences)) return@settingsSyncStep t("Your settings could not be saved to your account.")
            else updatePreferences { copy(settingsSync = true, settingsSyncAsked = true) }
            null
        }
    }

    /** Whose settings to keep, when both the account and this device have some. The others are gone, so a backup is kept: [undoRestore]. */
    fun chooseSettings(theAccounts: Boolean) = settingsSyncStep { account, token ->
        val store = accountClient.settingsStore(token)
        settingsSync.forget()
        if (theAccounts) keepForUndo()
        val done = if (theAccounts) settingsSync.sync(account, store, ::changeSettings) else settingsSync.sendAll(account, store, mutableSettings.value.preferences)
        if (!done) return@settingsSyncStep t("Could not reach your account.")
        updatePreferences { copy(settingsSync = true, settingsSyncAsked = true) }
        mutableSettingsSync.value = SettingsSyncState()
        null
    }

    /** Takes the kept settings off the account; every device keeps its own, and this one stops syncing. */
    fun deleteSyncedSettings() = settingsSyncStep { _, token ->
        if (!accountClient.forgetSettings(token)) return@settingsSyncStep t("Could not reach your account.")
        setSettingsSync(false)
        mutableSettings.update { it.copy(message = t("Your account keeps no settings any more.")) }
        null
    }

    private fun settingsSyncStep(step: suspend (account: Long, token: String) -> String?) {
        val account = mutableAccount.value.user?.id ?: return
        if (mutableSettingsSync.value.busy) return
        mutableSettingsSync.update { it.copy(offer = false, busy = true, problem = null) }
        scope.launch {
            val token = withContext(Dispatchers.IO) { storedNoctoriumToken() }
            val problem = if (token.isNullOrBlank()) t("Sign in again first.") else step(account, token)
            mutableSettingsSync.update { it.copy(busy = false, problem = problem) }
        }
    }

    /** Settings from elsewhere, put in place in one step and told to whatever does not watch them. */
    private fun changeSettings(change: (NoctoriumPreferences) -> NoctoriumPreferences): NoctoriumPreferences {
        var changed = mutableSettings.value.preferences
        updatePreferences { change(this).also { changed = it } }
        discordPresence.apply(changed.discord, playback.value, scope)
        return changed
    }

    /** While it is on: a few seconds after a setting changed here, and now and then for what changed elsewhere. */
    private fun observeSettingsForSync() {
        scope.launch {
            combine(mutableSettings.map { it.preferences }.distinctUntilChanged(), mutableAccount.map { it.user?.id }.distinctUntilChanged()) { preferences, account ->
                if (preferences.settingsSync && account != null) account to TravellingSettings.of(preferences) else null
            }.distinctUntilChanged().collectLatest { now ->
                val account = now?.first ?: return@collectLatest
                while (true) {
                    delay(SETTINGS_SETTLE_MS)
                    // Once begun it is finished: stopped between changing the settings here and saying so, it would begin again for nothing.
                    withContext(kotlinx.coroutines.NonCancellable) {
                        val token = withContext(Dispatchers.IO) { storedNoctoriumToken() }
                        if (!token.isNullOrBlank()) runCatching { settingsSync.sync(account, accountClient.settingsStore(token), ::changeSettings) }
                    }
                    delay(SETTINGS_RENEW_MS)
                }
            }
        }
    }

    /** This device's settings as a backup file's text: see [TravellingSettings]. */
    fun settingsBackup(): String = TravellingSettings.backup(mutableSettings.value.preferences)

    /** What restoring [backup] would change, by name; null for a file that is not a backup. */
    fun settingsBackupChanges(backup: String): List<String>? = TravellingSettings.read(backup)?.let { TravellingSettings.changes(mutableSettings.value.preferences, it) }

    fun restoreSettings(backup: String) {
        val values = TravellingSettings.read(backup) ?: return
        keepForUndo()
        changeSettings { TravellingSettings.onto(it, values) }
        mutableSettings.update { it.copy(message = t("Settings restored.")) }
    }

    private val beforeRestore: Path? get() = AppDirectories.resolve("settings-before-restore.json")
    private val mutableCanUndoRestore = MutableStateFlow(beforeRestore?.let { java.nio.file.Files.exists(it) } == true)
    val canUndoRestore: StateFlow<Boolean> = mutableCanUndoRestore.asStateFlow()

    private fun keepForUndo() {
        beforeRestore?.let { path -> mutableCanUndoRestore.value = runCatching { app.noctorium.platform.TextFiles.write(path, settingsBackup()) }.isSuccess }
    }

    /** The settings from before the last restore, or before the account's were taken. */
    fun undoRestore() {
        val path = beforeRestore ?: return
        val values = app.noctorium.platform.TextFiles.read(path)?.let(TravellingSettings::read)
        runCatching { java.nio.file.Files.deleteIfExists(path) }
        mutableCanUndoRestore.value = false
        if (values != null) changeSettings { TravellingSettings.onto(it, values) }
    }

    // --- Friends: what they are playing ---

    private val mutableFriendsPlaying = MutableStateFlow<List<Person>>(emptyList())

    /** Home's Friends row: the friends who show what they play and are playing now, each with their song and perhaps their room. */
    val friendsPlaying: StateFlow<List<Person>> = mutableFriendsPlaying.asStateFlow()

    /** Asks who is playing what, again every minute, for as long as it is waited for: while Home is on the screen. */
    suspend fun followFriends() {
        mutableAccount.map { it.user?.id }.distinctUntilChanged().collectLatest { account ->
            if (account == null) return@collectLatest mutableFriendsPlaying.update { emptyList() }
            while (true) {
                val reply = withPeopleToken(accountClient::friendsActivity)
                // Out of reach for a moment: the row stays as it was.
                if (reply.error == null) mutableFriendsPlaying.value = reply.people.filter { it.nowPlaying != null }
                delay(FRIENDS_EVERY_MS)
            }
        }
    }

    // --- People: finding and following others ---

    private val mutablePeople = MutableStateFlow(PeopleState())

    /** The People part of the account screen. */
    val people: StateFlow<PeopleState> = mutablePeople.asStateFlow()
    private var peopleJob: Job? = null

    /** Searches as it is typed; with nothing typed, shows the list chosen. */
    fun searchPeople(text: String) {
        mutablePeople.update { it.copy(query = text, opened = null) }
        loadPeople(PEOPLE_TYPING_MS)
    }

    fun showPeople(list: PeopleList) {
        mutablePeople.update { it.copy(query = "", list = list, opened = null) }
        loadPeople(0)
    }

    private fun loadPeople(after: Long) {
        peopleJob?.cancel()
        mutablePeople.update { it.copy(found = emptyList(), loading = true, error = null) }
        peopleJob = scope.launch {
            delay(after)
            val shown = mutablePeople.value
            val reply = withPeopleToken { token -> if (shown.searching) accountClient.searchPeople(token, shown.query.trim()) else accountClient.people(token, shown.list) }
            mutablePeople.update { it.copy(found = reply.people, loading = false, error = reply.error) }
        }
    }

    private suspend fun withPeopleToken(ask: suspend (String) -> PeopleReply): PeopleReply {
        val token = withContext(Dispatchers.IO) { storedNoctoriumToken() }
        return if (token.isNullOrBlank()) PeopleReply(error = t("Sign in again first.")) else ask(token)
    }

    private var personJob: Job? = null

    /**
     * Shows somebody's profile, as much of it as the listener may see, and asks again every [PERSON_REFRESH_MS] while it
     * stays open, so what they play now is what they play now.
     */
    fun openPerson(username: String) {
        personJob?.cancel()
        personJob = scope.launch {
            while (true) {
                val reply = withPeopleToken { accountClient.person(it, username) }
                mutablePeople.update { it.copy(opened = reply.people.firstOrNull() ?: it.opened, error = reply.error) }
                delay(PERSON_REFRESH_MS)
                if (mutablePeople.value.opened?.username != username) break
            }
        }
    }

    fun closePerson() {
        personJob?.cancel()
        mutablePeople.update { it.copy(opened = null) }
    }

    /** Plays here the song somebody is playing: YouTube Music's best match for its artist and title. */
    fun playWhatTheyPlay(track: app.noctorium.account.PersonTrack) {
        scope.launch {
            val found = playableFound(app.noctorium.songfind.FoundSong(title = track.title, artist = track.artist))
            if (found == null) mutableUi.update { it.copy(errorMessage = t("\"{0}\" was not found to play here.", track.title)) }
            else playFromSearch(found)
        }
    }

    /** Follows [person], or stops following them. */
    fun followPerson(person: Person) = actOnPerson(person, if (person.following) "unfollow" else "follow")

    /** Takes [person] off the listener's followers, and so off their friends. */
    fun removeFollower(person: Person) = actOnPerson(person, "remove")

    private fun actOnPerson(person: Person, action: String) {
        scope.launch {
            val reply = withPeopleToken { accountClient.actOnPerson(it, person.username, action) }
            val now = reply.people.firstOrNull()
            mutablePeople.update { state ->
                if (now == null) return@update state.copy(error = reply.error)
                state.copy(
                    found = state.found.map { if (it.username == now.username) now else it },
                    opened = if (state.opened?.username == now.username) now else state.opened,
                    error = null,
                )
            }
            // The counts beside the lists.
            if (now != null) withContext(Dispatchers.IO) { storedNoctoriumToken() }?.let { accountClient.whoAmI(it) }?.let { user -> mutableAccount.update { it.copy(user = user) } }
        }
    }

    private fun profileChange(send: suspend (token: String) -> ProfileChange) {
        if (mutableAccount.value.profileBusy || mutableAccount.value.user == null) return
        scope.launch {
            mutableAccount.update { it.copy(profileBusy = true, profileError = null) }
            val token = withContext(Dispatchers.IO) { storedNoctoriumToken() }
            val change = if (token.isNullOrBlank()) ProfileChange(error = t("Sign in again first.")) else send(token)
            if (change.deleted) {
                signOutOfNoctorium()
                mutableAccount.update { it.copy(message = t("Your Noctorium account is deleted.")) }
                return@launch
            }
            val kept = change.token?.also { fresh -> withContext(Dispatchers.IO) { runCatching { credentials.put(NOCTORIUM_TOKEN, fresh) } } } ?: token
            val user = if (change.error == null && kept != null) accountClient.whoAmI(kept) else null
            mutableAccount.update { it.copy(user = user ?: it.user, profileBusy = false, profileError = change.error) }
        }
    }

    // --- Updating ---

    /**
     * Looks for a newer Noctorium.
     *
     * [quietly] is for the check at launch: nothing is said when there is nothing to say, and a check
     * that could not reach GitHub is not worth a message on a screen nobody asked to see. Pressing the
     * button in settings is not quiet, because somebody who asked deserves an answer either way.
     */
    fun checkForUpdates(quietly: Boolean = false) {
        if (mutableUpdates.value.busy) return
        updateJob?.cancel()
        updateJob = scope.launch {
            mutableUpdates.update { it.copy(checking = true, message = null) }
            val result = updateChecker.check()
            if (result !is UpdateCheck.Failed) updateClock.answered()
            when (result) {
                is UpdateCheck.Available -> mutableUpdates.update {
                    it.copy(
                        checking = false,
                        available = result.update,
                        prompt = result.update.takeIf {
                            shouldPromptAbout(result.update.version, quietly, dismissedUpdateVersion())
                        },
                        message = null,
                    )
                }
                UpdateCheck.UpToDate -> mutableUpdates.update {
                    it.copy(
                        checking = false,
                        available = null,
                        message = if (quietly) null else t("This is the newest Noctorium."),
                    )
                }
                is UpdateCheck.Failed -> mutableUpdates.update {
                    it.copy(checking = false, message = if (quietly) null else result.message)
                }
            }
        }
    }

    /**
     * The quiet check, when one is due and the listener wants them. Called while Noctorium is open, and each time it
     * comes to the front: a phone keeps an app alive for days, so its launch alone would hardly ever look.
     */
    fun checkForUpdatesIfDue() {
        if (checkForUpdatesAtLaunch && mutableSettings.value.preferences.updates.checkOnLaunch && updateClock.due()) checkForUpdates(quietly = true)
    }

    /**
     * Fetches the update and hands it to whatever installs things here.
     *
     * Nothing is run that was not checked against the checksum the release published, and nothing is
     * installed by this application itself -- the last word belongs to the platform's own installer,
     * which asks again.
     */
    fun installUpdate() {
        val update = mutableUpdates.value.available ?: return
        val file = update.file
        if (file == null || !updateInstaller.channel.canInstallItself) {
            mutableUpdates.update { it.copy(message = t("Open the release page to get this one.")) }
            return
        }
        if (mutableUpdates.value.busy) return
        updateJob?.cancel()
        updateJob = scope.launch {
            // Saying yes closes the offer as surely as saying no does.
            mutableUpdates.update { it.copy(prompt = null, downloading = 0f, message = null) }
            // The download, the checksum and the handover, by the same road the terminal player takes.
            val outcome = updateInstaller.fetchAndInstall(update, updateDownloader) { fraction ->
                mutableUpdates.update { it.copy(downloading = fraction) }
            }
            mutableUpdates.update { it.copy(downloading = null, message = outcome.message) }
        }
    }

    /** Opens Noctorium's page for a new issue with [report] filled in, for the listener to read there and send. */
    fun reportCrash(report: app.noctorium.diagnostics.CrashReport) {
        app.noctorium.diagnostics.CrashLog.dismiss()
        runCatching { system.openUrl(app.noctorium.diagnostics.CrashLog.issueUrl(report)) }
            .onFailure { mutableSettings.update { it.copy(message = t("Could not open the browser. Copy the report instead.")) } }
    }

    fun copyCrash(report: app.noctorium.diagnostics.CrashReport) {
        runCatching { system.copyToClipboard(report.text) }
            .onSuccess { mutableSettings.update { it.copy(message = t("Report copied.")) } }
            .onFailure { mutableSettings.update { it.copy(message = t("Could not reach the clipboard.")) } }
    }

    /**
     * Opens the release in a browser.
     *
     * The way out of every case Noctorium cannot handle: an unzipped copy, a release with no file for
     * this platform, one with no checksum. Somebody looking at the page can decide for themselves,
     * which is more than a greyed-out button offers.
     */
    fun openReleasePage() {
        val url = mutableUpdates.value.available?.pageUrl?.takeIf(String::isNotBlank) ?: RELEASES_PAGE
        runCatching { system.openUrl(url) }
            .onFailure { mutableUpdates.update { state -> state.copy(message = t("Could not open {0}", url)) } }
    }

    /**
     * "Yes": takes the update by whichever route this installation has.
     *
     * A copy that can install itself does. One that cannot -- an unzipped folder, a release with no
     * file for this platform, one that published no checksum -- is sent to the release page instead,
     * which is the whole of what Noctorium can honestly do about those. Either way the offer is done
     * with: somebody who said yes should not be asked again next launch for having said it.
     */
    fun acceptUpdate() {
        val update = mutableUpdates.value.prompt ?: mutableUpdates.value.available ?: return
        if (updateInstaller.channel.canInstallItself && update.file != null && update.sha256 != null) {
            installUpdate()
        } else {
            openReleasePage()
            dismissUpdate()
        }
    }

    /**
     * "Not now": puts the offer away and remembers which version was turned down.
     *
     * Only the interruption goes. The settings card still says a newer Noctorium exists, because
     * somebody who goes to settings to look is asking, and the answer does not change because they
     * once said not now. What does not happen again is a dialog about this version.
     */
    fun dismissUpdate() {
        val declined = mutableUpdates.value.prompt?.version?.toString().orEmpty()
        mutableUpdates.update { it.copy(prompt = null, message = null) }
        if (declined.isNotBlank()) {
            updatePreferences { copy(updates = this.updates.copy(dismissedVersion = declined)) }
        }
    }

    /** What was last turned down, from the live preferences rather than the copy loaded at startup. */
    private fun dismissedUpdateVersion(): String = mutableSettings.value.preferences.updates.dismissedVersion

    fun clearUpdateMessage() = mutableUpdates.update { it.copy(message = null) }

    fun setUpdateCheckOnLaunch(enabled: Boolean) =
        updatePreferences { copy(updates = this.updates.copy(checkOnLaunch = enabled)) }

    /**
     * The saved Noctorium session, including one saved under a name this application used to have.
     *
     * The first rename moved the data folder across, deliberately and carefully, and left the secret
     * store alone. So an account signed in before it went on being stored under the old key while every
     * read asked for the new one, and the listener was quietly signed out: no message, no prompt, their
     * listening simply stopped being counted. It took building Connect, which needs the account, to
     * notice. Every name the key has had is therefore tried, newest first.
     *
     * Adopted on first read rather than migrated at startup, because reading a secret on Windows runs
     * PowerShell and the launch path should not pay for that when there is nothing to move. Once
     * adopted the old name is removed, so this costs one extra read exactly once.
     */
    private fun storedNoctoriumToken(): String? {
        if (!serverKnown()) return null
        // Before the reading: what is kept goes before the listener is on another server, so what is read is this one's.
        val at = accountClient.server
        runCatching { credentials.get(NOCTORIUM_TOKEN) }.getOrNull()?.takeIf(String::isNotBlank)?.let { return it.also { accountClient.belongs(it, at) } }
        for (legacy in LEGACY_NOCTORIUM_TOKENS) {
            val inherited = runCatching { credentials.get(legacy) }
                .getOrNull()?.takeIf(String::isNotBlank) ?: continue
            runCatching {
                credentials.put(NOCTORIUM_TOKEN, inherited)
                credentials.remove(legacy)
            }.onFailure { SettingsLog.event("session_rename_failed", mapOf("error" to it.message)) }
            return inherited
        }
        return null
    }

    // --- Listen Together ---

    /** Makes a room and joins it. What plays here now is the first song in it, where it is. */
    fun startRoom() {
        val now = playback.value.track
        val at = playback.value.positionMs
        stopControlling()
        togetherManager.create()
        // The song already on goes in once the room is there.
        if (now != null) scope.launch {
            val joined = together.first { it.view != null || (!it.busy && it.message != null) }
            if (joined.view?.room?.queue?.isEmpty() == true) addToRoom(now, at = at)
        }
    }

    /** Joins the room [code] names: its code, or its address. */
    fun joinRoom(code: String) {
        stopControlling()
        togetherManager.join(code)
    }

    fun leaveRoom() = togetherManager.leave()

    fun copyRoomLink() {
        val link = together.value.link ?: return
        runCatching { system.copyToClipboard(link) }
        likeMessage(t("Link copied. Send it to your friends."))
    }

    /** Whether everyone in the room has the controls, or the host alone; the host's to say. */
    fun setRoomForEveryone(everyone: Boolean) = togetherManager.send(RoomAction.everyone(everyone))

    /** Starts or ends a party in the room this player hosts: see [TogetherState.partyLink]. */
    fun setRoomParty(on: Boolean) = togetherManager.send(RoomAction.party(on))

    fun dismissTogetherMessage() = togetherManager.say(null)

    private fun inRoom(): Boolean = together.value.inRoom

    /** False, said so, for what a room does not have: shuffle, repeat and clearing belong to a listener's own queue. */
    private fun notInRoom(): Boolean {
        if (inRoom()) togetherManager.say(t("That is for your own queue. Leave the room to use it."))
        return !inRoom()
    }

    /** True, said so, when the host has kept the controls. */
    private fun notTheirs(): Boolean {
        if (together.value.mayControl) return false
        togetherManager.say(t("Only the host has the controls in this room. You can still add songs."))
        return true
    }

    private fun roomDo(action: kotlinx.serialization.json.JsonObject) {
        if (!notTheirs()) togetherManager.send(action)
    }

    private fun roomItem(index: Int, action: (String) -> kotlinx.serialization.json.JsonObject) {
        togetherManager.itemAt(index)?.let { roomDo(action(it)) }
    }

    private fun roomPlayPause() {
        val room = together.value.view?.room ?: return
        when {
            room.song == null -> togetherManager.say(t("Add a song to start."))
            !room.playing -> roomDo(RoomAction.simple("play"))
            // Paused here and not in the room: this listener's own pause, undone.
            playback.value.status == PlaybackStatus.PAUSED -> togetherManager.catchUp()
            playback.value.status == PlaybackStatus.ERROR || playback.value.status == PlaybackStatus.IDLE -> togetherManager.tryAgain()
            together.value.mayControl -> togetherManager.send(RoomAction.simple("pause"))
            // Without the controls, a pause is this listener's alone.
            else -> scope.launch { player.pause() }
        }
    }

    /** Puts [track] in the room's queue, as the song every Noctorium can play that it is. */
    private fun addToRoom(track: Track, next: Boolean = false, now: Boolean = false, at: Long = 0) {
        scope.launch {
            val playable = if (track.provider.isReference) resolveReference(track) ?: return@launch else track
            val song = playable.toRoomSong()
            if (song == null) togetherManager.say(t("A room plays songs from YouTube Music, YouTube and SoundCloud. {0} is from {1}.", playable.title, playable.provider.displayName))
            else {
                togetherManager.send(RoomAction.add(song, next, now))
                if (at > 0) togetherManager.send(RoomAction.seek(at))
            }
        }
    }

    // --- Noctorium Connect ---

    /**
     * Announces this device, once there is an account key to announce under.
     *
     * The device id is made here on first use and then kept forever: it is what a device is recognised
     * as across restarts and across being renamed, so generating a fresh one each launch would make
     * every device look like a new device every time.
     */
    private fun startConnect() {
        val preferences = mutableSettings.value.preferences
        if (!preferences.connect.enabled) {
            connectManager.stop()
            return
        }
        val id = preferences.connect.deviceId.ifBlank {
            java.util.UUID.randomUUID().toString().also { fresh ->
                updatePreferences { copy(connect = this.connect.copy(deviceId = fresh)) }
            }
        }
        connectManager.start(id, preferences.connect.deviceName)
    }

    /** Asks the service for the account's connect key, then starts with it. */
    private fun prepareConnect() {
        scope.launch {
            connectManager.refreshKey()
            startConnect()
        }
    }

    /**
     * Plays on [peer]: the music moves there from wherever it is now -- this device, the device this one is
     * driving, or another device playing by itself -- at the same second, with the whole queue. This device
     * is its remote control from then on. The Connect page's "Play on" for each device.
     */
    fun playOn(peer: ConnectPeer) = moveMusic(from = musicSource(), to = peer)

    /** Plays here: the music comes to this device from wherever it is now. The Connect page's "Play here". */
    fun playHere() {
        val from = musicSource() ?: return
        moveMusic(from = from, to = null)
    }

    /**
     * Moves the music from [from] to [to]; null for either is this device. Any device can move it between any
     * two: a phone can send what the desktop is playing to the laptop.
     */
    fun moveMusic(from: ConnectPeer?, to: ConnectPeer?) {
        if (from == null) {
            val queued = queue.state.value
            to?.let { connectManager.transferTo(it, queued.tracks, queued.currentIndex, playback.value.positionMs) }
            return
        }
        connectManager.move(from, to) { back -> connectHost.takeOver(back.tracks, back.index, back.positionMs) }
    }

    /** Where the music is to be moved from: the device being driven, or here, or another device that has it. */
    private fun musicSource(): ConnectPeer? = when (val place = musicPlace.value) {
        is MusicPlace.Driving -> place.peer
        is MusicPlace.Elsewhere -> place.peer
        MusicPlace.Here, MusicPlace.Nowhere -> connect.value.target
    }

    fun connectPlayPause() = connectManager.control {
        Command(if (connect.value.remote?.playing == true) CommandType.PAUSE else CommandType.PLAY)
    }

    fun connectNext() = connectManager.control { Command(CommandType.NEXT) }
    fun connectPrevious() = connectManager.control { Command(CommandType.PREVIOUS) }

    /** Sent as the seek bar is let go, or as fast as it is dragged: only the latest goes while one is on its way. */
    fun connectSeekTo(positionMs: Long) = connectManager.controlLatest(Command(CommandType.SEEK, positionMs = positionMs))

    /** Likewise for the volume slider. */
    fun connectSetVolume(value: Float) = connectManager.controlLatest(Command(CommandType.VOLUME, volume = value))

    fun connectToggleShuffle() = connectManager.control {
        Command(CommandType.SHUFFLE, enabled = connect.value.remote?.shuffle != true)
    }

    /** Off, all, one, off -- the order the repeat button goes through here -- from what the other device has. */
    fun connectCycleRepeat() = connectManager.control {
        val now = runCatching { RepeatMode.valueOf(connect.value.remote?.repeat ?: "OFF") }.getOrDefault(RepeatMode.OFF)
        Command(
            CommandType.REPEAT,
            repeat = when (now) {
                RepeatMode.OFF -> RepeatMode.ALL
                RepeatMode.ALL -> RepeatMode.ONE
                RepeatMode.ONE -> RepeatMode.OFF
            }.name,
        )
    }

    /** Stops driving the other device, and leaves it playing. */
    fun stopControlling() = connectManager.release()

    /**
     * Takes the music back off the other device and carries on here: its whole queue, from the song it had
     * got to, at the second it had reached.
     */
    fun bringPlaybackBack() {
        scope.launch {
            val back = connectManager.bringItBack() ?: return@launch
            connectHost.takeOver(back.tracks, back.index, back.positionMs)
        }
    }

    fun dismissConnectMessage() = connectManager.dismissMessage()

    /**
     * Looks for one of the listener's devices at an address, as well as by its announcements.
     *
     * For a network that keeps broadcasts from getting from one device to the other, and for testing a phone
     * through adb, which carries nothing but TCP. Only a device on the same account answers.
     */
    fun addConnectAddress(address: String, port: Int) = connectManager.addAddress(address, port)

    /** Whether the music is on another of the listener's devices, with this one as its remote control. */
    private fun drivingAnotherDevice(): Boolean = connect.value.target != null

    /**
     * Music starting here while another device is being driven means it is wanted here now: that device is
     * stopped and let go of, so the same listener is never hearing two things from two rooms.
     *
     * Whatever started it -- a song picked from a list, a radio, a link -- so this watches the player rather
     * than every way of starting it. Taking the music back and being handed it both let go of the other device
     * first, so neither reaches here.
     */
    private fun observePlayingHereWhileDriving() {
        scope.launch {
            playback.map { it.status == PlaybackStatus.PLAYING || it.status == PlaybackStatus.RESOLVING }
                .distinctUntilChanged()
                .collect { started -> if (started && drivingAnotherDevice()) connectManager.playingHereInstead() }
        }
        // And says so to every other device at once when the song changes, starts or stops, so their Connect
        // pages show it within the moment rather than at the next beat.
        scope.launch {
            playback.map { Triple(it.track?.queueKey, it.isPlaying, it.status == PlaybackStatus.PAUSED) }
                .distinctUntilChanged()
                .collect { connectManager.announceNow() }
        }
    }

    fun setConnectEnabled(enabled: Boolean) {
        updatePreferences { copy(connect = this.connect.copy(enabled = enabled)) }
        if (enabled) startConnect() else connectManager.stop()
    }

    /** Renames this device as the listener's other devices see it. Blank goes back to the machine's own name. */
    fun renameThisDevice(name: String) {
        updatePreferences { copy(connect = this.connect.copy(deviceName = name.trim().take(48))) }
        startConnect()
    }

    /**
     * Lands on the position that was handed over, even when the engine was not ready to be told yet.
     *
     * Some engines accept a seek before the file is open and quietly drop it. Carrying on from the same
     * second is the whole promise of a handover, and starting again at 0:00 is the most visible way to
     * break it, so the result is checked once rather than assumed.
     */
    private suspend fun seekAfterHandover(positionMs: Long) {
        player.seekTo(positionMs)
        kotlinx.coroutines.delay(HANDOVER_SEEK_CHECK_MS)
        if (kotlin.math.abs(playback.value.positionMs - positionMs) > HANDOVER_SEEK_TOLERANCE_MS) {
            player.seekTo(positionMs)
        }
    }

    /**
     * The account's full statistics over [range], counted from every device's listens, on this device's clock; null
     * when signed out or the service could not be reached.
     */
    suspend fun accountStats(range: app.noctorium.account.StatsRange): app.noctorium.account.AccountStats? {
        val token = withContext(Dispatchers.IO) { storedNoctoriumToken() } ?: return null
        val tz = java.time.ZoneId.systemDefault().rules.getOffset(java.time.Instant.now()).totalSeconds / 60
        return accountClient.fullStats(token, range, tz)
    }

    /**
     * The year in review from the account's stats: the last twelve months, or the last month when the year has too few
     * plays. Null when signed out, out of reach, or with too few plays either way -- [yearInReviewProblem] says which.
     */
    suspend fun yearInReview(): app.noctorium.account.YearInReview? {
        if (withContext(Dispatchers.IO) { storedNoctoriumToken() } == null) return null
        val year = accountStats(app.noctorium.account.StatsRange.YEAR) ?: return null
        return app.noctorium.account.YearInReview.from(year, t("Your year"))
            ?: accountStats(app.noctorium.account.StatsRange.MONTH)?.let { app.noctorium.account.YearInReview.from(it, t("Your month")) }
    }

    /** Why there is no year in review to show. */
    suspend fun yearInReviewProblem(): String =
        if (withContext(Dispatchers.IO) { storedNoctoriumToken() } == null) t("Sign in to your Noctorium account to see your year: it is made from your stats.")
        else t("Not enough plays yet, or your stats could not be reached. Play some more and look again.")

    fun refreshListeningStats() {
        scope.launch {
            val token = withContext(Dispatchers.IO) { storedNoctoriumToken() }
                ?: return@launch
            accountClient.stats(token)?.let { stats -> mutableAccount.update { it.copy(stats = stats) } }
        }
    }

    /**
     * Notes a finished listen, if enough of it was heard to be one.
     *
     * The rule is the settled scrobbling convention: half a minute, or half the track for anything shorter.
     * Without it, skipping through a playlist would read afterwards as having listened to all of it.
     */
    private fun recordListen(track: Track, positionMs: Long, durationMs: Long) {
        if (mutableAccount.value.user == null) return
        if (!listenCounts(positionMs, durationMs)) return

        unreportedPlays += PlayReport(
            clientId = java.util.UUID.randomUUID().toString(),
            provider = track.provider.name,
            trackId = track.id,
            title = track.title,
            artist = track.artistLine.ifBlank { t("Unknown artist") },
            msPlayed = positionMs.coerceAtLeast(0),
            playedAt = Instant.now(),
        )
        while (unreportedPlays.size > MAX_UNREPORTED_PLAYS) unreportedPlays.poll()
        reportPlays()
    }

    /** Offers everything unreported. Anything the service does not take is put back for the next attempt. */
    private fun reportPlays() {
        scope.launch {
            val token = withContext(Dispatchers.IO) { storedNoctoriumToken() }
            if (token.isNullOrBlank()) return@launch
            val batch = generateSequence { unreportedPlays.poll() }.take(MAX_UNREPORTED_PLAYS).toList()
            if (batch.isEmpty()) return@launch
            if (accountClient.submit(batch, token)) {
                refreshListeningStats()
            } else {
                batch.forEach(unreportedPlays::offer)
            }
        }
    }

    val discordStatus: StateFlow<DiscordPresenceStatus> get() = discordPresence.status


    /**
     * Tells the Noctorium account what is playing, for the Discord status and Telegram bio its servers show with no
     * desktop needed. A few seconds after the song changes or the music stops -- so skipping through a playlist is
     * one message, the last -- and again every few minutes while it plays, which is what keeps Discord's 20-minute
     * session alive and lets it lapse by itself if Noctorium is closed. Only when signed in to an account.
     */
    private fun observeRemotePresence() {
        scope.launch {
            combine(
                playback
                    .map { state -> state.track.takeIf { state.status == PlaybackStatus.PLAYING || state.status == PlaybackStatus.RESOLVING } }
                    .distinctUntilChanged { a, b -> a?.queueKey == b?.queueKey },
                // The room, for friends to join in, said only by somebody who shows them what they play.
                combine(together, mutableAccount) { room, account -> room.code.takeIf { account.user?.friendsActivity == true } }.distinctUntilChanged(),
            ) { track, room -> track to room }
                .collectLatest { (track, room) ->
                    kotlinx.coroutines.delay(NOW_PLAYING_SETTLE_MS)
                    while (true) {
                        if (mutableAccount.value.user != null) {
                            val token = withContext(Dispatchers.IO) { storedNoctoriumToken() }
                            if (!token.isNullOrBlank()) runCatching { accountClient.nowPlaying(token, track?.let(::nowPlayingReport), room) }
                        }
                        if (track == null) break
                        kotlinx.coroutines.delay(NOW_PLAYING_RENEW_MS)
                    }
                }
        }
    }

    private fun nowPlayingReport(track: Track): app.noctorium.account.NowPlayingReport {
        val now = playback.value
        return app.noctorium.account.NowPlayingReport(
            title = track.title,
            artist = track.artistLine,
            album = track.album?.title,
            artworkUrl = track.artworkUrl?.takeIf { it.startsWith("https://") },
            url = track.sourceUrl.takeIf { it.startsWith("https://") },
            provider = track.provider.name,
            durationMs = now.durationMs.takeIf { it > 0 } ?: track.durationMs ?: 0,
            positionMs = if (now.track?.queueKey == track.queueKey) now.positionMs else 0,
        )
    }

    /** Publishes to Discord as playback moves; the manager itself decides what is worth sending. */
    private fun observeDiscordPresence() {
        scope.launch {
            discordPresence.apply(mutableSettings.value.preferences.discord, playback.value, scope)
            playback.collect { current -> discordPresence.publish(current, scope) }
        }
    }

    // --- Stream widgets ---

    /**
     * Every stream widget option goes through here, as Discord's do. The server follows what is saved: it starts when
     * the widgets are switched on, stops when they are switched off, and starts again on the new port or the new
     * choice about the network. Every other option is read by the widgets themselves within a second.
     */
    fun updateStreamWidgets(transform: (StreamWidgetPreferences) -> StreamWidgetPreferences) =
        updatePreferences { copy(streamWidgets = transform(streamWidgets)) }

    fun setStreamWidgetsEnabled(enabled: Boolean) = updateStreamWidgets { it.copy(enabled = enabled) }

    /**
     * Moves the widgets to [port], and says false without saving anything for one no program could listen on: see
     * [StreamWidgetPreferences.PORTS]. Whether the port is free is only known by trying, which [streamWidgets] reports.
     */
    fun setStreamWidgetPort(port: Int): Boolean {
        if (port !in StreamWidgetPreferences.PORTS) return false
        updateStreamWidgets { it.copy(port = port) }
        return true
    }

    fun setStreamWidgetTheme(theme: StreamWidgetTheme) = updateStreamWidgets { it.copy(theme = theme) }

    fun setStreamWidgetCover(shown: Boolean) = updateStreamWidgets { it.copy(showCover = shown) }

    fun setStreamWidgetProgress(shown: Boolean) = updateStreamWidgets { it.copy(showProgress = shown) }

    fun setStreamWidgetServiceLogo(shown: Boolean) = updateStreamWidgets { it.copy(showServiceLogo = shown) }

    fun setStreamWidgetHideWhenPaused(hide: Boolean) = updateStreamWidgets { it.copy(hideWhenPaused = hide) }

    fun setStreamWidgetHideAfterSeconds(seconds: Int) =
        updateStreamWidgets { it.copy(hideAfterSeconds = seconds.coerceIn(StreamWidgetPreferences.HIDE_AFTER_SECONDS)) }

    fun setStreamWidgetAllowNetwork(allowed: Boolean) = updateStreamWidgets { it.copy(allowNetwork = allowed) }

    /** Tries the same port again: for after Settings said another program had it, and that program has let it go. */
    fun retryStreamWidgets() = widgetRetries.update { it + 1 }

    // --- Remote control ---

    fun setRemoteControlEnabled(enabled: Boolean) = updatePreferences { copy(remoteControl = remoteControl.copy(enabled = enabled)) }

    /** Moves the remote control to [port]; false, and nothing saved, for one no program could listen on. */
    fun setRemoteControlPort(port: Int): Boolean {
        if (port !in app.noctorium.remote.RemoteControlPreferences.PORTS) return false
        updatePreferences { copy(remoteControl = remoteControl.copy(port = port)) }
        return true
    }

    /** Tries the same port again, for after another program has let it go. */
    fun retryRemoteControl() = remoteRetries.update { it + 1 }

    /** Starts, stops and restarts the remote control's server as its setting changes, off the main thread. */
    private fun observeRemoteControl() {
        scope.launch(Dispatchers.IO) {
            combine(
                mutableSettings
                    .map { it.preferences.remoteControl.let { remote -> remote.enabled to remote.portInUse } }
                    .distinctUntilChanged(),
                remoteRetries,
            ) { listening, _ -> listening }.collect { (enabled, port) ->
                if (!enabled) {
                    if (mutableRemoteControl.value != app.noctorium.remote.RemoteControlStatus.Off) remoteServer.stop()
                    mutableRemoteControl.value = app.noctorium.remote.RemoteControlStatus.Off
                    return@collect
                }
                mutableRemoteControl.value = app.noctorium.remote.RemoteControlStatus.Starting(port)
                mutableRemoteControl.value = runCatching { remoteServer.start(port) }
                    .getOrElse { app.noctorium.remote.RemoteControlStatus.Failed(port, app.noctorium.remote.RemoteControlServer.failureReason(port, it)) }
            }
        }
    }

    /** The part of the widgets' setting that decides where the server listens, and so when it has to start again. */
    private data class WidgetListening(val enabled: Boolean, val port: Int, val network: Boolean)

    /**
     * Starts, stops and restarts the widgets' server as their setting changes, on a thread of its own: binding a port
     * is a call into the system, and nothing about it is allowed near launch or the window. Switched off -- as it is
     * unless somebody switched it on -- this does nothing but say so. Whatever goes wrong is said in [streamWidgets]
     * and goes no further: a widget that cannot start is never a reason for the player not to.
     */
    private fun observeStreamWidgets() {
        scope.launch(Dispatchers.IO) {
            combine(
                mutableSettings
                    .map { it.preferences.streamWidgets.let { widgets -> WidgetListening(widgets.enabled, widgets.portInUse, widgets.allowNetwork) } }
                    .distinctUntilChanged(),
                widgetRetries,
            ) { listening, _ -> listening }.collect { listening ->
                if (!listening.enabled) {
                    widgetServer.stop()
                    mutableStreamWidgets.value = StreamWidgetStatus.Off
                    return@collect
                }
                mutableStreamWidgets.value = StreamWidgetStatus.Starting(listening.port)
                mutableStreamWidgets.value = runCatching { widgetServer.start(listening.port, listening.network) }
                    .getOrElse { StreamWidgetStatus.Failed(listening.port, StreamWidgetServer.failureReason(listening.port, it)) }
            }
        }
    }

    /** What is playing, for the widgets: what the player shows, with a matched song shown as from where it was picked. */
    private fun widgetPlayback(): WidgetPlayback {
        val now = shownPlayback.value
        val track = now.track
        return WidgetPlayback(
            track = track,
            service = track?.let { referenceOrigins[it.queueKey]?.provider ?: it.provider },
            status = now.status,
            positionMs = now.positionMs,
            durationMs = now.durationMs,
        )
    }

    /** The listener's accent, so the widgets match the player; "Match the artwork" is left to the page, which has the cover. */
    private fun widgetAccent(): WidgetAccent = mutableSettings.value.preferences.let { preferences ->
        WidgetAccent(preferences.resolvedAccent(null), fromArtwork = preferences.accent == AccentPreset.ARTWORK)
    }

    // --- Pasted links ---

    private val mutableLink = MutableStateFlow(LinkState())

    /** What the link pasted last is doing. See [openLink]. */
    val linkState: StateFlow<LinkState> = mutableLink.asStateFlow()

    private var linkJob: Job? = null
    private val shortLinks = ShortLinks()

    /**
     * Plays -- or queues, downloads or saves -- whatever a pasted link points at.
     *
     * [text] is whatever was pasted, link or not: [findMusicLink] finds the link in it, and says no to
     * anything that is not a song or a playlist on one of the three services. A song is played at once, as
     * the track the link names with nothing else known about it yet; the backend fills in the title, the
     * artist and the cover on the way to playing it, exactly as it does for a track whose listing left
     * them out, so there is no second lookup in front of the music. The other actions need those facts
     * first -- a download is named after them -- so they are read before anything else happens.
     *
     * A playlist is read whole and played from the top, which is what somebody who shares a playlist
     * means. Pasting again while one is still opening abandons the first.
     */
    fun openLink(text: String, action: LinkAction = LinkAction.PLAY) {
        val found = findMusicLink(text)
        if (found == null) {
            mutableLink.update { it.copy(status = LinkStatus.FAILED, link = null, tracks = emptyList(), message = NOT_A_MUSIC_LINK) }
            return
        }
        linkJob?.cancel()
        mutableLink.value = LinkState(status = LinkStatus.OPENING, link = found, action = action)
        linkJob = scope.launch {
            try {
                val link = shortLinks.expand(found)
                    ?: throw BackendException(t("That share link does not lead to a song or a playlist."))
                // Where a Spotify playlist's songs were read from its public page, that page's copy: what it is
                // called, and whether it was cut short.
                var publicPage: app.noctorium.spotify.SpotifyPublicList? = null
                val tracks = when {
                    // Read by its own client, which finds the song, the album or the artist behind the address.
                    link.provider == ProviderType.BANDCAMP -> bandcamp.tracksAt(link.url)
                        .ifEmpty { throw BackendException(t("That Bandcamp page has nothing on it that can be played.")) }
                    // Spotify is read by its own client: a playlist or album from its public
                    // page when there is no sign-in to read it through.
                    link.provider == ProviderType.SPOTIFY -> spotifyLinkTracks(link)
                        .also { publicPage = it.publicPage }.tracks
                        .ifEmpty { throw BackendException(t("That Spotify link has nothing in it that can be played.")) }

                    // Read by their own clients, and matched on YouTube Music as they are played.
                    link.provider.isReference -> referenceLinkTracks(link)
                        .ifEmpty { throw BackendException(t("That {0} link has nothing in it that can be played.", link.provider.displayName)) }
                    link.kind == LinkKind.PLAYLIST -> ytDlp.listTracks(link.provider, link.url)
                        .ifEmpty { throw BackendException(t("That playlist has nothing in it that can be played, or it is private.")) }
                    else -> link.placeholderTrack().let { placeholder ->
                        if (action == LinkAction.PLAY) placeholder else ytDlp.enrichMetadata(placeholder)
                    }.let(::listOf)
                }
                // A download or a save of nothing that may be kept is refused here, in words, rather than
                // reported as under way while nothing happens.
                if ((action == LinkAction.DOWNLOAD || action == LinkAction.SAVE) && tracks.none(::canKeep)) {
                    throw BackendException(KEEPING_BANDCAMP)
                }
                when (action) {
                    LinkAction.PLAY -> play(
                        tracks.first(),
                        if (link.kind == LinkKind.PLAYLIST) PlaybackOrigin.PLAYLIST else PlaybackOrigin.SEARCH,
                        tracks,
                    )
                    LinkAction.QUEUE -> tracks.forEach(::addToQueue)
                    LinkAction.DOWNLOAD -> downloadAll(tracks)
                    LinkAction.SAVE -> exportAll(tracks)
                    // The setup's "Bring your music": a playlist of Noctorium's own, under the name the page gives.
                    LinkAction.KEEP -> persistPlaylists(
                        mutableLibrary.value.localPlaylists +
                            LocalPlaylist.create(publicPage?.title?.takeIf(String::isNotBlank) ?: t("From {0}", link.provider.displayName)).copy(tracks = tracks),
                    )
                }
                val cutShort = publicPage?.mayBeLonger == true
                mutableLink.value = LinkState(
                    LinkStatus.DONE,
                    link,
                    action,
                    tracks,
                    listOfNotNull(
                        linkDoneMessage(action, link, tracks.size),
                        t("Spotify's public page shows only a playlist's first 100 songs.").takeIf { cutShort },
                    ).joinToString(" ").ifBlank { null },
                    canKeepInLibrary = publicPage?.let { !it.isAlbum && !spotifyPublic.isFollowed(it.id) } == true,
                )
                // A song played straight from its link is known only by its address until the player has
                // read the page. Once it has, the title, artist and cover it found are kept here too, so the
                // link's screen goes on showing the song after the next one has started.
                if (action == LinkAction.PLAY && link.kind != LinkKind.PLAYLIST) {
                    val key = tracks.first().queueKey
                    withTimeoutOrNull(LINK_DETAILS_WAIT_MS) {
                        playback.first { it.track?.queueKey == key && it.track.artists.isNotEmpty() }
                    }?.track?.let { known ->
                        mutableLink.update { if (it.link == link) it.copy(tracks = listOf(known)) else it }
                    }
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                mutableLink.update {
                    it.copy(status = LinkStatus.FAILED, message = readableFailure(error, t("Could not open that link.")))
                }
            }
        }
    }

    /**
     * What a pasted Spotify link names: a song, or the songs of an album, an artist or a playlist.
     *
     * A playlist or an album opens with nobody signed in, from its public page, and with a sign-in Spotify refuses
     * the same way; see [SpotifyMusicProvider.open]. A song and an artist need a sign-in that works, since neither
     * has a public page to be read from.
     */
    private suspend fun spotifyLinkTracks(link: MusicLink): app.noctorium.spotify.SpotifyOpened {
        val needsSignIn = link.kind == LinkKind.TRACK || link.id.startsWith(SpotifyClient.ARTIST_PREFIX)
        if (!needsSignIn) {
            return try {
                spotify.open(Playlist(link.id, "", ProviderType.SPOTIFY, sourceUrl = link.url))
            } catch (refused: SpotifyUnavailable) {
                throw BackendException(spotifyRefusal(refused.message ?: t("Spotify would not open that link.")))
            }
        }
        val token = spotifyAccessToken() ?: throw BackendException(
            t("Connect Spotify in Settings to open Spotify {0} from their links. Playlists and albums open without it.", if (link.kind == LinkKind.TRACK) "songs" else "artists"),
        )
        return when (link.kind) {
            LinkKind.TRACK -> when (val song = spotifyClient.track(link.id, token)) {
                is SpotifyRead.Ok -> app.noctorium.spotify.SpotifyOpened(listOf(song.value))
                is SpotifyRead.Unauthorized -> throw BackendException(song.detail)
                is SpotifyRead.Failed -> throw BackendException(spotifyRefusal(song.detail))
            }
            else -> try {
                spotify.open(Playlist(link.id, "", ProviderType.SPOTIFY, sourceUrl = link.url))
            } catch (refused: SpotifyUnavailable) {
                throw BackendException(spotifyRefusal(refused.message.orEmpty()))
            }
        }
    }

    /**
     * What a pasted Apple Music, Deezer or Tidal link names: a song, or the songs of an album, an artist or a
     * playlist, read through the service's own provider exactly as the library and search read them.
     */
    private suspend fun referenceLinkTracks(link: MusicLink): List<Track> {
        val provider = providers.firstOrNull { it.type == link.provider }
            ?: throw BackendException(t("{0} is not set up here.", link.provider.displayName))
        return when (link.kind) {
            LinkKind.TRACK -> listOfNotNull(provider.getTrack(link.id))
            else -> provider.getPlaylistTracks(Playlist(link.id, "", link.provider, sourceUrl = link.url))
        }
    }


    /** Back to an empty box, for when the listener clears it. */
    fun clearLink() {
        linkJob?.cancel()
        mutableLink.value = LinkState()
    }

    // --- Keeping music on this machine ---

    val downloadState: StateFlow<DownloadsState> get() = downloads.state

    /** Fetches a track's audio so it can be played with nothing to reach. */
    fun downloadTrack(track: Track) = onPlayable(track, downloads::download)

    /** Downloads every track in a playlist that is not already here. */
    fun downloadAll(tracks: List<Track>) {
        val keepable = tracks.filter(::canKeep)
        tracks.firstOrNull { !canKeep(it) }?.let { libraryNotice(KEEPING_BANDCAMP) }
        val pending = keepable
            .map(::downloadableTrack)
            .filterNot { downloads.state.value.isDownloaded(it) }
        if (pending.isEmpty()) return downloads.refresh()
        pending.forEach { track -> onPlayable(track, downloads::download) }
    }

    /**
     * The track a download or an export really acts on.
     *
     * A Spotify, Apple Music, Deezer or Tidal track has no audio of its own, so what gets kept on the disk is the
     * recording matched to it, filed under that recording's own key. This is how such a row in a playlist can
     * still show whether the song behind it is downloaded — without it, the row would offer to download
     * something already sitting in the folder.
     */
    fun downloadableTrack(track: Track): Track =
        if (track.provider.isReference) referenceMatches[track] ?: track else track

    /**
     * Runs an action against something that has audio, resolving a reference first if need be.
     *
     * Resolving costs a search, so this is asynchronous where the direct case is not. Nothing happens when
     * the song cannot be found, and [resolveReference] has already said why.
     */
    private fun onPlayable(track: Track, act: (Track) -> Unit) {
        if (!canKeep(track)) return libraryNotice(KEEPING_BANDCAMP)
        if (!track.provider.isReference) return act(track)
        referenceMatches[track]?.let { return act(it) }
        scope.launch { resolveReference(track)?.let(act) }
    }

    /**
     * Saves a track out as a file to keep, and reveals it once it is written.
     *
     * Distinct from downloading it: a download is Noctorium's own copy so playback works offline, whereas
     * this is a file for the listener — named as they would name it, in a folder they can open, and in a
     * format anything will play.
     */
    fun exportTrack(track: Track) {
        onPlayable(track) { playable ->
            downloads.export(playable, exportFolder()) { saved -> revealInFileManager(saved) }
        }
    }

    /**
     * Whether a track's audio may be kept, as a download or as a saved file.
     *
     * Not Bandcamp's. What Bandcamp streams to everybody is there to be heard on the way to being bought,
     * and the file is the artist's to sell -- so Noctorium plays it, and points at the purchase instead.
     * A Spotify, Apple
     * Music, Deezer or Tidal song may, because what is kept is never theirs: it is the recording it was matched
     * to on YouTube Music ([downloadableTrack]).
     */
    fun canKeep(track: Track): Boolean = track.provider != ProviderType.BANDCAMP

    fun exportAll(tracks: List<Track>) {
        tracks.firstOrNull { !canKeep(it) }?.let { libraryNotice(KEEPING_BANDCAMP) }
        @Suppress("NAME_SHADOWING") val tracks = tracks.filter(::canKeep)
        val folder = exportFolder()
        // Only the last one reveals the folder, or saving an album would open a window per track.
        tracks.forEachIndexed { index, track ->
            onPlayable(track) { playable ->
                downloads.export(playable, folder) { saved ->
                    if (index == tracks.lastIndex) revealInFileManager(saved)
                }
            }
        }
    }

    /** Whether this machine can make an MP3, which decides what saving actually produces. */
    fun canSaveAsMp3(): Boolean = downloads.canMakeMp3()

    /** Where saved music goes: the chosen folder, or the desktop when none has been chosen. */
    fun exportFolder(): Path? = mutableSettings.value.preferences.exportFolder
        .takeIf(String::isNotBlank)
        ?.let { runCatching { Path.of(it) }.getOrNull() }
        ?: system.defaultExportFolder()

    fun setExportFolder(folder: String) = updatePreferences { copy(exportFolder = folder.trim()) }

    /** Shows the listener the file that was just written, in whatever way this platform shows things. */
    private fun revealInFileManager(file: Path) {
        scope.launch(Dispatchers.IO) { runCatching { system.revealFile(file) } }
    }

    fun cancelDownload(queueKey: String) = downloads.cancel(queueKey)
    fun deleteDownload(queueKey: String) = downloads.delete(queueKey)
    fun deleteAllDownloads() = downloads.deleteEverything()
    fun clearDownloadMessage() = downloads.clearMessage()

    /** Plays what is on the disk, which is the one thing that still works with no connection at all. */
    fun playDownloads(startFrom: Track? = null) {
        val tracks = downloads.state.value.entries.map { it.toTrack() }
        if (tracks.isEmpty()) return
        val first = startFrom ?: tracks.first()
        play(first, origin = PlaybackOrigin.LIBRARY, sourceQueue = tracks)
    }

    /**
     * Shuts everything down, and does nothing if that has already happened.
     *
     * Called twice on the way out: once by the window before the process ends, and once when the interface
     * is disposed. Whichever arrives first should do the work, and the other should be harmless.
     */
    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        // The queue as it is at this moment, rather than as it was at the last pause in writing it.
        if (mutableSettings.value.preferences.keepQueue && queue.state.value.tracks.isNotEmpty()) {
            runCatching { queueStore.save(keptQueue(queue.state.value)) }
        }
        // A playlist changed a moment ago is written now, rather than dropped with the scope's pending writes.
        writePlaylists()
        // And a listen filed a moment ago.
        playHistory.close()
        sleeper.cancel()
        togetherManager.leave()
        player.close()
        connectManager.close()
        discordPresence.close()
        widgetServer.close()
        remoteServer.close()
        downloads.close()
        scope.cancel()
    }

    init {
        // The day and the night turn by themselves, and the seasons with them.
        scope.launch {
            // At once on coming back to the screen, and not at all off it.
            onScreen.collectLatest { seen ->
                while (seen) {
                    turnTheme()
                    delay(30_000)
                }
            }
        }
        // A sound for something gone wrong, once for each message.
        scope.launch {
            mutableUi.map { it.errorMessage }.distinctUntilChanged().filterNotNull().collect { sound(app.noctorium.sound.UiSound.ERROR) }
        }
        // Last of all, so everything they read is there: a kept sign-in can be answered before the lines below the
        // first init have run, and what it starts -- shared playlists, settings, friends -- was then still null.
        restoreNoctoriumAccount()
        observeSettingsForSync()
        // The playlists made with friends, once it is known whose they are.
        scope.launch { mutableAccount.map { it.user?.id }.distinctUntilChanged().collect { refreshSharedPlaylists() } }
        if (refreshAtLaunch) keepReadingLikes()
        // Syncs Noctorium playlists now, and every few minutes after.
        playlistSync.configure(mutableSettings.value.preferences.playlistCloud)
    }

    /** What this computer or phone is called, for the playlists it changed. */
    private fun thisDeviceName(): String = runCatching { java.net.InetAddress.getLocalHost().hostName }.getOrNull()
        ?.takeIf { it.isNotBlank() && it != "localhost" } ?: (System.getProperty("os.name") ?: "Noctorium")
}

/** YouTube Music and YouTube videos share one session, so both map to a single stored slot. */
private fun ProviderType.accountSlot(): ProviderType? = when (this) {
    ProviderType.YOUTUBE_MUSIC, ProviderType.YOUTUBE_VIDEO -> ProviderType.YOUTUBE_MUSIC
    ProviderType.SOUNDCLOUD -> ProviderType.SOUNDCLOUD
    // No cookie session to keep. Bandcamp needs only a fan's name, so a
    // slot here would send it down the cookie paths below -- which fall back to YouTube's session, and
    // disconnecting it would then have signed YouTube out.
    ProviderType.BANDCAMP, ProviderType.SPOTIFY, ProviderType.APPLE_MUSIC, ProviderType.DEEZER,
    ProviderType.TIDAL, ProviderType.LOCAL, ProviderType.RADIO -> null
}

/**
 * YouTube only serves the playlists feed to a signed-in session, while a SoundCloud profile's own sets are
 * public — so a profile name alone is enough there, with or without cookies.
 */
internal fun NoctoriumPreferences.canListLibrary(provider: ProviderType): Boolean = when (provider) {
    ProviderType.YOUTUBE_MUSIC -> youtubeCookies.isConfigured
    ProviderType.SOUNDCLOUD -> soundCloudUsername.isNotBlank()
    // Always possible now that Noctorium brings a Spotify app of its own. Whether anybody has signed in is
    // a separate question, and one the provider answers with silence rather than a request.
    ProviderType.SPOTIFY -> true
    // A fan's collection is public, so the name in their address is all it takes.
    ProviderType.BANDCAMP -> bandcampUsername.isNotBlank()

    // A public profile, as a Bandcamp fan's collection is: its number is all it takes.
    ProviderType.DEEZER -> deezerProfileId.isNotBlank()
    // Signed in: the account's id is kept exactly as long as the sign-in is.
    ProviderType.TIDAL -> tidalUserId.isNotBlank()
    // Signed in, which is kept exactly as long as the sign-in is.
    ProviderType.APPLE_MUSIC -> appleMusicSignedIn
    ProviderType.YOUTUBE_VIDEO, ProviderType.LOCAL, ProviderType.RADIO -> false
}

/**
 * The source a song's lyrics open on.
 *
 * The preferred one when it found lines for this song; otherwise the first that did; otherwise the first
 * that answered at all, since a link to the lyrics on a site is still an answer. A preferred source with
 * nothing for this song is passed over rather than shown empty -- the next song may well be one it has.
 */
internal fun openingLyrics(outcomes: List<LyricsProviderOutcome>, preferred: LyricsProviderId?): LyricsProviderOutcome? =
    outcomes.firstOrNull { it.provider == preferred && it.result?.lines?.isNotEmpty() == true }
        ?: outcomes.firstOrNull { it.result?.lines?.isNotEmpty() == true }
        ?: outcomes.firstOrNull { it.result != null }

private fun NoctoriumPreferences.cookiesFor(slot: ProviderType): CookieSource =
    if (slot == ProviderType.SOUNDCLOUD) soundCloudCookies else youtubeCookies

private fun NoctoriumPreferences.withCookies(slot: ProviderType, source: CookieSource): NoctoriumPreferences =
    if (slot == ProviderType.SOUNDCLOUD) copy(soundCloudCookies = source) else copy(youtubeCookies = source)

/**
 * What to call a provider in a message about its account.
 *
 * Anything with no account of its own reads as YouTube Music, which is where a failure without a slot
 * comes from — but Spotify has an account and is named as itself, or its messages would tell somebody to
 * reconnect the wrong service.
 */
private fun providerLabel(slot: ProviderType): String = when (slot) {
    ProviderType.SOUNDCLOUD -> "SoundCloud"
    ProviderType.SPOTIFY -> "Spotify"
    ProviderType.YOUTUBE_MUSIC, ProviderType.YOUTUBE_VIDEO -> "YouTube Music"
    else -> slot.displayName
}

private fun accountStatusFor(outcome: AccountProbeOutcome): AccountConnectionStatus = when (outcome) {
    AccountProbeOutcome.SIGNED_IN, AccountProbeOutcome.COOKIES_READY -> AccountConnectionStatus.CONNECTED
    AccountProbeOutcome.NOT_SIGNED_IN -> AccountConnectionStatus.WARNING
    AccountProbeOutcome.COOKIES_UNREADABLE, AccountProbeOutcome.BACKEND_MISSING, AccountProbeOutcome.FAILED ->
        AccountConnectionStatus.ERROR
}

/**
 * A signed-out YouTube request fails with "HTTP Error 401: Unauthorized" and a missing Liked Music playlist
 * reads as "The playlist does not exist", so the raw text is kept but prefixed with what to actually do.
 */
internal fun libraryFailureMessage(provider: ProviderType, error: Throwable): String {
    val raw = (error.message ?: t("the request failed")).trim().take(220)
    // Spotify's are written for a reader already, and some say "private" for a playlist that is, which is not a
    // session that was refused.
    if (error is SpotifyUnavailable) return raw
    val label = providerLabel(provider.accountSlot() ?: provider)
    val signedOut = SIGNED_OUT_MARKERS.any { raw.contains(it, ignoreCase = true) }
    return if (signedOut) {
        t("{0} did not accept the saved session. Reconnect it in Settings, then reload. ({1})", label, raw)
    } else raw
}

private val SIGNED_OUT_MARKERS = listOf(
    "401",
    "unauthorized",
    "sign in",
    "login required",
    "requires authentication",
    "the playlist does not exist",
    "incomplete yt initial data",
    "private",
)

private val checkTimeFormat: DateTimeFormatter get() = app.noctorium.language.dateFormat("d MMM HH:mm")

private fun formatCheckTime(epochSeconds: Long): String = runCatching {
    checkTimeFormat.format(Instant.ofEpochSecond(epochSeconds).atZone(ZoneId.systemDefault()))
}.getOrDefault("earlier")

/**
 * Tracks resolved per request while filling in artwork. Small enough that a slice returns in a few seconds, so
 * covers appear in batches down the list instead of all at once at the end.
 */
private const val ARTWORK_SLICE = 10

/** How many artists each service puts in an Artists search. */
private const val ARTISTS_PER_SERVICE = 6

/** How many playlists each service puts in a Playlists search. */
private const val PLAYLISTS_PER_SERVICE = 12

/** How long a Playlists search waits on any one service before going on without it. */
private const val PLAYLIST_SEARCH_WAIT_MS = 12_000L

/** How many of an artist's most played songs head their page, as Popular. */
private const val POPULAR_SONGS = 5

/** How many songs an artist's page found by name is filled with. */
private const val ARTIST_SONGS = 50

/**
 * How long into a track the next one's address is fetched. Long enough for the current track to have
 * buffered with the connection to itself; short enough that a listener who skips after the first chorus
 * still finds the answer waiting.
 */
private const val PREFETCH_AFTER_MS = 4_000L

/** How long after launch the last-played track is looked up, once the screens have had the network first. */
private const val WARM_UP_AFTER_MS = 2_500L

/**
 * How far into a song Previous goes back to its start instead of to the song before. Five seconds: long enough
 * that pressing it twice quickly still steps back through the queue, short enough that a song you meant to hear
 * again does not need the seek bar.
 */
const val PREVIOUS_RESTARTS_AFTER_MS = 5_000L

/** The exception and its cause, since the outer message is often the less useful of the two. */
/** How long a link that is playing is watched for the details the player reads. A slow page is seconds. */
private const val LINK_DETAILS_WAIT_MS = 60_000L

/** How many songs played before Home's rows from the setup's taste step back for what the history says. */
const val TASTE_ROWS_UNTIL = 20

/** The most songs in one of Home's On this day rows. */
private const val ON_THIS_DAY_SONGS = 30

/** The most artists asked after in one look for new releases; the rest are next, an hour later. */
private const val MOST_ARTISTS_ASKED = 30
private const val RELEASES_LOOK_MS = 60L * 60 * 1000
private const val FOLLOWS_KEPT_MS = 10L * 60 * 1000

/** The playlist TikTok links' songs go into. */
const val FROM_TIKTOK = "From TikTok"

internal val NOT_A_MUSIC_LINK: String get() =
    t("That isn't a link to a song or a playlist. Paste one from YouTube Music, YouTube, SoundCloud, Bandcamp, Spotify, Apple Music, Deezer or Tidal.")

/**
 * What to say once a link has been dealt with, or null where the screen already shows it: a song that is
 * playing is on the screen, and needs no sentence as well.
 */
internal fun linkDoneMessage(action: LinkAction, link: MusicLink, count: Int): String? {
    val what = if (link.kind == LinkKind.PLAYLIST) app.noctorium.domain.pluralTracks(count) else t("the song")
    return when (action) {
        LinkAction.PLAY -> if (link.kind == LinkKind.PLAYLIST) t("Playing {0} from {1}.", what, link.provider.displayName) else null
        LinkAction.QUEUE -> t("Added {0} to the queue.", what)
        LinkAction.DOWNLOAD -> t("Downloading {0}. It will play with no connection once it is done.", what)
        LinkAction.SAVE -> t("Saving {0} as a file.", what)
        LinkAction.KEEP -> t("Brought in {0} as a playlist in your library.", what)
    }
}

private fun describeFailure(error: Throwable): String =
    generateSequence(error) { it.cause }
        .take(3)
        .joinToString(" <- ") { it::class.java.simpleName + ": " + (it.message ?: "") }
        .take(200)

/** Credential-store key for the SoundCloud session token that authorises writing likes. */
private const val SOUNDCLOUD_TOKEN = "soundcloud.oauth_token"

/** Credential-store key for what buys the next session token, since the one above lasts an hour. */
private const val SOUNDCLOUD_REFRESH_TOKEN = "soundcloud.oauth_refresh_token"

/** Where somebody is sent when Noctorium cannot fetch the update for them. */
private const val RELEASES_PAGE = "https://github.com/Noctorium/Noctorium-Installer/releases/latest"

/** Credential-store key for the Noctorium account session. The password itself is never kept. */
/** A letter typed after another starts the search again, so a name typed is one search and not ten. */
private const val PEOPLE_TYPING_MS = 300L
private const val PERSON_REFRESH_MS = 15_000L

private const val NOCTORIUM_TOKEN = "noctorium.session_token"

/** Beside the sign-in, and not among the settings: those are synced, exported and imported, and this says who is sent it. */
private const val NOCTORIUM_SERVER = "noctorium.server"
private val SERVER_JSON = Json { ignoreUnknownKeys = true }

/**
 * What the session was called under the application's earlier names, newest first.
 *
 * Kept so that an account signed in before a rename is not thrown away. Nothing writes these any
 * more; whichever is found is read once, moved to the current name, and deleted.
 */
private val LEGACY_NOCTORIUM_TOKENS = listOf("spiceity.session_token", "spicetify.session_token")

/** Long enough for an engine to have opened the file and reported a position of its own. */
private const val HANDOVER_SEEK_CHECK_MS = 900L

/** Allows for the seconds that legitimately pass between asking and checking. */
private const val HANDOVER_SEEK_TOLERANCE_MS = 4_000L

/**
 * Credential-store key for Spotify's refresh token.
 *
 * The only Spotify value that is a secret, and the only one kept encrypted: it can be exchanged for a
 * working access token to somebody's account for as long as they leave it connected.
 */
private const val SPOTIFY_REFRESH_TOKEN = "spotify.refresh_token"

/**
 * Whether enough of a track was heard for it to count as a listen.
 *
 * Half a minute, or half the track for anything shorter than a minute. Without a rule of some kind,
 * skipping through a playlist would afterwards read as having listened to the whole of it — and the
 * figures the account exists to keep would be the first thing to become untrustworthy.
 *
 * A track of unknown length falls back to the fixed threshold alone. Treating an unknown length as zero
 * would make the fraction test pass immediately and count every skip.
 */
internal fun listenCounts(positionMs: Long, durationMs: Long): Boolean =
    positionMs >= PLAY_COUNTS_AFTER_MS ||
        (durationMs > 0 && positionMs >= durationMs * PLAY_COUNTS_AFTER_FRACTION)

/** A listen counts once this much of it has been heard, the convention scrobbling has long settled on. */
private const val PLAY_COUNTS_AFTER_MS = 30_000L

/** Or once half of it has, so a track shorter than the threshold can still be counted. */
private const val PLAY_COUNTS_AFTER_FRACTION = 0.5

/** Enough to cover a long stretch offline, bounded so an unreachable service cannot grow without end. */
private const val MAX_UNREPORTED_PLAYS = 500

/** How long the music must settle on a song before the account is told, so skipping sends only the last. */
private const val NOW_PLAYING_SETTLE_MS = 3_000L
private const val RECENT_SETTLE_MS = 20_000L

/** How often the account hears the same song again while it plays: well inside Discord's 20-minute session. */
private const val NOW_PLAYING_RENEW_MS = 5 * 60_000L

/** A change to a setting is sent once no other follows it for this long; the account is asked for others' every so often. */
private const val SETTINGS_SETTLE_MS = 4_000L
private const val SETTINGS_RENEW_MS = 10 * 60_000L

private const val FRIENDS_EVERY_MS = 60_000L

/** Where Noctorium opens, chosen in Customization. */
private fun StartPage.destination(): Destination = when (this) {
    StartPage.HOME -> Destination.HOME
    StartPage.SEARCH -> Destination.SEARCH
    StartPage.LIBRARY -> Destination.LIBRARY
    StartPage.NOW_PLAYING -> Destination.NOW_PLAYING
}

/** How long a library listing is trusted before opening the screen refetches it. */
private const val LIBRARY_STALE_AFTER_MS = 5 * 60 * 1000L

/** Sign-in state for the Noctorium account, and the listening totals it keeps. */
data class NoctoriumAccountState(
    val user: NoctoriumUser? = null,
    val stats: ListeningStats = ListeningStats(),
    val busy: Boolean = false,
    val message: String? = null,
    /** Signing in from a browser, while it waits: the code to show and the page to open. */
    val deviceSignIn: DeviceSignInWaiting? = null,
    /** A change on the account screen (name, email, password, picture, deleting) while it is sent, and what the service said no with. */
    val profileBusy: Boolean = false,
    val profileError: String? = null,
    /** After the password: the codes two-step verification asks for, while it waits for them. */
    val verification: app.noctorium.account.VerificationChallenge? = null,
) {
    val signedIn: Boolean get() = user != null
}

/** A browser sign-in waiting to be allowed: the code the screen shows, the page it opens, and when it lapses. */
data class DeviceSignInWaiting(val code: String, val url: String, val expiresAtMillis: Long)

/** The two services whose songs are YouTube videos, and so have a YouTube history, artist and account. */
private val YOUTUBE_PROVIDERS = setOf(ProviderType.YOUTUBE_MUSIC, ProviderType.YOUTUBE_VIDEO)

/** How long a song plays before it is filed in YouTube Music history: long enough that a skip is not a listen. */
private const val HISTORY_AFTER_MS = 5_000L

/** The first sign-in check waits for launch to settle; after that, one every few hours is plenty. */
private const val SIGN_IN_CHECK_AFTER_LAUNCH_MS = 15_000L
private const val SIGN_IN_CHECK_EVERY_MS = 3 * 60 * 60_000L

/**
 * How long a like this device made outranks the service's own listing: long enough for SoundCloud's to catch
 * up, which has been seen to take a minute or more, and short enough that a like the service truly lost does
 * not linger past the next look.
 */
private const val RECENT_LIKE_GRACE_MS = 10 * 60 * 1000L

/** Between looks for new likes on the services, and how many of those looks make one that reads the lists whole. */
private const val LIKES_LOOK_MS = 30 * 60_000L
private const val FULL_LIKES_EVERY = 24
private const val LATEST_LIKES = 100
/** How old the last whole reading can be before opening Likes makes another. */
private const val LIKES_STALE_MS = 60 * 60_000L
/** As far as either list is read: YouTube itself keeps no more. */
private const val ALL_LIKES = 5_000
private const val LIKES_SETTLE_MS = 45_000L

/** How many of Spotify's Liked Songs are read for the hearts: the most recent, forty pages' worth. */
private const val SPOTIFY_HEARTS = 2_000

/** How many songs autoplay adds to the queue at a time, when it runs out. */
private const val AUTOPLAY_BATCH = 20

private val YOUTUBE_RADIO: String get() = t("YouTube Music radio")
private val SPOTIFY_CHOOSES: String get() = t("Spotify chooses what comes next")

/** How many of an artist's newest releases autoplay after a Spotify song draws from. */
private const val SPOTIFY_AUTOPLAY_ALBUMS = 3

/** How long a song plays before autoplay's songs are looked for, so the song itself starts first. */
private const val SUGGESTIONS_DELAY_MS = 4_000L

/** A kept position is only picked up again from this far in; before it, the song simply starts. */
private const val RESUME_MIN_MS = 5_000L

/** How often, in playing time, the kept queue's position is written down. */
private const val KEEP_POSITION_STEP_MS = 60_000L

/** How long the queue must stay as it is before it is written, so a burst of changes is one write. */
private const val KEEP_QUEUE_PAUSE_MS = 1_500L
/** How long a search's results are shown again for the same words without asking the services. */
private const val SEARCH_CACHE_MS = 5 * 60 * 1000L
private const val SEARCH_CACHE_SIZE = 30
/** A service that has not answered a search by then is taken as failed, so it cannot keep the spinner turning. */
private const val SEARCH_SERVICE_TIMEOUT_MS = 10_000L

private const val MAX_SLEEP_FADE_SECONDS = 120
private const val SLEEP_FADE_STEP_MS = 250L

/**
 * Credential-store keys for a Tidal app of the listener's own and for Tidal's refresh token. The client id is not a
 * secret, but it is kept beside the secret it belongs with, as Last.fm's own key is.
 */
/** How long a search waits to hear whether YouTube Music has the songs that can only be played from there. */
private const val REFERENCE_CHECK_MS = 5_000L

private const val TIDAL_CLIENT_ID = "tidal.client_id"
private const val TIDAL_CLIENT_SECRET = "tidal.client_secret"
private const val TIDAL_REFRESH_TOKEN = "tidal.refresh_token"

/**
 * Credential-store keys for the listener's Apple Music token, from Apple's sign-in page, and for a developer token of
 * their own. The first is a working key to their library for as long as Apple honours it.
 */
private const val APPLE_MUSIC_USER_TOKEN = "applemusic.user_token"
private const val APPLE_MUSIC_DEVELOPER_TOKEN = "applemusic.developer_token"

/**
 * The country this device is set to, as two capital letters, or null where it is set to none: what Tidal's and Apple
 * Music's catalogues are read in when no account has said otherwise.
 */
internal fun deviceCountry(): String? =
    java.util.Locale.getDefault().country.takeIf { it.length == 2 && it.all(Char::isLetter) }?.uppercase()

/** Where an older Noctorium kept its VK session's cookies, before any namespace. */
private const val VK_COOKIES = "vk.session_cookies"

/** Why a Bandcamp song is not downloaded or saved. See [AppState.canKeep]. */
private val KEEPING_BANDCAMP: String get() =
    t("Bandcamp streams are for listening. To keep a song, buy it on its Bandcamp page and the file is yours.")

/** When a like SoundCloud never answered is looked for in the account's likes: about three minutes in all. */
private val LIKE_CHECK_DELAYS_MS = listOf(4_000L, 10_000L, 30_000L, 60_000L, 90_000L)
