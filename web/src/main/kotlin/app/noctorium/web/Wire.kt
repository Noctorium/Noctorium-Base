package app.noctorium.web
import app.noctorium.bandcamp.BandcampGenre
import app.noctorium.account.Person
import app.noctorium.core.AppState
import app.noctorium.core.LinkState
import app.noctorium.domain.Album
import app.noctorium.domain.Artist
import app.noctorium.domain.Playlist
import app.noctorium.domain.ProviderType
import app.noctorium.domain.Track
import app.noctorium.domain.betaWarning
import app.noctorium.domain.editableOnService
import app.noctorium.domain.isLikedCollection
import app.noctorium.playback.AudioAnalysisKind
import app.noctorium.playback.SleepTimerState
import app.noctorium.playback.VolumeBoost
import app.noctorium.playlists.LocalPlaylist
import app.noctorium.playlists.SmartRules
import app.noctorium.settings.AutoplaySource
import app.noctorium.settings.GlowShape
import app.noctorium.settings.HYBRID_SEARCH_SERVICES
import app.noctorium.settings.HomePlay
import app.noctorium.settings.IconSet
import app.noctorium.settings.ProgressBarStyle
import app.noctorium.settings.QueueColumn
import app.noctorium.settings.ScrobbleServiceState
import app.noctorium.settings.ServiceBadgeStyle
import app.noctorium.settings.AppIconStyle
import app.noctorium.settings.SpotifyDataImportState
import app.noctorium.settings.ThemeGlow
import app.noctorium.settings.ThemePreset
import app.noctorium.settings.ThemeSkin
import app.noctorium.settings.VisualiserStyle
import app.noctorium.settings.Windows98Palette
import app.noctorium.settings.onAccent
import app.noctorium.settings.resolvedAccent
import app.noctorium.settings.themeColours
import app.noctorium.settings.windows98Palette
import app.noctorium.spotify.SpotifyApplication
import app.noctorium.spotify.SPOTIFY_DATA_EXPORT_HOW
import app.noctorium.spotify.SPOTIFY_DATA_EXPORT_LIMITS
import app.noctorium.spotify.SPOTIFY_PUBLIC_PLAYLIST_LIMITS
import app.noctorium.spotify.SpotifyPublicPlaylistState
import app.noctorium.tidal.TidalApplication
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.encodeToJsonElement

/*
 * What the browser is told, shaped for it.
 *
 * Core's own state classes are mostly not serialisable, and would not be the right shape if they were: a
 * browser wants a track's key and its artist line worked out, a playlist's editability decided, a colour as
 * a CSS string. So each part of the state has a small wire type here, and the page receives them as separate
 * parts -- playback alone changes several times a second, and resending the whole library with it would be
 * a lot of bytes for a seek bar.
 */

/**
 * The number of this wire. Raised only when something a front-end already uses changes or goes away, so that an older
 * one would break; something new does not raise it. A front-end's release carries a file named wire-<number>, and
 * Noctorium downloads the newest release that has its own. See WIRE.md.
 */
const val WIRE_VERSION = 1

val wireJson = Json { encodeDefaults = true; explicitNulls = false; ignoreUnknownKeys = true }

/** The setup's taste: artists by name, moods by Base's Mood name. */
@Serializable
data class WTaste(val artists: List<String> = emptyList(), val moods: List<String> = emptyList())

@Serializable
data class WArtist(val id: String, val name: String, val provider: ProviderType)

@Serializable
data class WAlbum(val id: String, val title: String, val artists: List<WArtist> = emptyList(), val provider: ProviderType, val artworkUrl: String? = null)

@Serializable
data class WTrack(
    val key: String,
    val provider: ProviderType,
    val id: String,
    val title: String,
    val artists: List<WArtist>,
    val artistLine: String,
    val album: WAlbum? = null,
    val durationMs: Long? = null,
    val artworkUrl: String? = null,
    val sourceUrl: String,
) {
    fun toTrack(): Track = Track(
        provider = provider,
        id = id,
        title = title,
        artists = artists.map { Artist(it.id, it.name, it.provider) },
        album = album?.let { Album(it.id, it.title, it.artists.map { a -> Artist(a.id, a.name, a.provider) }, it.provider, it.artworkUrl) },
        durationMs = durationMs,
        artworkUrl = artworkUrl,
        sourceUrl = sourceUrl,
    )
}

fun Artist.wire() = WArtist(id, name, provider)
fun Album.wire() = WAlbum(id, title, artists.map { it.wire() }, provider, artworkUrl)
fun Track.wire() = WTrack(queueKey, provider, id, title, artists.map { it.wire() }, artistLine, album?.wire(), durationMs, artworkUrl, sourceUrl)

@Serializable
data class WPlaylist(
    val key: String,
    val id: String,
    val title: String,
    val provider: ProviderType,
    val ownerName: String? = null,
    val artworkUrl: String? = null,
    val trackCount: Int? = null,
    val isPublic: Boolean? = null,
    val editable: Boolean = false,
    val sourceUrl: String? = null,
    val tracks: List<WTrack>? = null,
    /** A service's own liked songs (Liked Music, Liked videos, Liked tracks...), as the app decides it: front-ends never guess. */
    val liked: Boolean = false,
)

fun Playlist.wire(withTracks: Boolean = false) = WPlaylist(
    playlistKey, id, title, provider, ownerName, artworkUrl ?: tracks.firstOrNull()?.artworkUrl,
    trackCount ?: tracks.size.takeIf { it > 0 }, isPublic, editableOnService(), sourceUrl,
    if (withTracks) tracks.map { it.wire() } else null,
    isLikedCollection(),
)

@Serializable
data class WLocalPlaylist(
    val id: String,
    val title: String,
    val tracks: List<WTrack>,
    val artworkUrl: String? = null,
    /** A smart playlist's rules; its tracks are what they chose when it was last opened. */
    val smart: SmartRules? = null,
)

fun LocalPlaylist.wire() = WLocalPlaylist(id, title, tracks.map { it.wire() }, tracks.firstOrNull { it.artworkUrl != null }?.artworkUrl, smart)

@Serializable
data class WPlayback(
    val status: String,
    val track: WTrack? = null,
    val error: String? = null,
    val volume: Float,
    val positionMs: Long,
    val durationMs: Long,
    val muted: Boolean,
    val boost: Boolean,
    val output: String,
    val sleep: WSleep,
    /** A Spotify song the account's own Spotify app is playing: the sound is there, not here or in a tab. */
    val onSpotify: Boolean = false,
    /**
     * The volume booster's level as chosen, 100 (off) to 1000: the level in force wherever [volumeBoostAvailable]
     * says there is a booster, and the one that comes back when the music returns from where there is none.
     * [boost] says whether it is on where the music is now.
     */
    val volumeBoostPercent: Int = VolumeBoost.OFF_PERCENT,
    /** False where the sound is made out of Noctorium's reach -- Spotify playing in Spotify's own app. */
    val volumeBoostAvailable: Boolean = true,
    /** "Opus, stereo, 48 kHz, 128 kbit/s": as much as is known of what is playing. Absent when nothing is. */
    val format: String? = null,
    /** Stop after this song: when it ends nothing more plays, and the queue waits on the next. It clears itself. */
    val stopAfterCurrent: Boolean = false,
    /**
     * What the computer's player can measure for a visualiser now, by AudioAnalysisKind's name: SPECTRUM, LEVELS
     * or NONE. Only the computer's: with the output a browser this is NONE, and the page measures its own audio.
     */
    val analysisKind: String = AudioAnalysisKind.NONE.name,
    val at: Long = System.currentTimeMillis(),
)

@Serializable
data class WSleep(val kind: String = "off", val remainingMs: Long? = null)

/**
 * The queue, and autoplay after it: the songs autoplay has lined up, kept apart from the queue until they play
 * or are kept, where they come from, and what autoplay is doing when there are none -- one of AutoplayState's
 * names, in lower case, so the page says the same as the terminal's Queue page.
 */
@Serializable
data class WQueue(
    val tracks: List<WTrack>,
    val currentIndex: Int,
    val shuffle: Boolean,
    val repeat: String,
    val origin: String? = null,
    val suggestions: List<WTrack> = emptyList(),
    val suggestionsFrom: String? = null,
    /** Spotify, playing on Spotify itself, chooses what comes next; next asks it to move on. */
    val continuesElsewhere: Boolean = false,
    /** Whether next would go anywhere: on in the queue, round again, autoplay's first, or Spotify's choice. */
    val hasNext: Boolean = false,
    val autoplay: String = "off",
    /** The radio the queue is ("Chill radio"), when it is one; its songs can be thumbed down. */
    val radio: String? = null,
    /** The whole queue's length, every song whose length is known: the "1:03:41" of a status bar's "2:31 / 1:03:41". */
    val durationMs: Long = 0,
    /** The lengths of the songs before the current one, for the page to add its own position to as the song moves. */
    val elapsedBeforeMs: Long = 0,
)

/** One of a setting's choices, with what it means. */
@Serializable
data class WChoice(val name: String, val title: String, val description: String? = null)

@Serializable
data class WSection(val id: String, val title: String, val subtitle: String? = null, val provider: ProviderType, val tracks: List<WTrack>, val playlists: List<WPlaylist>)

@Serializable
data class WHome(val sections: List<WSection>, val loading: Boolean, val recent: List<WTrack>, val pinned: List<WTrack>, val error: String? = null, val filter: String)

@Serializable
data class WSearch(
    val query: String,
    val mode: String,
    val loading: Boolean,
    val tracks: List<WTrack>,
    val playlists: List<WPlaylist>,
    val albums: List<WAlbum>,
    val artists: List<WArtist>,
    /** The bang in what was typed, as typed -- "!sc" -- which sends it to one service whatever [mode] says. Absent for none. */
    val searchBang: String? = null,
    /** Where the results shown are from, by SearchMode's name: the bang's service, or [mode] without one. */
    val activeSearchMode: String = mode,
    /** What the search looks for, by SearchKind's name: MUSIC, RADIO, ARTISTS or PLAYLISTS. */
    val kind: String = "MUSIC",
    /** The radio stations found, each played as a song is; only while [kind] is RADIO. */
    val stations: List<WTrack> = emptyList(),
)

/** A row of an artist's page: Albums, Singles & EPs, Playlists, as the service has them. */
@Serializable
data class WArtistRow(val title: String, val playlists: List<WPlaylist>)

/** What an artist's page shows besides their songs: their pictures, their line, followers and rows of albums. */
@Serializable
data class WArtistPage(
    val name: String,
    val provider: ProviderType,
    val picture: String? = null,
    val banner: String? = null,
    val about: String? = null,
    /** "7.22M followers". */
    val followers: String? = null,
    val pageUrl: String? = null,
    /** How many of the open page's first songs are their most played. */
    val popular: Int = 0,
    val rows: List<WArtistRow> = emptyList(),
)

@Serializable
data class WLibrary(
    val playlists: List<WPlaylist>,
    val local: List<WLocalPlaylist>,
    val loading: Boolean,
    val loaded: Boolean,
    val error: String? = null,
    val needsSoundCloudUsername: Boolean,
    val open: WPlaylist? = null,
    val openLocal: WLocalPlaylist? = null,
    val openLoading: Boolean,
    val openError: String? = null,
    val enriching: Boolean,
    /** The artist whose page is open, for the page to show as theirs. */
    val artist: WArtistPage? = null,
    /** The pinned playlists' keys, `local:<id>` for Noctorium's own and [WPlaylist.key] for a service's. */
    val pinned: List<String> = emptyList(),
)

@Serializable
data class WChannel(val pageId: String, val name: String, val authUser: Int, val photoUrl: String? = null, val handle: String? = null, val selected: Boolean)

@Serializable
data class WLikes(
    val keys: List<String>,
    val busy: List<String>,
    val soundCloudReady: Boolean,
    val youTubeReady: Boolean,
    val channels: List<WChannel>,
    val spotifyReady: Boolean = false,
)

@Serializable
data class WLine(val text: String, val startMs: Long? = null, val words: List<Long>? = null)

@Serializable
data class WLyricsSource(
    val provider: String,
    val name: String,
    val status: String,
    val synced: Boolean = false,
    val lines: List<WLine> = emptyList(),
    val sourceUrl: String? = null,
    val attribution: String? = null,
    val message: String? = null,
    val detail: String? = null,
)

@Serializable
data class WLyrics(val trackKey: String? = null, val loading: Boolean, val sources: List<WLyricsSource>, val selected: String? = null, val error: String? = null)

@Serializable
data class WAccount(val status: String, val detail: String? = null, val hint: String? = null)

/**
 * A scrobbler: Last.fm, Libre.fm or ListenBrainz. While Last.fm or Libre.fm waits for Noctorium to be allowed,
 * [approvalUrl] is the page to allow it on, for the page to open or copy in the listener's own browser.
 */
@Serializable
data class WService(val status: String, val username: String? = null, val message: String? = null, val approvalUrl: String? = null)

private fun ScrobbleServiceState.wire() = WService(status.name.lowercase(), username, message, approvalUrl)

@Serializable
data class WGenre(val name: String, val title: String)

/**
 * Bandcamp, which is a name rather than a sign-in: the fan whose collection the library shows, how the last
 * look for them went, and the genres Home has a row for.
 */
@Serializable
data class WBandcamp(
    /** The name in bandcamp.com/<name>; blank for none. */
    val username: String,
    /** What the fan calls themselves, once Bandcamp has confirmed the name since Noctorium started. */
    val fanName: String,
    val checking: Boolean,
    val message: String? = null,
    /** The genres Home has a row for, by name, in their order. */
    val genres: List<String>,
    /** Every genre there could be a row for. */
    val allGenres: List<WGenre>,
    /** The name Noctorium on this computer shows, to be offered here too; null when it shows none. */
    val desktop: String? = null,
)

@Serializable
data class WSpotifyDevice(val id: String, val name: String, val type: String, val active: Boolean, val restricted: Boolean, val volume: Int? = null)

/**
 * Spotify's two sign-ins and what the Premium one allows: whether its songs play in the account's own Spotify
 * app, and on which of the places that app is open.
 */
@Serializable
data class WSpotify(
    val connected: Boolean,
    val connecting: Boolean,
    val account: String,
    val message: String? = null,
    /** The Premium sign-in: Spotify songs can be played on Spotify itself. */
    val canPlay: Boolean,
    val playsOnSpotify: Boolean,
    /** Where the account's Spotify is open, as last asked; empty until asked. */
    val devices: List<WSpotifyDevice>,
    /** The device chosen, by Spotify's id; blank for whichever Spotify has active. */
    val device: String,
    /**
     * The public playlists the library follows without a sign-in, in the order they were added, each as it was last
     * read; and, while one is being read before it is added, [addingPublicPlaylist]. [publicMessage] is what the last
     * addition or removal said, apart from [message], which is the sign-in's.
     */
    val publicPlaylists: List<WSpotifyPublicPlaylist> = emptyList(),
    val addingPublicPlaylist: Boolean = false,
    val publicMessage: String? = null,
    /** The import of Spotify's data download, while it runs and once it has. */
    val dataImport: WSpotifyImport = WSpotifyImport(),
    /**
     * Core's own words, which every player shows as they are: what following public playlists can and cannot do,
     * over the box that takes their links; how to get Spotify's data download; and what its import leaves out.
     */
    val publicLimits: String = SPOTIFY_PUBLIC_PLAYLIST_LIMITS,
    val dataExportHow: String = SPOTIFY_DATA_EXPORT_HOW,
    val dataExportLimits: String = SPOTIFY_DATA_EXPORT_LIMITS,
    /** The largest file the import's upload takes, in bytes, so the page can say so before sending a larger one. */
    val importLimitBytes: Long = WebCommands.SPOTIFY_IMPORT_MOST_BYTES,
    /** The client id signing in goes through; blank until the listener gives one of their own. */
    val app: String = "",
)

/**
 * One public Spotify playlist the library follows without a sign-in, as Settings lists it: [title] is blank until it
 * has been read once, and [lastError] says why the last read did not work, when it did not -- the copy before it is
 * still the one in the library. [mayBeLonger] is a page that showed its most, the first hundred songs.
 */
@Serializable
data class WSpotifyPublicPlaylist(
    val id: String,
    val title: String,
    val owner: String,
    val songCount: Int? = null,
    val mayBeLonger: Boolean = false,
    val lastError: String? = null,
    val artworkUrl: String? = null,
    /** Its address on Spotify. */
    val url: String,
)

fun SpotifyPublicPlaylistState.wire() = WSpotifyPublicPlaylist(id, title, owner, songCount, mayBeLonger, lastError, artworkUrl, url)

/** What the last import of Spotify's data download made: how many playlists and songs, and the words for it all. */
@Serializable
data class WSpotifyImportSummary(
    val playlists: Int,
    val songs: Int,
    val likedSongs: Int,
    val replaced: Int,
    val emptyPlaylists: Int,
    val savedAlbums: Int,
    val message: String,
)

/**
 * The import of Spotify's data download: whether one is under way and how far it has got, and what came of the last
 * one -- [message], which says it did not happen when [failed], and the last that worked in [summary].
 */
@Serializable
data class WSpotifyImport(
    val importing: Boolean = false,
    val progress: String? = null,
    val message: String? = null,
    val failed: Boolean = false,
    val summary: WSpotifyImportSummary? = null,
)

fun SpotifyDataImportState.wire() = WSpotifyImport(
    importing, progress, message, failed,
    summary?.let { WSpotifyImportSummary(it.playlists, it.songs, it.likedSongs, it.replaced, it.emptyPlaylists, it.savedAlbums, it.message) },
)

/**
 * The link pasted last, and what came of it, by LinkStatus's name in lower case: [canKeepInLibrary] while it is a
 * public Spotify playlist, read from its public page, that the library does not follow yet. The page then offers
 * Keep in library, which is spotifyPublicAdd with [url], and this goes back to false once it is kept.
 */
@Serializable
data class WLink(
    val status: String,
    val url: String? = null,
    val provider: ProviderType? = null,
    /** LinkKind's name in lower case: track, playlist, or short for a share link not followed yet. */
    val kind: String? = null,
    val message: String? = null,
    val trackCount: Int = 0,
    val canKeepInLibrary: Boolean = false,
)

/**
 * A TikTok link pasted into Search: idle, working (with [text] saying on what), naming (a sound nobody knew, kept,
 * waiting for a name -- [caption] is what its poster wrote), done ([track] is in "From TikTok") or failed.
 */
@Serializable
data class WTikTok(val at: String, val text: String? = null, val caption: String? = null, val track: WTrack? = null)

fun app.noctorium.social.TikTokFinding.wire(): WTikTok = when (this) {
    app.noctorium.social.TikTokFinding.Idle -> WTikTok("idle")
    is app.noctorium.social.TikTokFinding.Working -> WTikTok("working", doing)
    is app.noctorium.social.TikTokFinding.Naming -> WTikTok("naming", caption = sound.caption)
    is app.noctorium.social.TikTokFinding.Done -> WTikTok("done", message, track = track.wire())
    is app.noctorium.social.TikTokFinding.Failed -> WTikTok("failed", message)
}

fun LinkState.wire() = WLink(status.name.lowercase(), link?.url, link?.provider, link?.kind?.name?.lowercase(), message, tracks.size, canKeepInLibrary)


/**
 * Apple Music, signed in with the token Apple's web player keeps in its media-user-token cookie: pasted here, since
 * a browser page cannot reach another site's cookies any more than a terminal can show Apple's sign-in.
 */
@Serializable
data class WAppleMusic(
    val connected: Boolean,
    val checking: Boolean,
    /** The storefront the catalogue is read in, "us" or "gb": the account's once signed in, the computer's before. */
    val storefront: String,
    /** A MusicKit developer token of the listener's own is in use, rather than the one Apple's web player is served. */
    val ownDeveloperToken: Boolean,
    val message: String? = null,
    /** Where the cookie is, and what signing in adds: the terminal player says the same. */
    val how: List<String>,
)

/** Deezer: a public profile rather than a sign-in, whose playlists, loved tracks and albums the library shows. */
@Serializable
data class WDeezer(
    /** The profile's number, deezer.com/profile/<number>; blank for none. */
    val profileId: String,
    /** Whether a profile is kept, which Deezer confirmed when it was given. */
    val found: Boolean,
    /** The profile's own name, as Deezer gave it. */
    val name: String,
    val checking: Boolean,
    val message: String? = null,
)

/**
 * Tidal: its own sign-in page, through a Tidal app of the listener's own until Noctorium has one, which answers to
 * [redirectUri] on the computer running Noctorium -- so the browser that signs in has to be on that computer.
 */
@Serializable
data class WTidal(
    /** A Tidal app is in force, so signing in is possible. */
    val configured: Boolean,
    /** It is the listener's own, from developer.tidal.com. */
    val ownApp: Boolean,
    /** Tidal's catalogue can be read: somebody is signed in, or the app's secret is known. */
    val readsCatalogue: Boolean,
    val connected: Boolean,
    val connecting: Boolean,
    val account: String,
    /** The address to register among the app's redirect URIs, exactly as written. */
    val redirectUri: String,
    /** Where a Tidal app is registered. */
    val developerPortal: String,
    val message: String? = null,
)

@Serializable
data class WTheme(
    val name: String,
    val title: String,
    val family: String,
    val background: String,
    val panel: String,
    val card: String,
    val text: String,
    val subtext: String,
    val accent: String,
    val light: Boolean,
    /**
     * How the theme is drawn beyond its colours, by ThemeSkin's name: STANDARD for nearly all, WINDOWS_98 and
     * WINDOWS_XP for the ones that draw their bevels, title bars and taskbars, which the page draws from the
     * same system colours as every other Noctorium.
     */
    val skin: String = ThemeSkin.STANDARD.name,
    /**
     * With the 98 skin, the scheme it is drawn in: 98's own grey for Windows 98, Noctorium's night for Noctorium 98.
     * Absent for every other skin.
     */
    val windows98: WWindows98? = null,
    /**
     * The colour of writing on [accent], as core's onAccent has it: near-black on the Glow themes' white, white on
     * a deep accent. The page's --on-accent, the same colour every Noctorium writes there.
     */
    val onAccent: String? = null,
    /** The light the Glow themes lay across their page, under everything on it; absent for every other theme. */
    val glow: WGlow? = null,
)

/**
 * Core's ThemeGlow, as the page draws it: [colour] laid over the page in each of [shapes], one gradient each, at
 * [strength] times the shape's own where it is brightest and fading through core's falloff to nothing. In the theme
 * in force, [colour] is the light for the song playing -- the cover's, for Afterglow -- and in the list of themes
 * each one's own, which is what it falls back to.
 */
@Serializable
data class WGlow(
    val colour: String,
    val followsArtwork: Boolean,
    /** GlowPlacement's name: ARTWORK or TOP. The shapes are what is drawn; the name is for saying so. */
    val placement: String,
    val strength: Float,
    val shapes: List<WGlowShape>,
)

/**
 * One of a glow's gradients. A "pool" is a circle centred [x] and [y] of the page's width and height from its top
 * left, reaching [radius] of its longer side; a "band" runs across the whole width from the top to [depth] of the
 * way down.
 */
@Serializable
data class WGlowShape(
    val kind: String,
    val strength: Float,
    val x: Float? = null,
    val y: Float? = null,
    val radius: Float? = null,
    val depth: Float? = null,
)

/** A [Windows98Palette]: the colours of every bevel, title bar, list and desktop the 98 skin draws, as "#rrggbb". */
@Serializable
data class WWindows98(
    val face: String,
    val highlight: String,
    val light: String,
    val shadow: String,
    val darkShadow: String,
    val window: String,
    val text: String,
    val greyText: String,
    val selection: String,
    val selectionText: String,
    val title: String,
    val titleEnd: String,
    val inactiveTitle: String,
    val inactiveTitleEnd: String,
    val titleText: String,
    val tooltip: String,
    val desktop: String,
    /** A dark face, on which whatever 98 took to be pale has to be turned round. */
    val dark: Boolean,
)

/** The volume's look, day and night, the listener's own themes and looks, the buttons and the lyrics: the web's "more". */
@Serializable
data class WMore(
    val volume: app.noctorium.settings.VolumeLook,
    val likeIcon: String,
    val buttonShape: String,
    val buttonOrder: List<String>,
    val lyrics: app.noctorium.settings.LyricsLook,
    val dayAndNight: app.noctorium.settings.DayAndNight,
    /** Each with its code, and its colours to show it by. */
    val savedThemes: List<WSavedTheme>,
    /** Every look by name: those that come with Noctorium, then the listener's. */
    val looks: List<WLook>,
    val canUndoLook: Boolean,
) {
    companion object {
        fun of(p: app.noctorium.settings.NoctoriumPreferences): WMore {
            fun hex(argb: Long) = "#%06X".format(argb and 0xFFFFFF)
            return WMore(
                volume = p.volumeLook,
                likeIcon = p.likeIcon.name,
                buttonShape = p.buttonShape.name,
                buttonOrder = p.playerButtonOrder.map { it.name },
                lyrics = p.lyrics,
                dayAndNight = p.dayAndNight,
                savedThemes = p.savedThemes.map { WSavedTheme(it.name, app.noctorium.settings.ThemeCode.write(it), hex(it.colours.background), hex(it.colours.text), hex(it.colours.accent)) },
                looks = (app.noctorium.settings.WholeLook.BUILT_IN.map { it to false } + p.savedLooks.map { it to true }).map { (look, own) ->
                    val c = look.theme?.colours ?: look.customTheme
                    WLook(look.name, own, c?.let { hex(it.background) }, c?.let { hex(it.text) }, c?.let { hex(it.accent) }, if (own) app.noctorium.settings.WholeLook.write(look) else null)
                },
                canUndoLook = p.lookBefore != null,
            )
        }
    }
}

@Serializable
data class WSavedTheme(val name: String, val code: String, val background: String, val text: String, val accent: String)

/** A whole look by name, its theme's colours to show it by, and for one of the listener's own the file it is exported as. */
@Serializable
data class WLook(val name: String, val own: Boolean, val background: String? = null, val text: String? = null, val accent: String? = null, val file: String? = null)

@Serializable
data class WSettings(
    val theme: String,
    val themes: List<WTheme>,
    val colours: WTheme,
    val accent: String,
    val accents: List<String>,
    val progressBarStyle: String,
    /** Every seek bar there is, by name, with what each is called and looks like, so the page lists them all. */
    val progressBarStyles: List<WChoice> = emptyList(),
    /** Whether a taskbar shows the clock in its tray: the Taskbar layout's, and the Windows themes'. */
    val taskbarClock: Boolean = true,
    val timeDisplay: String,
    val skipNonMusic: Boolean,
    val noctoriumEngine: Boolean = false,
    val noctoriumPlayer: Boolean = false,
    val songCache: Boolean = true,
    val songCacheMb: Long = 1024,
    val youtubeHistory: Boolean,
    /** A music link pasted into the search box plays at once, with no Enter. */
    val playLinksFromSearch: Boolean = false,
    val lyricsProvider: String? = null,
    val discord: Boolean,
    val animations: Boolean,
    val exportFolder: String? = null,
    val youtube: WAccount,
    val soundcloud: WAccount,
    val youtubeChannel: String,
    /** Where Settings is: "home", a gear beside the picture on Home, or "toolbar", among the pages. */
    val settingsButton: String = "home",
    val soundCloudUsername: String,
    val spotifyConnected: Boolean,
    val spotifyConnecting: Boolean,
    val spotifyAccount: String,
    val spotify: WSpotify,
    val bandcamp: WBandcamp,

    val appleMusic: WAppleMusic,
    val deezer: WDeezer,
    val tidal: WTidal,
    /**
     * What goes above the sign-in or setup of each service in beta, by ProviderType's name -- core's one warning, for
     * Spotify, Bandcamp, Apple Music, Deezer and Tidal -- and nothing for YouTube Music, YouTube or SoundCloud.
     */
    val betaWarnings: Map<String, String> = emptyMap(),
    /** How fast it plays, 1 being as recorded, from 0.5 to 2. */
    val playbackSpeed: Float,
    /** The queue running out carries on with songs like the last. */
    val autoplay: Boolean,
    /** Where autoplay's songs come from, by name, and the choices; and whether it leaves out ones played lately. */
    val autoplayFrom: String,
    val autoplaySources: List<WChoice>,
    val avoidRecent: Boolean,
    /** The queue is kept when the player closes and put back when it starts. */
    val keepQueue: Boolean,
    /** The services a Hybrid search asks, by name, and every one it could. */
    val hybridSearch: List<String>,
    val hybridServices: List<String>,
    /** Seconds a sleep timer fades out over; zero for none. */
    val sleepFade: Int,
    /** Seconds one song fades into the next; zero for none. */
    val crossfade: Int = 0,
    /** How much of a radio is the listener's own songs, out of a hundred. */
    val radioMix: Int = 0,
    val voiceDown: Int = 0,
    /** The visualiser, by VisualiserStyle's name -- Bars, Level meter or Off -- and the choices. Shared with the terminal. */
    val visualiser: String = VisualiserStyle.BARS.name,
    val visualiserStyles: List<WChoice> = emptyList(),
    /** The queue table's columns by QueueColumn's name, in order, Title always among them; and every column, its heading as the description. */
    val queueColumns: List<String> = emptyList(),
    val allQueueColumns: List<WChoice> = emptyList(),
    /** The status bar along the foot of the Playlist layout. */
    val statusBar: Boolean = true,
    /** The icons, by IconSet's name, and the choices. STANDARD is the page's own icons, as they have always been. */
    val iconSet: String = IconSet.STANDARD.name,
    val iconSets: List<WChoice> = emptyList(),
    /** What a song played from Home plays after it, by HomePlay's name, and the choices. */
    val homePlay: String = HomePlay.AUTOPLAY.name,
    val homePlays: List<WChoice> = emptyList(),
    /** How Home is laid out, by HomeLayout's name, and the choices: one so far. */
    val homeLayout: String = app.noctorium.settings.HomeLayout.CLASSIC.name,
    val homeLayouts: List<WChoice> = emptyList(),
    /** What came with 0.50. Missing from a Noctorium before it. */
    val more: WMore? = null,
    /** Whether the first-time setup is finished or skipped; the page shows it until then. */
    val setupDone: Boolean = true,
    /** The setup's taste, weekly discovery, and the sound preset the settings match, if any. From 0.54 on. */
    val taste: WTaste = WTaste(),
    val discoverWeekly: Boolean = false,
    val soundPreset: String? = null,
    /**
     * The services' badges, by ServiceBadgeStyle's name -- MARKS, each service's own, or LETTERS, as they were -- and
     * the choices. The page draws them; the terminal has only letters, and keeps them.
     */
    val serviceBadgeStyle: String = ServiceBadgeStyle.MARKS.name,
    val serviceBadgeStyles: List<WChoice> = emptyList(),
    /** Noctorium's own icon, by AppIconStyle's name -- NEW or CLASSIC -- and the choices; the page and the shells show it. */
    val appIconStyle: String = AppIconStyle.NEW.name,
    val appIconStyles: List<WChoice> = emptyList(),
    val lastfm: WService,
    /** Libre.fm, signed in to as Last.fm is. */
    val librefm: WService,
    val listenbrainz: WService,
    val scrobbles: Int,
    val connectEnabled: Boolean,
    val desktopYouTube: Boolean,
    val desktopSoundCloud: Boolean,
    val message: String? = null,
    val version: String = "",
    /** Served by the desktop app to a front-end: see WebHost.desktopApp. */
    val desktopApp: Boolean = false,
    /** The desktop app's player bar, by PlayerBarStyle's name: the front-ends draw the bar the app draws. */
    val playerBarStyle: String = "INLINE",
    /** How the desktop app is set out, so a front-end can be set out the same. */
    val desktop: WDesktop = WDesktop(),
)

/**
 * The desktop app's own layout: its typeface and sizes, its player bar's place and buttons, its now playing screen.
 * [fontFile] and [fontBoldFile] are to be had from `/api/font/`; both absent means the system's own typeface.
 */
@Serializable
data class WDesktop(
    val font: String = "DEFAULT",
    val fontFile: String? = null,
    val fontBoldFile: String? = null,
    /** What the typeface is drawn at against the others, and the listener's own text size: multiply by both. */
    val fontScale: Float = 1f,
    val textSize: String = "DEFAULT",
    val textScale: Float = 1f,
    val corners: String = "SOFT",
    val cornerScale: Float = 1f,
    val barPosition: String = "BOTTOM",
    val hiddenButtons: List<String> = emptyList(),
    val shownButtons: List<String> = emptyList(),
    val nowPlayingLayout: String = "SIDE_BY_SIDE",
    val sidebarPlaylists: Boolean = false,
    val hiddenPages: List<String> = emptyList(),
    val playerBars: List<WChoice> = emptyList(),
    val fonts: List<WChoice> = emptyList(),
    val textSizes: List<WChoice> = emptyList(),
    val cornerStyles: List<WChoice> = emptyList(),
    val nowPlayingLayouts: List<WChoice> = emptyList(),
    val buttons: List<WChoice> = emptyList(),
) {
    companion object {
        fun of(p: app.noctorium.settings.NoctoriumPreferences): WDesktop = WDesktop(
            font = p.font.name,
            fontFile = p.font.regularFile?.substringAfterLast('/'),
            fontBoldFile = p.font.boldFile?.substringAfterLast('/'),
            fontScale = p.font.scale,
            textSize = p.textSize.name,
            textScale = p.textSize.scale,
            corners = p.cornerStyle.name,
            cornerScale = p.cornerStyle.scale,
            barPosition = p.playerBarPosition.name,
            hiddenButtons = p.desktop.hiddenPlayerButtons.map { it.name },
            shownButtons = p.desktop.shownPlayerButtons.map { it.name },
            nowPlayingLayout = p.desktop.nowPlaying.layout.name,
            sidebarPlaylists = p.desktop.sidebarPlaylists,
            hiddenPages = p.desktop.hiddenDestinations.map { it.name },
            playerBars = app.noctorium.settings.PlayerBarStyle.entries.map { WChoice(it.name, it.displayName, it.description) },
            fonts = app.noctorium.settings.FontChoice.entries.map { WChoice(it.name, it.displayName, it.description) },
            textSizes = app.noctorium.settings.TextSize.entries.map { WChoice(it.name, it.displayName) },
            cornerStyles = app.noctorium.settings.CornerStyle.entries.map { WChoice(it.name, it.displayName) },
            nowPlayingLayouts = app.noctorium.settings.NowPlayingLayout.entries.map { WChoice(it.name, it.displayName, it.description) },
            buttons = app.noctorium.settings.PlayerButton.entries.map { WChoice(it.name, it.displayName) },
        )
    }
}

@Serializable
data class WDownload(val track: WTrack, val bytes: Long, val at: Long)

@Serializable
data class WJob(val track: WTrack, val stage: String, val progress: Float, val detail: String? = null)

@Serializable
data class WDownloads(val entries: List<WDownload>, val active: List<WJob>, val message: String? = null, val canSaveAsMp3: Boolean)

@Serializable
data class WPeer(val id: String, val name: String, val kind: String)

@Serializable
data class WConnect(
    val available: Boolean,
    val enabled: Boolean,
    val thisDevice: String,
    val devices: List<WPeer>,
    val target: WPeer? = null,
    val controlledBy: String? = null,
    val busy: Boolean,
)

@Serializable
data class WMember(val id: Long, val name: String, val avatar: String? = null, val host: Boolean)

@Serializable
data class WTogether(
    val says: String,
    val code: String? = null,
    val link: String? = null,
    val members: List<WMember> = emptyList(),
    val isHost: Boolean = false,
    val mayControl: Boolean = false,
    val everyone: Boolean = true,
    val busy: Boolean = false,
    val message: String? = null,
    /** A party, and the page friends add songs from: what the page's QR code says. */
    val party: Boolean = false,
    val partyLink: String? = null,
)

@Serializable
data class WSignIn(val state: String, val code: String? = null, val message: String? = null)

@Serializable
data class WNoctorium(val signedIn: Boolean, val name: String? = null, val email: String? = null, val streams: Long = 0, val hours: Double = 0.0, val message: String? = null, val deviceCode: String? = null, val deviceUrl: String? = null, val verifyWith: List<String>? = null, val verifyStrict: Boolean = false, val verified: List<String> = emptyList(),
    /** For the account page: the picture, which proofs a change asks for, which pictures can be borrowed, and a change on its way. */
    val avatar: String? = null, val hasPassword: Boolean = true, val twoStep: WTwoStep = WTwoStep(), val linked: WLinked = WLinked(),
    val profileBusy: Boolean = false, val profileError: String? = null,
    /** From 0.46: what people find the account by, whether it is for its friends alone, and how many it has of each. */
    val username: String? = null, val private: Boolean = false, val friends: Int = 0, val followers: Int = 0, val following: Int = 0)

@Serializable
data class WPerson(
    val username: String, val name: String, val avatar: String? = null, val following: Boolean, val followsYou: Boolean, val friends: Boolean,
    val line: String, val followLabel: String, val about: String,
    val visible: Boolean = true, val nowPlaying: app.noctorium.account.PersonTrack? = null, val recentPlays: List<app.noctorium.account.PersonPlay>? = null,
)

@Serializable
data class WPeople(
    val query: String, val list: String, val searching: Boolean, val found: List<WPerson>, val opened: WPerson? = null,
    val loading: Boolean, val nobody: String, val error: String? = null,
)

@Serializable
data class WTwoStep(val totp: Boolean = false, val telegram: Boolean = false)

@Serializable
data class WLinked(val discord: Boolean = false, val telegram: Boolean = false)

@Serializable
data class WNotice(val text: String, val tone: String = "normal", val url: String? = null)

private fun argb(value: Long) = "#%06x".format(value and 0xFFFFFF)

/**
 * A theme for the page, with [accent] for its accent -- the one in force, for the theme in force -- and its light,
 * if it has one, in the colour it takes from [artwork], the playing cover's colour as core's ArtworkColour finds it.
 */
private fun ThemePreset.wire(custom: app.noctorium.settings.ThemeColours, accent: Long = (colours ?: custom).accent, artwork: Long? = null): WTheme {
    val c = colours ?: custom
    return WTheme(
        name, displayName, family, argb(c.background), argb(c.panel), argb(c.card), argb(c.text), argb(c.subtext), argb(accent), c.light, skin.name,
        windows98 = windows98Palette.wire().takeIf { skin == ThemeSkin.WINDOWS_98 },
        onAccent = argb(onAccent(accent)),
        glow = glow?.wire(artwork),
    )
}

private fun ThemeGlow.wire(artwork: Long?) = WGlow(
    argb(resolvedColour(artwork)), followsArtwork, placement.name, strength,
    placement.shapes.map { shape ->
        when (shape) {
            is GlowShape.Pool -> WGlowShape("pool", shape.strength, x = shape.x, y = shape.y, radius = shape.radius)
            is GlowShape.Band -> WGlowShape("band", shape.strength, depth = shape.depth)
        }
    },
)

private fun Windows98Palette.wire() = WWindows98(
    argb(face), argb(highlight), argb(light), argb(shadow), argb(darkShadow), argb(window), argb(text), argb(greyText),
    argb(selection), argb(selectionText), argb(title), argb(titleEnd), argb(inactiveTitle), argb(inactiveTitleEnd),
    argb(titleText), argb(tooltip), argb(desktop), dark,
)

/**
 * The parts of the state, each as JSON, by the name the page knows them by. [artwork] is the playing cover's colour,
 * as a [CoverColour] finds it, or null for none -- and always none for a Wire not given one.
 */
class Wire(
    private val state: AppState,
    private val engine: SwitchingEngine,
    /** The serving program's version, for Settings. */
    private val version: String = "",
    /** The desktop app's sign-ins, offered to copy: see [WebHost.desktopSignIn]. */
    private val desktopSignIn: DesktopSessions = DesktopSessions { null },
    /** Served by the desktop app to its front-ends: see WebHost.desktopApp. */
    private val desktopApp: Boolean = false,
    private val artwork: () -> Long? = { null },
) {
    fun playback(): JsonElement {
        val p = state.playback.value
        val sleep = when (val timer = state.sleepTimer.value) {
            is SleepTimerState.Countdown -> WSleep("countdown", state.sleepTimerRemainingMs.value)
            SleepTimerState.EndOfTrack -> WSleep("endOfTrack")
            null -> WSleep()
            else -> WSleep()
        }
        val onSpotify = p.track?.provider == ProviderType.SPOTIFY && state.settings.value.spotify.playsOnSpotify
        return wireJson.encodeToJsonElement(
            WPlayback(
                p.status.name.lowercase(), p.track?.wire(), p.errorMessage, p.volume, p.positionMs, p.durationMs,
                p.isMuted, p.volumeBoostEnabled, engine.output.value.name.lowercase(), sleep, onSpotify,
                // The level chosen rather than the player's: Spotify's app has none, and the level is still the
                // listener's, to come back when the music does.
                volumeBoostPercent = VolumeBoost.clamp(state.settings.value.preferences.volumeBoostPercent),
                volumeBoostAvailable = p.volumeBoostAvailable,
                format = p.format?.describe(),
                stopAfterCurrent = state.stopAfterCurrent.value,
                analysisKind = (if (engine.output.value == Output.BROWSER) AudioAnalysisKind.NONE else state.audioAnalysisKind).name,
            ),
        )
    }

    fun queue(): JsonElement {
        val q = state.queue.state.value
        return wireJson.encodeToJsonElement(
            WQueue(
                q.tracks.map { it.wire() }, q.currentIndex, q.shuffleEnabled, q.repeatMode.name.lowercase(), q.context?.originType?.name?.lowercase(),
                suggestions = q.suggestions.map { it.wire() },
                suggestionsFrom = q.suggestionsFrom,
                continuesElsewhere = q.continuesElsewhere,
                hasNext = q.hasNext,
                autoplay = AutoplayState.of(q, state.settings.value.preferences.autoplay).name.lowercase(),
                radio = state.radio.value.name,
                durationMs = q.durationMs,
                elapsedBeforeMs = q.elapsedMs(0),
            ),
        )
    }

    fun home(): JsonElement {
        val ui = state.ui.value
        return wireJson.encodeToJsonElement(
            WHome(
                // Only the rows of the service chosen with the page's chips, as the hosted player sends them too:
                // core keeps the choice, and each Noctorium leaves the other rows out as it shows Home.
                ui.homeSections.filter { ui.providerFilter.matches(it.provider) }
                    .map { s -> WSection(s.id, s.title, s.subtitle, s.provider, s.tracks.map { it.wire() }, s.playlists.map { it.wire() }) },
                ui.homeLoading,
                ui.recentTracks.take(12).map { it.wire() },
                ui.pinnedTracks.map { it.wire() },
                ui.errorMessage,
                ui.providerFilter.name.lowercase(),
            ),
        )
    }

    fun search(): JsonElement {
        val ui = state.ui.value
        val r = ui.searchResults
        return wireJson.encodeToJsonElement(
            WSearch(
                ui.searchQuery, ui.searchMode.name, ui.searchLoading,
                r.tracks.map { it.wire() }, r.playlists.map { it.wire() }, r.albums.map { it.wire() }, r.artists.map { it.wire() },
                searchBang = ui.searchBang?.typed,
                activeSearchMode = ui.activeSearchMode.name,
                kind = ui.searchKind.name,
                stations = if (ui.searchKind == app.noctorium.core.SearchKind.RADIO) ui.radioStations.map { it.wire() } else emptyList(),
            ),
        )
    }

    fun library(): JsonElement {
        // In the Library's order: pinned first, then the latest played.
        val preferences = state.settings.value.preferences
        val l = state.library.value.ordered(preferences)
        return wireJson.encodeToJsonElement(
            WLibrary(
                // The open smart playlist's chosen songs stand in for its stored (empty) ones, since the page lists it from here.
                l.playlists.map { it.wire() },
                l.localPlaylists.map { (if (it.smart != null && l.openLocalPlaylist?.id == it.id) l.openLocalPlaylist!! else it).wire() },
                l.loading, l.loaded, l.errorMessage,
                l.needsSoundCloudUsername, l.openPlaylist?.wire(withTracks = true), l.openLocalPlaylist?.wire(),
                l.openPlaylistLoading, l.openPlaylistError, l.openPlaylistEnriching,
                l.openArtist?.let { a ->
                    WArtistPage(
                        a.name, a.provider, a.picture, a.banner, a.about, a.followersLine, a.pageUrl, a.popular,
                        a.sections.map { WArtistRow(it.title, it.playlists.map { p -> p.wire() }) },
                    )
                },
                pinned = preferences.pinnedPlaylists,
            ),
        )
    }

    fun likes(): JsonElement {
        val l = state.likes.value
        return wireJson.encodeToJsonElement(
            WLikes(
                l.likedKeys.toList(), l.busyKeys.toList(), l.soundCloudReady, l.youTubeReady,
                l.youTubeChannels.map { WChannel(it.pageId, it.name, it.authUser, it.photoUrl, it.handle, it.selected) },
                l.spotifyReady,
            ),
        )
    }

    fun lyrics(): JsonElement {
        val l = state.lyrics.value
        return wireJson.encodeToJsonElement(
            WLyrics(
                l.trackKey,
                l.loading,
                l.outcomes.map { o ->
                    WLyricsSource(
                        o.provider.name, o.provider.displayName, o.status.name.lowercase(), o.result?.synced == true,
                        o.result?.lines.orEmpty().map { WLine(it.text, it.startTimeMs, it.wordStartsMs.ifEmpty { null }) }, o.result?.sourceUrl,
                        o.result?.attribution, o.result?.message, o.detail,
                    )
                },
                l.selectedProvider?.name,
                l.errorMessage,
            ),
        )
    }

    fun settings(): JsonElement {
        val s = state.settings.value
        val p = s.preferences
        val colours = p.themeColours()
        // The accent in force, the cover's for "Match the artwork", and the light in the cover's colour for Afterglow.
        val artwork = artwork()
        val current = p.theme.wire(p.customTheme, accent = p.resolvedAccent(artwork), artwork = artwork)
        return wireJson.encodeToJsonElement(
            WSettings(
                theme = p.theme.name,
                themes = ThemePreset.entries.filter { it.colours != null }.map { it.wire(p.customTheme) },
                colours = current.copy(light = colours.light),
                accent = p.accent.name,
                accents = app.noctorium.settings.AccentPreset.entries.map { it.name },
                progressBarStyle = p.progressBarStyle.name,
                progressBarStyles = ProgressBarStyle.entries.map { WChoice(it.name, it.displayName, it.description) },
                taskbarClock = p.taskbarClock,
                timeDisplay = p.timeDisplay.name,
                skipNonMusic = p.skipNonMusic,
            noctoriumEngine = p.noctoriumEngine,
                noctoriumPlayer = p.noctoriumPlayer,
                songCache = p.songCache,
                songCacheMb = p.songCacheMb,
                youtubeHistory = p.youtubeHistory,
                playLinksFromSearch = p.playLinksFromSearch,
                lyricsProvider = p.lyricsProvider?.name,
                discord = p.discord.enabled,
                animations = p.animations,
                exportFolder = state.exportFolder()?.toString(),
                youtube = WAccount(s.youtubeAccount.status.name.lowercase(), s.youtubeAccount.detail, s.youtubeAccount.hint),
                soundcloud = WAccount(s.soundCloudAccount.status.name.lowercase(), s.soundCloudAccount.detail, s.soundCloudAccount.hint),
                youtubeChannel = p.youtubeChannelName,
                soundCloudUsername = p.soundCloudUsername,
                spotifyConnected = s.spotify.connected,
                spotifyConnecting = s.spotify.connecting,
                spotifyAccount = s.spotify.accountName,
                spotify = WSpotify(
                    connected = s.spotify.connected,
                    connecting = s.spotify.connecting,
                    account = s.spotify.accountName,
                    message = s.spotify.message,
                    canPlay = s.spotify.canPlay,
                    playsOnSpotify = s.spotify.playsOnSpotify,
                    devices = s.spotify.devices.map { WSpotifyDevice(it.id, it.name, it.type, it.isActive, it.isRestricted, it.volumePercent) },
                    device = s.spotify.device,
                    publicPlaylists = s.spotify.publicPlaylists.map { it.wire() },
                    addingPublicPlaylist = s.spotify.addingPublicPlaylist,
                    publicMessage = s.spotify.publicMessage,
                    dataImport = s.spotify.dataImport.wire(),
                    app = SpotifyApplication.clientId(p.spotifyClientId),
                ),

                appleMusic = WAppleMusic(
                    connected = s.appleMusic.connected,
                    checking = s.appleMusic.checking,
                    storefront = s.appleMusic.storefront,
                    ownDeveloperToken = s.appleMusic.ownDeveloperToken,
                    message = s.appleMusic.message,
                    how = ServiceHelp.APPLE_MUSIC_HOW,
                ),
                deezer = WDeezer(
                    profileId = s.deezer.profileId,
                    found = s.deezer.found,
                    name = s.deezer.name,
                    checking = s.deezer.checking,
                    message = s.deezer.message,
                ),
                tidal = WTidal(
                    configured = s.tidal.configured,
                    ownApp = s.tidal.ownApp,
                    readsCatalogue = s.tidal.readsCatalogue,
                    connected = s.tidal.connected,
                    connecting = s.tidal.connecting,
                    account = s.tidal.accountName,
                    redirectUri = s.tidal.redirectUri,
                    developerPortal = TidalApplication.DEVELOPER_PORTAL,
                    message = s.tidal.message,
                ),
                betaWarnings = ProviderType.entries.mapNotNull { provider -> provider.betaWarning?.let { provider.name to it } }.toMap(),
                playbackSpeed = p.playbackSpeed,
                autoplay = p.autoplay,
                autoplayFrom = p.autoplayFrom.name,
                autoplaySources = AutoplaySource.entries.map { WChoice(it.name, it.displayName, it.description) },
                avoidRecent = p.autoplayAvoidRecent,
                keepQueue = p.keepQueue,
                hybridSearch = HYBRID_SEARCH_SERVICES.filter { it in p.hybridSearch }.map { it.name },
                hybridServices = HYBRID_SEARCH_SERVICES.map { it.name },
                sleepFade = p.sleepFadeSeconds,
                crossfade = p.crossfadeSeconds,
                radioMix = p.radioFamiliarPercent,
                voiceDown = p.equalizer.voiceDownPercent,
                visualiser = p.visualiser.name,
                visualiserStyles = VisualiserStyle.entries.map { WChoice(it.name, it.displayName, it.description) },
                queueColumns = QueueColumn.normalised(p.queueColumns).map { it.name },
                allQueueColumns = QueueColumn.entries.map { WChoice(it.name, it.displayName, it.heading) },
                statusBar = p.statusBar,
                iconSet = p.iconSet.name,
                settingsButton = p.settingsButton.name.lowercase(),
                iconSets = IconSet.entries.map { WChoice(it.name, it.displayName, it.description) },
                homePlay = p.homePlay.name,
                homePlays = HomePlay.entries.map { WChoice(it.name, it.displayName, it.description) },
                homeLayout = p.homeLayout.name,
                homeLayouts = app.noctorium.settings.HomeLayout.entries.map { WChoice(it.name, it.displayName, it.description) },
                more = WMore.of(p),
                setupDone = p.setupDone,
                taste = WTaste(p.taste.artists, p.taste.moods.map { it.name }),
                discoverWeekly = p.discoverWeekly,
                soundPreset = app.noctorium.settings.SoundPreset.of(p)?.name,
                serviceBadgeStyle = p.serviceBadgeStyle.name,
                serviceBadgeStyles = ServiceBadgeStyle.entries.map { WChoice(it.name, it.displayName, it.description) },
                appIconStyle = p.appIconStyle.name,
                appIconStyles = AppIconStyle.entries.map { WChoice(it.name, it.displayName, it.description) },
                bandcamp = WBandcamp(
                    username = p.bandcampUsername,
                    fanName = s.bandcamp.fanName,
                    checking = s.bandcamp.checking,
                    message = s.bandcamp.message,
                    genres = p.bandcampGenres.map { it.name },
                    allGenres = BandcampGenre.entries.map { WGenre(it.name, it.displayName) },
                    desktop = desktopBandcamp,
                ),
                lastfm = s.scrobbling.lastFm.wire(),
                librefm = s.scrobbling.libreFm.wire(),
                listenbrainz = s.scrobbling.listenBrainz.wire(),
                scrobbles = s.scrobbling.scrobblesThisSession,
                connectEnabled = p.connect.enabled,
                version = version,
                desktopApp = desktopApp,
                playerBarStyle = p.playerBarStyle.name,
                desktop = if (desktopApp) WDesktop.of(p) else WDesktop(),
                desktopYouTube = desktopYouTube,
                desktopSoundCloud = desktopSoundCloud,
                message = s.message,
            ),
        )
    }

    /** Asked once a minute at most: it reads the desktop's files. */
    private val desktopYouTube: Boolean get() = cached("yt", false) { desktopSignIn.youTubeAvailable() }
    private val desktopSoundCloud: Boolean get() = cached("sc", false) { desktopSignIn.soundCloudAvailable() }
    private val desktopBandcamp: String? get() = cached("bc", null) { desktopSignIn.bandcampName() }
    private val cache = mutableMapOf<String, Pair<Long, Any?>>()

    @Suppress("UNCHECKED_CAST")
    private fun <T> cached(key: String, otherwise: T, read: () -> T): T {
        synchronized(cache) {
            val now = System.currentTimeMillis()
            cache[key]?.takeIf { now - it.first < 60_000 }?.let { return it.second as T }
            return runCatching(read).getOrDefault(otherwise).also { cache[key] = now to it }
        }
    }

    fun downloads(): JsonElement {
        val d = state.downloadState.value
        return wireJson.encodeToJsonElement(
            WDownloads(
                d.entries.map { WDownload(it.toTrack().wire(), it.bytes, it.downloadedAtEpochSeconds) },
                d.active.map { WJob(it.track.wire(), it.stage.name.lowercase(), it.progress, it.detail) },
                d.message,
                state.canSaveAsMp3(),
            ),
        )
    }

    fun connect(): JsonElement {
        val c = state.connect.value
        return wireJson.encodeToJsonElement(
            WConnect(
                c.available, state.settings.value.preferences.connect.enabled, c.thisDevice,
                c.devices.map { WPeer(it.id, it.name, it.kind.name.lowercase()) },
                c.target?.let { WPeer(it.id, it.name, it.kind.name.lowercase()) }, c.controlledBy, c.busy,
            ),
        )
    }

    fun together(): JsonElement {
        val t = state.together.value
        return wireJson.encodeToJsonElement(
            WTogether(
                t.says, t.code, t.link, t.view?.members.orEmpty().map { WMember(it.id, it.name, it.avatar, it.host) },
                t.isHost, t.mayControl, t.view?.room?.everyone ?: true, t.busy, t.message, t.view?.room?.party == true, t.partyLink,
            ),
        )
    }

    fun signIn(): JsonElement = wireJson.encodeToJsonElement(
        when (val t = state.signInTransfer.value) {
            is AppState.SignInTransfer.Waiting -> WSignIn("waiting", code = t.code)
            AppState.SignInTransfer.Checking -> WSignIn("checking")
            is AppState.SignInTransfer.Done -> WSignIn("done", message = t.channel)
            is AppState.SignInTransfer.Failed -> WSignIn("failed", message = t.message)
            AppState.SignInTransfer.Idle -> WSignIn("idle")
        },
    )

    fun account(): JsonElement {
        val a = state.account.value
        return wireJson.encodeToJsonElement(
            WNoctorium(a.signedIn, a.user?.displayName, a.user?.email, a.stats.streams.toLong(), a.stats.hours.toDouble(), a.message, a.deviceSignIn?.code, a.deviceSignIn?.url, a.verification?.methods, a.verification?.strict == true, a.verification?.done.orEmpty(),
                a.user?.avatarUrl, a.user?.hasPassword ?: true,
                WTwoStep(a.user?.twoStep?.totp == true, a.user?.twoStep?.telegram == true),
                WLinked(a.user?.linked?.discord == true, a.user?.linked?.telegram == true),
                a.profileBusy, a.profileError,
                a.user?.username, a.user?.private == true, a.user?.friends ?: 0, a.user?.followers ?: 0, a.user?.following ?: 0),
        )
    }

    private fun Person.wire() = WPerson(username, name, avatarUrl, following, followsYou, friends, line, followLabel, about, visible, nowPlaying, recentPlays)

    fun people(): JsonElement {
        val p = state.people.value
        return wireJson.encodeToJsonElement(WPeople(p.query, p.list.code, p.searching, p.found.map { it.wire() }, p.opened?.wire(), p.loading, p.nobody, p.error))
    }

    /** The link pasted last, from this page or another, or in the terminal's search box. */
    fun link(): JsonElement = wireJson.encodeToJsonElement(state.linkState.value.wire())

    fun tikTok(): JsonElement = wireJson.encodeToJsonElement(state.tikTok.value.wire())

    /** Every part, for a page that has just connected. */
    fun all(): Map<String, () -> JsonElement> = linkedMapOf(
        "settings" to ::settings,
        "playback" to ::playback,
        "queue" to ::queue,
        "home" to ::home,
        "search" to ::search,
        "library" to ::library,
        "likes" to ::likes,
        "lyrics" to ::lyrics,
        "downloads" to ::downloads,
        "connect" to ::connect,
        "together" to ::together,
        "signIn" to ::signIn,
        "account" to ::account,
        "people" to ::people,
        "link" to ::link,
        "tikTok" to ::tikTok,
    )
}

/** The like key core keeps for a track, computed the same way on the page from a track's id. */
fun likeKeyOf(provider: ProviderType, id: String) = when (provider) {
    ProviderType.YOUTUBE_MUSIC, ProviderType.YOUTUBE_VIDEO -> "yt:$id"
    ProviderType.SOUNDCLOUD -> "sc:$id"
    ProviderType.SPOTIFY -> "spotify:$id"
    ProviderType.BANDCAMP -> "bc:$id"

    ProviderType.APPLE_MUSIC -> "am:$id"
    ProviderType.DEEZER -> "dz:$id"
    ProviderType.TIDAL -> "td:$id"
    ProviderType.LOCAL -> "local:$id"
    ProviderType.RADIO -> "radio:$id"
}
