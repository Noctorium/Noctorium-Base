package app.noctorium.web
import app.noctorium.settings.themeColours
import app.noctorium.account.PeopleList
import app.noctorium.bandcamp.BandcampGenre
import app.noctorium.core.AppState
import app.noctorium.core.LinkAction
import app.noctorium.core.ProviderFilter
import app.noctorium.core.SearchMode
import app.noctorium.domain.PlaybackOrigin
import app.noctorium.domain.Playlist
import app.noctorium.domain.ProviderType
import app.noctorium.domain.Track
import app.noctorium.domain.editableOnService
import app.noctorium.lyrics.LyricsProviderId
import app.noctorium.playback.RepeatMode
import app.noctorium.playlists.SmartRules
import app.noctorium.radio.Mood
import app.noctorium.settings.AccentPreset
import app.noctorium.settings.AutoplaySource
import app.noctorium.settings.HomePlay
import app.noctorium.settings.IconSet
import app.noctorium.settings.ProgressBarStyle
import app.noctorium.settings.QueueColumn
import app.noctorium.settings.ServiceBadgeStyle
import app.noctorium.settings.ThemePreset
import app.noctorium.settings.TimeDisplay
import app.noctorium.settings.VisualiserStyle
import app.noctorium.settings.withPlayerButton
import app.noctorium.playback.VolumeBoost
import app.noctorium.social.YouTubeChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.floatOrNull
import java.io.InputStream

/**
 * What the page can ask for, each one the call the desktop's own button makes.
 *
 * A command is a JSON object with a `type` and whatever that type needs. Tracks come back as the page was
 * given them; playlists are named by key and looked up in the state, so a stale copy in a tab can never
 * stand in for the real thing.
 */
class WebCommands(
    private val state: AppState,
    private val engine: SwitchingEngine,
    private val scope: CoroutineScope,
    /** The desktop app's sign-ins, for the page's "use the sign-in from Noctorium on this computer". */
    private val desktopSignIn: DesktopSessions = DesktopSessions { null },
    /** The settings page's "Check for updates", which is the terminal player's own updater here. */
    private val checkForUpdates: () -> Unit = { state.checkForUpdates() },
    /** The largest upload of Spotify's data download taken: [SPOTIFY_IMPORT_MOST_BYTES], or a test's own. */
    private val importLimit: Long = SPOTIFY_IMPORT_MOST_BYTES,
    /** The desktop app's own window, at a page: see [WebHost.showWindow]. */
    private val showWindow: (String?) -> Boolean = { false },
    private val notice: (String) -> Unit,
) {
    /** Does [command]. Returns null when it was understood, or why not. */
    fun run(command: JsonObject): String? {
        val type = command.string("type") ?: return "No type"
        when (type) {
            // --- Playing ---
            "toggle" -> state.togglePlayback()
            "next" -> state.next()
            "previous" -> state.previous()
            "seek" -> state.seekTo(command.long("positionMs") ?: return "No position")
            "volume" -> state.setVolume(command.float("value") ?: return "No volume")
            "mute" -> state.toggleMute()
            // The boost button: off when on, back to the last level when off.
            "boost" -> state.toggleVolumeBoost()
            // The booster's slider, 100 (off) to 1000, in tens.
            "boostPercent" -> state.setVolumeBoostPercent(VolumeBoost.snap(command.float("percent") ?: return "No level"))
            // Back to the start of the song, paused, the queue as it was.
            "stop" -> state.stop()
            "stopAfterCurrent" -> command.bool("on")?.let(state::setStopAfterCurrent) ?: state.toggleStopAfterCurrent()
            "shuffle" -> state.toggleShuffle()
            "repeat" -> state.cycleRepeat()
            "setRepeat" -> state.queue.setRepeat(RepeatMode.valueOf(command.string("mode")?.uppercase() ?: return "No mode"))
            "output" -> {
                val target = if (command.string("to") == "computer") Output.COMPUTER else Output.BROWSER
                scope.launch { engine.switchTo(target) }
            }
            "play" -> {
                val track = command.track("track") ?: return "No track"
                val list = command.tracks("list").ifEmpty { listOf(track) }
                val origin = command.string("origin")?.let { runCatching { PlaybackOrigin.valueOf(it.uppercase()) }.getOrNull() } ?: PlaybackOrigin.SEARCH
                // A song picked on Home or from a search plays the way the listener chose: autoplay after it, or the
                // songs around it.
                when (origin) {
                    PlaybackOrigin.HOME -> state.playFromHome(track, list)
                    PlaybackOrigin.SEARCH -> state.playFromSearch(track, list)
                    else -> state.play(track, origin, list)
                }
            }
            "playPlaylist" -> {
                val playlist = playlist(command.string("key")) ?: return "That playlist is not open any more"
                val start = command.string("startAt")?.let { key -> playlist.tracks.firstOrNull { it.queueKey == key } }
                if (command.bool("shuffle") == true && !state.queue.state.value.shuffleEnabled) state.toggleShuffle()
                state.playPlaylist(playlist, start)
            }
            "playLocal" -> {
                val local = state.library.value.localPlaylists.firstOrNull { it.id == command.string("id") } ?: return "No such playlist"
                val start = command.string("startAt")?.let { key -> state.playlistTracks(local).firstOrNull { it.queueKey == key } }
                if (command.bool("shuffle") == true && !state.queue.state.value.shuffleEnabled) state.toggleShuffle()
                state.playLocalPlaylist(local, start)
            }
            "playDownloads" -> {
                val start = command.string("startAt")?.let { key -> state.downloadState.value.entries.map { it.toTrack() }.firstOrNull { it.queueKey == key } }
                state.playDownloads(start)
            }
            "jump" -> state.jumpToQueueItem(command.int("index") ?: return "No index")
            "moveQueue" -> state.moveQueueItem(command.int("from") ?: return "No from", command.int("to") ?: return "No to")
            "removeQueue" -> state.removeQueueItem(command.int("index") ?: return "No index")
            "addToQueue" -> command.tracks("tracks").ifEmpty { listOfNotNull(command.track("track")) }.forEach(state::addToQueue)
            "playNext" -> state.playNext(command.track("track") ?: return "No track")
            "clearQueue" -> state.clearQueue()
            "shuffleUpcoming" -> state.shuffleUpcoming()
            "clearUpcoming" -> state.clearUpcoming()
            // The queue becomes the song playing, alone; it plays on.
            "clearAllButCurrent" -> state.clearAllButCurrent()
            // Core says how it went, saved or why not, as a library notice.
            "saveQueue" -> state.saveQueueAsPlaylist(command.string("title")?.takeIf(String::isNotBlank) ?: return "Give the playlist a name first")
            // Autoplay's songs, by key where the page sends one, so a list that moved on since it was drawn
            // never plays, keeps or drops the wrong one.
            "playSuggestion" -> state.playSuggestion(suggestion(command) ?: return GONE)
            "keepSuggestion" -> state.keepSuggestion(suggestion(command) ?: return GONE)
            "removeSuggestion" -> state.removeSuggestion(suggestion(command) ?: return GONE)
            "refreshSuggestions" -> state.refreshSuggestions()
            "openLink" -> state.openLink(command.string("text") ?: return "No link", command.string("action")?.let { LinkAction.valueOf(it.uppercase()) } ?: LinkAction.PLAY)

            // --- Finding ---
            "search" -> state.search(command.string("query").orEmpty())
            "searchMode" -> state.setSearchMode(SearchMode.valueOf(command.string("mode") ?: return "No mode"))
            "openTikTok" -> state.openTikTok(command.string("link") ?: return "No link")
            "keepTikTokSound" -> state.keepTikTokSound(command.string("name").orEmpty())
            "clearTikTok" -> state.clearTikTok()
            "searchKind" ->state.setSearchKind(choice<app.noctorium.core.SearchKind>(command.string("kind")) ?: return "No such kind")
            "refreshHome" -> state.refreshHome()
            "filter" -> state.setFilter(ProviderFilter.valueOf(command.string("filter")?.uppercase() ?: "ALL"))
            "pin" -> state.togglePin(command.track("track") ?: return "No track")

            // --- The library ---
            "refreshLibrary" -> state.refreshLibrary(command.bool("force") ?: false)
            "openPlaylist" -> state.openPlaylist(playlist(command.string("key")) ?: return "No such playlist")
            // An artist's page, opened as a playlist under the key the page goes to: "<service>:artist-named:<name>".
            "openArtist" -> {
                val provider = command.string("provider")?.let { name -> ProviderType.entries.firstOrNull { it.name == name } } ?: return "Which service?"
                val name = command.string("name")?.trim()?.takeIf(String::isNotEmpty) ?: return "Whose page?"
                val from = command.string("sourceUrl")?.takeIf(String::isNotBlank)
                val profile = if (provider == ProviderType.SOUNDCLOUD) from?.let { app.noctorium.domain.soundCloudProfileOf(it) } else null
                state.openPlaylist(
                    Playlist(
                        id = "${app.noctorium.domain.ARTIST_NAMED}$name",
                        title = name,
                        provider = provider,
                        ownerName = provider.displayName,
                        sourceUrl = profile?.let { "$it/tracks" },
                    ),
                )
            }
            "closePlaylist" -> state.closePlaylist()
            "togglePin" -> state.togglePin(command.string("key") ?: return "Which playlist?")
            "openLocal" -> state.openLocalPlaylist(state.library.value.localPlaylists.firstOrNull { it.id == command.string("id") } ?: return "No such playlist")
            "closeLocal" -> state.closeLocalPlaylist()
            "createSmart" -> {
                val title = command.string("title")?.takeIf(String::isNotBlank) ?: return "No name"
                val rules = command.smartRules() ?: return "No rules"
                state.createSmartPlaylist(title, rules)?.let(state::openLocalPlaylist)
            }
            "setSmartRules" -> state.setSmartRules(command.string("localId") ?: return "No playlist", command.smartRules() ?: return "No rules")
            "createPlaylist" -> {
                val title = command.string("title")?.takeIf(String::isNotBlank) ?: return "No name"
                val track = command.track("track")
                when (val where = command.string("provider")) {
                    null, "LOCAL" -> state.createPlaylist(title, track)
                    else -> {
                        val provider = runCatching { ProviderType.valueOf(where) }.getOrNull() ?: return "No such service: $where"
                        // Core says itself that a playlist cannot be made on the others.
                        if (track != null && provider in WRITABLE && !fits(track, provider)) return onlyItsOwn(provider)
                        state.createPlaylist(title, provider, listOfNotNull(track), command.bool("public") ?: false)
                    }
                }
            }
            "addToPlaylist" -> {
                val track = command.track("track") ?: return "No track"
                command.string("localId")?.let { state.addTrackToPlaylist(it, track) } ?: run {
                    val playlist = writable(command.string("key")) { return it }
                    if (!fits(track, playlist.provider)) return onlyItsOwn(playlist.provider)
                    state.addTrackToPlaylist(playlist, track)
                }
            }
            "removeFromPlaylist" -> {
                val track = command.track("track") ?: return "No track"
                command.string("localId")?.let { state.removeTrackFromPlaylist(it, track.queueKey) } ?: run {
                    val playlist = writable(command.string("key")) { return it }
                    when (playlist.provider) {
                        ProviderType.SOUNDCLOUD -> state.removeTrackFromSoundCloudPlaylist(playlist.id, track.id)
                        else -> state.removeTrackFromYouTubePlaylist(playlist.id, track.id)
                    }
                }
            }
            "movePlaylistTrack" -> {
                val from = command.int("from") ?: return "No from"
                val to = command.int("to") ?: return "No to"
                command.string("localId")?.let { state.moveInLocalPlaylist(it, from, to) } ?: run {
                    // Core moves within the playlist that is open, which has to be the page's, and YouTube's own.
                    val key = command.string("key")
                    val open = state.library.value.openPlaylist?.takeIf { key == null || key == it.playlistKey }
                        ?: return "That playlist is not open any more"
                    if (!open.editableOnService() || open.provider == ProviderType.SOUNDCLOUD) return "\"${open.title}\" cannot be reordered from here"
                    state.moveInYouTubePlaylist(from, to)
                }
            }
            "renamePlaylist" -> {
                val title = command.string("title")?.takeIf(String::isNotBlank) ?: return "No name"
                command.string("localId")?.let { state.renamePlaylist(it, title) } ?: run {
                    val playlist = writable(command.string("key")) { return it }
                    when (playlist.provider) {
                        ProviderType.SOUNDCLOUD -> state.renameSoundCloudPlaylist(playlist.id, title)
                        else -> state.renameYouTubePlaylist(playlist.id, title)
                    }
                }
            }
            "deletePlaylist" -> {
                command.string("localId")?.let { state.deletePlaylist(it) } ?: run {
                    val playlist = writable(command.string("key")) { return it }
                    when (playlist.provider) {
                        ProviderType.SOUNDCLOUD -> state.deleteSoundCloudPlaylist(playlist.id)
                        else -> state.deleteYouTubePlaylist(playlist.id)
                    }
                    state.closePlaylist()
                }
            }
            "visibility" -> {
                val playlist = writable(command.string("key")) { return it }
                val public = command.bool("public") ?: return "Public or not?"
                when (playlist.provider) {
                    ProviderType.SOUNDCLOUD -> state.setSoundCloudPlaylistVisibility(playlist.id, public)
                    else -> state.setYouTubePlaylistVisibility(playlist.id, public)
                }
            }

            // --- The track ---
            "like" -> state.toggleLike(command.track("track") ?: return "No track")
            "follow" -> state.toggleFollowArtist()
            "download" -> command.tracks("tracks").ifEmpty { listOfNotNull(command.track("track")) }.let { tracks ->
                if (tracks.size == 1) state.downloadTrack(tracks.single()) else state.downloadAll(tracks)
            }
            "export" -> state.exportTrack(command.track("track") ?: return "No track")
            "deleteDownload" -> state.deleteDownload(command.string("key") ?: return "No key")
            "deleteAllDownloads" -> state.deleteAllDownloads()
            "cancelDownload" -> state.cancelDownload(command.string("key") ?: return "No key")
            "lyrics" -> state.loadLyrics(command.track("track") ?: return "No track", command.bool("force") ?: false)
            "lyricsProvider" -> command.string("provider")?.let { state.selectLyricsProvider(LyricsProviderId.valueOf(it)) } ?: state.clearPreferredLyricsProvider()
            "copyLink" -> state.copyTrackLink(command.track("track") ?: return "No track")

            // --- How it looks, and the rest of the settings ---
            "theme" -> state.setTheme(ThemePreset.valueOf(command.string("name") ?: return "No theme"))
            "accent" -> state.setAccent(AccentPreset.valueOf(command.string("name") ?: return "No accent"))
            "seekBar" -> state.setProgressBarStyle(ProgressBarStyle.valueOf(command.string("name") ?: return "No style"))
            "taskbarClock" -> state.setTaskbarClock(command.bool("on") ?: return "On or off?")
            "visualiser" -> state.setVisualiser(choice<VisualiserStyle>(command.string("name")) ?: return "No such visualiser")
            "queueColumns" -> state.setQueueColumns(
                (command.strings("columns") ?: return "No columns").mapNotNull { name -> choice<QueueColumn>(name) },
            )
            "statusBar" -> state.setStatusBar(command.bool("on") ?: return "On or off?")
            "iconSet" -> state.setIconSet(choice<IconSet>(command.string("name")) ?: return "No such icons")
            "homePlay" -> state.setHomePlay(choice<HomePlay>(command.string("name")) ?: return "No such choice")
            "finishSetup" -> state.finishSetup()
            "tasteMood" -> state.toggleTasteMood(Mood.entries.firstOrNull { it.name == command.string("mood") } ?: return "No such mood")
            "tasteArtist" -> state.toggleTasteArtist(command.string("name")?.takeIf(String::isNotBlank) ?: return "No artist")
            "firstMix" -> state.startFirstMix()
            "soundPreset" -> state.applySoundPreset(choice<app.noctorium.settings.SoundPreset>(command.string("name")) ?: return "No such choice")
            "discoverWeekly" -> state.setDiscoverWeekly(command.bool("on") ?: return "On or off?")
            "keepLink" -> state.openLink(command.string("url")?.takeIf(String::isNotBlank) ?: return "No link", app.noctorium.core.LinkAction.KEEP)
            // What came with 0.50. A part of it sent back changed is that part, checked as a settings file's would be.
            "volumeLook" -> state.updateVolumeLook { more(command, "look", app.noctorium.settings.VolumeLook.serializer()) ?: this }
            "lyricsLook" -> state.updateLyricsLook { more(command, "look", app.noctorium.settings.LyricsLook.serializer()) ?: this }
            "dayAndNight" -> state.updateDayAndNight { more(command, "look", app.noctorium.settings.DayAndNight.serializer())?.takeUnless { it.day.hidden || it.night.hidden } ?: this }
            "systemDark" -> state.setSystemDark(command.bool("on"))
            "likeIcon" -> state.setLikeIcon(choice<app.noctorium.settings.LikeIcon>(command.string("name")) ?: return "No such icon")
            "buttonShape" -> state.setButtonShape(choice<app.noctorium.settings.ButtonShape>(command.string("name")) ?: return "No such shape")
            "buttonMove" -> state.movePlayerButton(
                choice<app.noctorium.settings.PlayerButton>(command.string("name")) ?: return "No such button",
                (command.int("by") ?: return "Where to?").coerceIn(-20, 20),
                command.string("shown").orEmpty().split(',').mapNotNull { choice<app.noctorium.settings.PlayerButton>(it) },
            )
            "buttonsReset" -> state.resetPlayerButtonOrder()
            "customTheme" -> {
                fun colour(name: String): Long? = command.string(name)?.let { app.noctorium.settings.parseHexColour(it) }
                val background = colour("background") ?: return "Not a colour"
                state.setCustomTheme(
                    app.noctorium.settings.ThemeColours(
                        background, colour("panel") ?: return "Not a colour", colour("card") ?: return "Not a colour",
                        colour("text") ?: return "Not a colour", colour("subtext") ?: return "Not a colour", colour("accent") ?: return "Not a colour",
                        light = app.noctorium.settings.contrastRatio(0xFF000000, background) > app.noctorium.settings.contrastRatio(0xFFFFFFFF, background),
                    ),
                )
            }
            "themeKeep" -> state.saveTheme(command.string("name")?.takeIf { it.isNotBlank() } ?: return "It needs a name", state.settings.value.preferences.themeColours())
            "themeForget" -> state.forgetTheme(command.string("name") ?: return "Which one?")
            "themeUse" -> state.wearSavedTheme(state.settings.value.preferences.savedThemes.firstOrNull { it.name == command.string("name") } ?: return "No such theme")
            "themeCode" -> state.takeThemeCode(command.string("code").orEmpty()) ?: return "That is not a whole theme code"
            "lookUse" -> {
                val own = command.bool("own") == true
                val looks = if (own) state.settings.value.preferences.savedLooks else app.noctorium.settings.WholeLook.BUILT_IN
                state.wearLook(looks.firstOrNull { it.name == command.string("name") } ?: return "No such look")
            }
            "lookKeep" -> state.saveLook(command.string("name")?.takeIf { it.isNotBlank() } ?: return "It needs a name")
            "lookForget" -> state.forgetLook(command.string("name") ?: return "Which one?")
            "lookUndo" -> state.undoLook()
            "lookFile" -> state.takeLookFile(command.string("text").orEmpty()) ?: return "That file is not a Noctorium look"
            "playerBar" -> state.setPlayerBarStyle(choice<app.noctorium.settings.PlayerBarStyle>(command.string("name")) ?: return "No such bar")
            "barPosition" -> state.setPlayerBarPosition(choice<app.noctorium.settings.PlayerBarPosition>(command.string("name")) ?: return "Top or bottom?")
            "playerButton" -> {
                val button = choice<app.noctorium.settings.PlayerButton>(command.string("name")) ?: return "No such button"
                val on = command.bool("on") ?: return "On or off?"
                state.updateDesktop { withPlayerButton(button, on) }
            }
            "nowPlayingLayout" -> {
                val layout = choice<app.noctorium.settings.NowPlayingLayout>(command.string("name")) ?: return "No such layout"
                state.updateNowPlaying { copy(layout = layout) }
            }
            "font" -> state.setFont(choice<app.noctorium.settings.FontChoice>(command.string("name")) ?: return "No such typeface")
            "textSize" -> state.setTextSize(choice<app.noctorium.settings.TextSize>(command.string("name")) ?: return "No such size")
            "corners" -> state.setCornerStyle(choice<app.noctorium.settings.CornerStyle>(command.string("name")) ?: return "No such corners")
            "homeLayout" -> state.setHomeLayout(choice<app.noctorium.settings.HomeLayout>(command.string("name")) ?: return "No such layout")
            "serviceBadgeStyle" -> state.setServiceBadgeStyle(choice<ServiceBadgeStyle>(command.string("name")) ?: return "No such badges")
            "appIconStyle" -> state.setAppIconStyle(choice<app.noctorium.settings.AppIconStyle>(command.string("name")) ?: return "No such icon")
            "timeDisplay" -> state.setTimeDisplay(TimeDisplay.valueOf(command.string("name") ?: return "No choice"))
            "skipNonMusic" -> state.setSkipNonMusic(command.bool("on") ?: return "On or off?")
            "noctoriumEngine" -> state.setNoctoriumEngine(command.bool("on") ?: return "On or off?")
            "noctoriumPlayer" -> state.setNoctoriumPlayer(command.bool("on") ?: return "On or off?")
            "youtubeHistory" -> state.setYouTubeHistory(command.bool("on") ?: return "On or off?")
            "playLinksFromSearch" -> state.setPlayLinksFromSearch(command.bool("on") ?: return "On or off?")
            "discord" -> state.setDiscordPresence(command.bool("on") ?: return "On or off?")
            "animations" -> state.setAnimations(command.bool("on") ?: return "On or off?")
            "exportFolder" -> state.setExportFolder(command.string("path") ?: return "No folder")
            "sleep" -> when (val how = command.string("how")) {
                "off" -> state.cancelSleepTimer()
                "endOfTrack" -> state.sleepAtEndOfTrack()
                "extend" -> state.extendSleepTimer(command.int("minutes") ?: 10)
                else -> state.startSleepTimer(command.int("minutes") ?: how?.toIntOrNull() ?: 30)
            }
            // How it plays: the same settings the terminal player's Settings page changes.
            "speed" -> state.setPlaybackSpeed(command.float("value") ?: return "No speed")
            "autoplay" -> state.setAutoplay(command.bool("on") ?: return "On or off?")
            "autoplayFrom" -> state.setAutoplayFrom(
                AutoplaySource.entries.firstOrNull { it.name == command.string("source") } ?: return "No such choice",
            )
            "avoidRecent" -> state.setAutoplayAvoidRecent(command.bool("on") ?: return "On or off?")
            "keepQueue" -> state.setKeepQueue(command.bool("on") ?: return "On or off?")
            "sleepFade" -> state.setSleepFade(command.int("seconds") ?: return "No seconds")
            "crossfade" -> state.setCrossfade(command.int("seconds") ?: return "No seconds")
            "radioMix" -> state.setRadioFamiliar(command.int("percent") ?: return "No share")
            "voiceDown" -> state.setVoiceDown(command.int("percent") ?: return "No level")
            "songCache" -> state.setSongCache(command.bool("on") ?: return "On or off?")
            "songCacheSize" -> state.setSongCacheSize(command.int("mb")?.toLong() ?: return "No size")
            "songCacheClear" -> state.clearSongCache()
            "radio" -> state.startRadio(command.track("track") ?: return "No track")
            "artistRadio" -> state.startArtistRadio(command.string("name")?.takeIf(String::isNotBlank) ?: return "No artist")
            "moodRadio" -> state.startMoodRadio(Mood.entries.firstOrNull { it.name == command.string("mood") } ?: return "No such mood")
            "notForRadio" -> state.notForThisRadio(command.track("track") ?: return "No track")
            "hybridSearch" -> state.setHybridSearchService(
                command.string("provider")?.let { name -> ProviderType.entries.firstOrNull { it.name == name } } ?: return "No such service",
                command.bool("on") ?: return "On or off?",
            )
            "connect" -> state.setConnectEnabled(command.bool("on") ?: return "On or off?")
            "renameDevice" -> state.renameThisDevice(command.string("name") ?: return "No name")
            "playOn" -> state.connect.value.devices.firstOrNull { it.id == command.string("id") }?.let(state::playOn) ?: return "That device is gone"
            "bringBack" -> state.bringPlaybackBack()
            "stopControlling" -> state.stopControlling()
            "startRoom" -> state.startRoom()
            "joinRoom" -> state.joinRoom(command.string("code") ?: return "Which room?")
            "leaveRoom" -> state.leaveRoom()
            "roomForEveryone" -> state.setRoomForEveryone(command.bool("on") ?: return "On or off?")
            "roomParty" -> state.setRoomParty(command.bool("on") ?: return "On or off?")
            "checkUpdates" -> checkForUpdates()
            "showWindow" -> if (!showWindow(command.string("page"))) return "Only the desktop app has a window to open"

            // --- Accounts ---
            "phoneSignIn" -> state.receiveYouTubeSignIn()
            "cancelSignIn" -> state.cancelSignInTransfer()
            "cookies" -> {
                val youTube = command.string("service") != "soundcloud"
                desktopSignIn.fromCookies(state, youTube, null, command.string("text"))?.let { return it }
            }
            "copyDesktop" -> {
                val service = command.string("service")
                val problem = when (service) {
                    "soundcloud" -> desktopSignIn.copySoundCloud(state)
                    "bandcamp" -> desktopSignIn.copyBandcamp(state)
                    else -> desktopSignIn.copyYouTube(state)
                }
                problem?.let { return it }
                // Bandcamp's name is checked with Bandcamp first, and Settings says how that went.
                if (service != "bandcamp") notice("Copied the sign-in from Noctorium on this computer")
            }
            "signOut" -> when (command.string("service")) {
                "youtube" -> state.disconnectAccount(ProviderType.YOUTUBE_MUSIC)
                "soundcloud" -> state.disconnectAccount(ProviderType.SOUNDCLOUD)
                "bandcamp" -> state.setBandcampUsername("")

                "applemusic" -> state.disconnectAppleMusic()
                // A public profile, as Bandcamp's collection is: forgotten, and its lists leave the library.
                "deezer" -> state.setDeezerProfile("")
                // The sign-in only: the Tidal app of the listener's own stays, to sign in through again.
                "tidal" -> state.disconnectTidal()
                "spotify" -> state.disconnectSpotify()
                "lastfm" -> state.disconnectLastFm()
                "librefm" -> state.disconnectLibreFm()
                "listenbrainz" -> state.disconnectListenBrainz()
                "noctorium" -> state.signOutOfNoctorium()
                else -> return "Which service?"
            }
            "channels" -> state.loadYouTubeChannels()
            "channel" -> state.setYouTubeChannel(
                YouTubeChannel(
                    pageId = command.string("pageId") ?: return "No channel",
                    name = command.string("name").orEmpty(),
                    authUser = command.int("authUser") ?: 0,
                    photoUrl = command.string("photoUrl"),
                ),
            )
            "soundCloudUsername" -> state.setSoundCloudUsername(command.string("name") ?: return "No name")
            // A name, or a bandcamp.com address; a blank one takes the collection out of the library.
            "bandcampUsername" -> state.setBandcampUsername(command.string("name") ?: return "No name")
            "bandcampGenres" -> state.setBandcampGenres(
                (command.strings("genres") ?: return "No genres").mapNotNull { name -> BandcampGenre.entries.firstOrNull { it.name == name } },
            )
            // Either sign-in opens Spotify's page in a browser on the computer running Noctorium, whose answer
            // arrives there; Premium also lets the account's Spotify app play Spotify songs.
            "spotify" -> state.connectSpotify()
            "spotifyPremium" -> state.connectSpotifyPremium()
            // The listener's own Spotify app, which signing in goes through; a blank takes it out.
            "spotifyApp" -> state.setSpotifyClientId(command.string("clientId") ?: return "No client id")
            "spotifyPlayback" -> state.setSpotifyPlayback(command.bool("onSpotify") ?: return "On Spotify or not?")
            "spotifyDevices" -> state.refreshSpotifyDevices()
            "spotifyDevice" -> state.chooseSpotifyDevice(command.string("id").orEmpty())
            // A public Spotify playlist followed with nobody signed in: by the link from Spotify's share button, a
            // spotify: URI, the bare id, or a pasted link's own address for Keep in library. Core reads its page
            // before keeping it and says how that went in the settings part's publicMessage. Taking one out, by its
            // id or its link, changes nothing at Spotify. Spotify's data download comes as an upload: see
            // importSpotifyData.
            "spotifyPublicAdd" -> state.addSpotifyPublicPlaylist(command.string("link")?.takeIf(String::isNotBlank) ?: return "No link")
            "spotifyPublicRemove" -> state.removeSpotifyPublicPlaylist(command.string("id")?.takeIf(String::isNotBlank) ?: return "Which playlist?")

            // Apple Music's media-user-token, pasted from a signed-in browser, or a Cookie: line with it in; core
            // checks it with Apple before keeping it. A developer token of the listener's own, or a blank for none.
            "appleMusicSignIn" -> state.completeAppleMusicSignIn(command.string("text")?.takeIf(String::isNotBlank) ?: return "No token")
            "appleMusicDeveloperToken" -> state.setAppleMusicDeveloperToken(command.string("token") ?: return "No token")
            // A Deezer profile's link, share link or number, checked with Deezer before it is kept; a blank takes it out.
            "deezerProfile" -> state.setDeezerProfile(command.string("profile") ?: return "No profile")
            // A Tidal app of the listener's own, blanks for none; and its sign-in, whose page opens in a browser on the
            // computer running Noctorium, where Tidal's answer arrives.
            "tidalApp" -> state.configureTidalApplication(command.string("clientId") ?: return "No client id", command.string("secret").orEmpty())
            "tidal" -> state.connectTidal()
            // Last.fm's and Libre.fm's page opens in a browser on the computer running Noctorium, if it has one, and
            // the page that asked has it in the settings part's approvalUrl to open or copy itself; allowed in any
            // browser, the sign-in finishes by itself, or with Finish.
            "lastfm" -> state.beginLastFmLogin()
            "lastfmFinish" -> state.finishLastFmLogin()
            "librefm" -> state.beginLibreFmLogin()
            "librefmFinish" -> state.finishLibreFmLogin()
            "listenbrainz" -> state.connectListenBrainz(command.string("token") ?: return "No token")
            "noctoriumLogIn" -> state.logInToNoctorium(command.string("email") ?: return "No email", command.string("password") ?: return "No password")
            "noctoriumBrowserSignIn" -> state.startDeviceSignIn()
            "noctoriumBrowserSignInCancel" -> state.cancelDeviceSignIn()
            "noctoriumVerify" -> state.verifyNoctorium(command.string("totp"), command.string("telegram"), command.string("backup"))
            // A sign-in's code while one waits for it; otherwise the one that proves a change on the account page.
            "noctoriumTelegramCode" ->
                if (state.account.value.verification != null) state.sendNoctoriumTelegramCode() else state.sendNoctoriumProfileTelegramCode()
            "noctoriumProfile" -> state.changeNoctoriumProfile(
                command.string("action") ?: return "No action",
                listOf("name", "email", "password", "current", "code", "confirm", "username", "private").mapNotNull { key -> command.string(key)?.let { key to it } }.toMap(),
            )
            "peopleSearch" -> state.searchPeople(command.string("query").orEmpty())
            "peopleList" -> state.showPeople(PeopleList.entries.firstOrNull { it.code == command.string("list") } ?: return "No such list")
            "personOpen" -> state.openPerson(command.string("username") ?: return "Who?")
            "personClose" -> state.closePerson()
            "personFollow", "personRemove" -> {
                // As they are shown here, so a press on a stale page does what its button said or nothing.
                val shown = state.people.value
                val person = (shown.found + listOfNotNull(shown.opened)).firstOrNull { it.username == command.string("username") } ?: return "They are not shown any more"
                if (command.string("type") == "personRemove") state.removeFollower(person) else state.followPerson(person)
            }
            "noctoriumAvatar" -> state.uploadNoctoriumAvatar(
                runCatching { java.util.Base64.getDecoder().decode(command.string("jpegBase64").orEmpty()) }.getOrNull()?.takeIf { it.isNotEmpty() }
                    ?: return "Not a picture",
            )
            "settingsButton" -> state.setSettingsButton(
                app.noctorium.settings.SettingsButton.entries.firstOrNull { it.name.equals(command.string("placement"), ignoreCase = true) }
                    ?: return "Not a placement",
            )
            "noctoriumVerifyCancel" -> state.cancelNoctoriumVerification()
            "noctoriumSignUp" -> state.signUpToNoctorium(command.string("email") ?: return "No email", command.string("password") ?: return "No password", command.string("name").orEmpty())
            "diagnostics" -> state.runDiagnostics()
            else -> return "Not a command: $type"
        }
        return null
    }

    /**
     * Spotify's data download, as the page uploads it: [fileName] is what the file was called in the listener's
     * browser, [declared] the length the request gave, if it gave one, and [body] the file. Returns null once the
     * import has begun -- how it goes is in the settings part's `dataImport` -- or why it has not.
     *
     * The file is read whole into memory, which is what core imports a browser's upload from, so there is a ceiling:
     * [importLimit], far above any download Spotify sends, which is a few megabytes, and far below what would trouble
     * this program. A file that says it is larger is turned away before any of it is read, and one that turns out to
     * be is turned away as soon as it has gone past the ceiling, the rest of it unread.
     */
    fun importSpotifyData(fileName: String?, declared: Long?, body: InputStream): String? {
        if (state.settings.value.spotify.dataImport.importing) return "An import of Spotify's data is under way already. Wait for it to finish first."
        // Its name alone, whatever a browser put in front of it: core goes by it to tell a .zip from a .json.
        val name = fileName?.substringAfterLast('/')?.substringAfterLast('\\')?.trim()?.take(120)?.takeIf(String::isNotBlank)
            ?: "my_spotify_data.zip"
        if (declared != null && declared > importLimit) return tooLarge(name, declared)
        val bytes = body.readNBytes((importLimit + 1).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
        if (bytes.size > importLimit) return tooLarge(name, null)
        if (bytes.isEmpty()) return "$name is empty. Choose my_spotify_data.zip, the file Spotify emailed you a link to."
        state.importSpotifyData(bytes, name)
        return null
    }

    private fun tooLarge(name: String, size: Long?): String =
        "$name is ${if (size != null) megabytes(size) else "more than ${megabytes(importLimit)}"}, and the import takes " +
            "${megabytes(importLimit)} at most. Spotify's data download is a few megabytes: choose my_spotify_data.zip, " +
            "the file Spotify emailed you a link to."

    /** "50 MB", "1.5 MB", "300 KB": what a size is called, near enough. */
    private fun megabytes(bytes: Long): String = when {
        bytes >= 10L * 1024 * 1024 -> "${bytes / (1024 * 1024)} MB"
        bytes >= 1024 * 1024 -> "%.1f MB".format(java.util.Locale.ROOT, bytes / (1024.0 * 1024))
        else -> "${(bytes + 1023) / 1024} KB"
    }

    /**
     * A playlist the page wants changed on its service, by [key], or [refused] with why it cannot be.
     *
     * Only the account's own YouTube and SoundCloud playlists can be written to. Everything else that opens as
     * a playlist -- a Bandcamp album, artist or wishlist, Spotify's lists, YouTube's own Liked Music -- would
     * otherwise fall through the `else` of each write above to YouTube's, as an id YouTube never gave out.
     * The page offers none of these for them; this is so that no page, old or new, can ask anyway.
     */
    private inline fun writable(key: String?, refused: (String) -> Nothing): Playlist {
        val playlist = playlist(key) ?: refused("No such playlist")
        if (!playlist.editableOnService()) refused("\"${playlist.title}\" can only be changed on ${playlist.provider.displayName} itself")
        return playlist
    }

    /**
     * Whether [track] can go into a playlist on [provider]: a service's playlists take that service's tracks.
     * Core turns away a SoundCloud track from a YouTube playlist, but would send a Bandcamp one's id to YouTube
     * as if it were a video's.
     */
    private fun fits(track: Track, provider: ProviderType): Boolean = when (provider) {
        ProviderType.SOUNDCLOUD -> track.provider == ProviderType.SOUNDCLOUD
        ProviderType.YOUTUBE_MUSIC, ProviderType.YOUTUBE_VIDEO -> track.provider == ProviderType.YOUTUBE_MUSIC || track.provider == ProviderType.YOUTUBE_VIDEO
        else -> false
    }

    private fun onlyItsOwn(provider: ProviderType) = "Only ${provider.displayName} tracks can go into a ${provider.displayName} playlist"

    /**
     * Where one of autoplay's songs is now: found by its key when the page sends one, or else taken at the
     * index it was given, while that is still one of them.
     */
    private fun suggestion(command: JsonObject): Int? {
        val suggestions = state.queue.state.value.suggestions
        command.string("key")?.let { key -> return suggestions.indexOfFirst { it.queueKey == key }.takeIf { it >= 0 } }
        return command.int("index")?.takeIf { it in suggestions.indices }
    }

    /** A playlist by key, from wherever the page could have seen it. */
    private fun playlist(key: String?): Playlist? {
        key ?: return null
        val library = state.library.value
        library.openPlaylist?.takeIf { it.playlistKey == key }?.let { return it }
        library.playlists.firstOrNull { it.playlistKey == key }?.let { return it }
        // An album or a playlist on the open artist's page.
        library.openArtist?.sections?.asSequence()?.flatMap { it.playlists }?.firstOrNull { it.playlistKey == key }?.let { return it }
        val ui = state.ui.value
        ui.searchResults.playlists.firstOrNull { it.playlistKey == key }?.let { return it }
        return ui.homeSections.asSequence().flatMap { it.playlists }.firstOrNull { it.playlistKey == key }
    }

    companion object {
        /**
         * The largest upload of Spotify's data download taken: 50 MB. Spotify's "Account data" download is a few
         * megabytes, so a file larger than this is some other file -- the extended streaming history, say, which has
         * no playlists in it.
         */
        const val SPOTIFY_IMPORT_MOST_BYTES = 50L * 1024 * 1024
    }
}

/** One of [E]'s entries by its name, or null for a name this build does not have. */
private val lookJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; coerceInputValues = true }

/** Part [key] of [command] as [kind] reads it, a value it does not know left at its default; null for anything else. */
private fun <T> more(command: kotlinx.serialization.json.JsonObject, key: String, kind: kotlinx.serialization.KSerializer<T>): T? =
    command[key]?.let { runCatching { lookJson.decodeFromJsonElement(kind, it) }.getOrNull() }

private inline fun <reified E : Enum<E>> choice(name: String?): E? = enumValues<E>().firstOrNull { it.name == name }

/** The services whose playlists Noctorium makes and changes. */
private val WRITABLE = setOf(ProviderType.YOUTUBE_MUSIC, ProviderType.YOUTUBE_VIDEO, ProviderType.SOUNDCLOUD)

/** What a command on one of autoplay's songs says when the song has gone since the page drew it. */
private const val GONE = "That song is no longer lined up"

private fun JsonObject.string(name: String) = this[name]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
private fun JsonObject.strings(name: String) = this[name]?.let { element ->
    runCatching { element.jsonArray.mapNotNull { it.jsonPrimitive.contentOrNull } }.getOrNull()
}
private fun JsonObject.long(name: String) = this[name]?.let { runCatching { it.jsonPrimitive.longOrNull }.getOrNull() }
private fun JsonObject.int(name: String) = this[name]?.let { runCatching { it.jsonPrimitive.intOrNull }.getOrNull() }
private fun JsonObject.float(name: String) = this[name]?.let { runCatching { it.jsonPrimitive.floatOrNull }.getOrNull() }
private fun JsonObject.bool(name: String) = this[name]?.let { runCatching { it.jsonPrimitive.booleanOrNull }.getOrNull() }
private fun JsonObject.smartRules() = this["rules"]?.let { runCatching { wireJson.decodeFromJsonElement<SmartRules>(it) }.getOrNull() }

private fun JsonObject.track(name: String) = this[name]?.let { runCatching { wireJson.decodeFromJsonElement<WTrack>(it).toTrack() }.getOrNull() }
private fun JsonObject.tracks(name: String) = this[name]?.let { element ->
    runCatching { element.jsonArray.mapNotNull { runCatching { wireJson.decodeFromJsonElement<WTrack>(it).toTrack() }.getOrNull() } }.getOrNull()
}.orEmpty()
