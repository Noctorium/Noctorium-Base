# The wire: what Noctorium sends its front-ends, and what they send back

Noctorium (the desktop app, the CLI's `noctorium web`) serves the web player and this connection on 127.0.0.1
only. A front-end is handed the address with its key in `NOCTORIUM_ADDRESS`, e.g.
`http://127.0.0.1:7320/?key=…`.

## The wire's number

The wire has a number, `WIRE_VERSION` in `Wire.kt`: **1**. It is raised only when an existing part, field or command
changes or goes away in a way that breaks a front-end written against it. Something new does not raise it, so a
front-end ignores what it does not know.

Front-ends have versions of their own. Each release of one carries a file named `wire-<number>` for the wire it speaks,
and Noctorium installs the newest release with its own number, so a front-end never lands on a Noctorium it cannot
talk to.

## Connecting

- **WebSocket:** `ws://127.0.0.1:<port>/api/live`, with the key as the `key` query parameter, the
  `X-Noctorium-Key` header or the `noctorium_key` cookie.
- **Origin:** a client that sends an `Origin` header must send one ending in `//<Host>`. Native clients simply
  send none.
- **Artwork:** `GET /api/cover?url=…` with the key gives any cover through Noctorium.
- **Typefaces:** `GET /api/font/<file>` with the key gives one of Noctorium's own, by the names in the settings part's
  `desktop.fontFile` and `desktop.fontBoldFile` (from 0.76.0). Both are absent when it is the system's.

## From Noctorium

Every message is a JSON object with a `kind`:

| kind | fields | meaning |
|---|---|---|
| `part` | `name`, `data` | One part of the state, whole. All parts are sent on connecting, then each again when it changes (at most every 30 ms, never twice the same). |
| `reply` | `id`, `error`? | The answer to a command of that `id`. No `error` means it was done. |
| `notice` | `text`, `tone` | Something to tell the listener (`normal`, `error`...). |
| `open` | `url` | Open this address in the browser. |
| `copy` | `text` | Put this on the clipboard. |
| `analysis` | ... | Visualiser data, only to a client that asked with the `analysis` command. |
| `audio` | `command` | Only for the page when it plays the sound itself. Native front-ends ignore it. |

### Parts

There is one example of each in [`fixtures/`](fixtures/), written from the real wire by the CLI's
`WireFixturesTest`, which fails when the wire gains a field the fixtures lack. Rewrite them with
`NOCTORIUM_WRITE_FIXTURES=1`. Front-ends test their readers against these files. The Kotlin types are the
`W…` classes in `src/main/kotlin/app/noctorium/web/Wire.kt`.

| part | Kotlin type | what it holds |
|---|---|---|
| `playback` | `WPlayback` | The song, status, position, length, volume, speed, sleep timer, output. |
| `queue` | `WQueue` | The queue, the current index, shuffle, repeat, and autoplay's suggestions. |
| `home` | `WHome` | Home's shelves, Jump back in (`recent`), pinned songs, and the service filter. |
| `search` | `WSearch` | The last search's songs, playlists, albums and artists. |
| `library` | `WLibrary` | Playlists in the Library's order (pins first), the open playlist with its songs, artist pages, local and smart playlists. `liked: true` marks a service's liked songs. |
| `likes` | `WLikes` | Keys of the liked songs, and which services can like. |
| `lyrics` | `WLyrics` | Lyrics for the song, by source, with timing. |
| `settings` | `WSettings` | Every setting, the theme's colours (`theme`), the looks, `desktopApp`, and the desktop app's player bar (`playerBarStyle`). |
| `downloads` | `WDownloads` | Kept songs and the downloads under way. |
| `connect` | `WConnect` | Noctorium Connect devices. |
| `together` | `WTogether` | The Listen Together room. |
| `signIn`, `account`, `people`, `link`, `tikTok` | `WSignIn`, `WNoctorium`, `WPeople`, `WLink`, `WTikTok` | Sign-ins, the Noctorium account, people, a pasted link, and a TikTok sound. |

Songs are `WTrack`. Their `queueKey` is what `jump`, `startAt` and the like refer to. A playlist's `key` is what
the playlist commands take.

## To Noctorium

`{"kind":"command","id":<number>,"command":{"type":"<type>", ...fields}}`, answered by a `reply` with the same
`id`. A `track` field is a whole `WTrack` as the wire sent it.

| type | fields |
|---|---|
| `toggle` |  |
| `next` |  |
| `previous` |  |
| `seek` | positionMs (long) |
| `volume` | value (float) |
| `mute` |  |
| `boost` |  |
| `boostPercent` | percent (float) |
| `stop` |  |
| `stopAfterCurrent` | on (bool) |
| `shuffle` |  |
| `repeat` |  |
| `setRepeat` | mode (string) |
| `output` | to (string) |
| `play` | track (track), list (track), origin (string) |
| `playPlaylist` | key (string), startAt (string), shuffle (bool) |
| `playLocal` | id (string), startAt (string), shuffle (bool) |
| `playDownloads` | startAt (string) |
| `jump` | index (int) |
| `moveQueue` | from (int), to (int) |
| `removeQueue` | index (int) |
| `addToQueue` | tracks (track), track (track) |
| `playNext` | track (track) |
| `clearQueue` |  |
| `shuffleUpcoming` |  |
| `clearUpcoming` |  |
| `clearAllButCurrent` |  |
| `saveQueue` | title (string) |
| `playSuggestion` |  |
| `keepSuggestion` |  |
| `removeSuggestion` |  |
| `refreshSuggestions` |  |
| `openLink` | text (string), action (string) |
| `search` | query (string) |
| `searchMode` | mode (string) |
| `openTikTok` | link (string) |
| `keepTikTokSound` | name (string) |
| `clearTikTok` |  |
| `searchKind` | kind (string) |
| `refreshHome` |  |
| `filter` | filter (string) |
| `pin` | track (track) |
| `refreshLibrary` | force (bool) |
| `openPlaylist` | key (string) |
| `openArtist` | provider (string), name (string), sourceUrl (string) |
| `closePlaylist` |  |
| `togglePin` | key (string) |
| `openLocal` | id (string) |
| `closeLocal` |  |
| `createSmart` | title (string) |
| `setSmartRules` | localId (string) |
| `createPlaylist` | title (string), track (track), provider (string), public (bool) |
| `addToPlaylist` | track (track), localId (string), key (string) |
| `removeFromPlaylist` | track (track), localId (string), key (string) |
| `movePlaylistTrack` | from (int), to (int), localId (string), key (string) |
| `renamePlaylist` | title (string), localId (string), key (string) |
| `deletePlaylist` | localId (string), key (string) |
| `visibility` | key (string), public (bool) |
| `like` | track (track) |
| `follow` |  |
| `download` | tracks (track), track (track) |
| `export` | track (track) |
| `deleteDownload` | key (string) |
| `deleteAllDownloads` |  |
| `cancelDownload` | key (string) |
| `lyrics` | track (track), force (bool) |
| `lyricsProvider` | provider (string) |
| `copyLink` | track (track) |
| `theme` | name (string) |
| `accent` | name (string) |
| `seekBar` | name (string) |
| `taskbarClock` | on (bool) |
| `visualiser` | name (string) |
| `queueColumns` | columns (string) |
| `statusBar` | on (bool) |
| `iconSet` | name (string) |
| `homePlay` | name (string) |
| `finishSetup` |  |
| `tasteMood` | mood (string) |
| `tasteArtist` | name (string) |
| `firstMix` |  |
| `soundPreset` | name (string) |
| `discoverWeekly` | on (bool) |
| `keepLink` | url (string) |
| `volumeLook` |  |
| `lyricsLook` |  |
| `dayAndNight` |  |
| `systemDark` | on (bool) |
| `likeIcon` | name (string) |
| `buttonShape` | name (string) |
| `buttonMove` | name (string), by (int), shown (string) |
| `buttonsReset` |  |
| `customTheme` |  |
| `themeKeep` | name (string) |
| `themeForget` | name (string) |
| `themeUse` | name (string) |
| `themeCode` | code (string) |
| `lookUse` | own (bool), name (string) |
| `lookKeep` | name (string) |
| `lookForget` | name (string) |
| `lookUndo` |  |
| `lookFile` | text (string) |
| `homeLayout` | name (string) |
| `playerBar` | name (string) |
| `barPosition` | name (string) |
| `playerButton` | name (string), on (bool) |
| `nowPlayingLayout` | name (string) |
| `font` | name (string) |
| `textSize` | name (string) |
| `corners` | name (string) |
| `serviceBadgeStyle` | name (string) |
| `appIconStyle` | name (string) |
| `timeDisplay` | name (string) |
| `skipNonMusic` | on (bool) |
| `noctoriumEngine` | on (bool) |
| `noctoriumPlayer` | on (bool) |
| `youtubeHistory` | on (bool) |
| `playLinksFromSearch` | on (bool) |
| `discord` | on (bool) |
| `animations` | on (bool) |
| `exportFolder` | path (string) |
| `sleep` | how (string), minutes (int) |
| `speed` | value (float) |
| `autoplay` | on (bool) |
| `autoplayFrom` | source (string) |
| `avoidRecent` | on (bool) |
| `keepQueue` | on (bool) |
| `sleepFade` | seconds (int) |
| `crossfade` | seconds (int) |
| `radioMix` | percent (int) |
| `voiceDown` | percent (int) |
| `songCache` | on (bool) |
| `songCacheSize` | mb (int) |
| `songCacheClear` |  |
| `radio` | track (track) |
| `artistRadio` | name (string) |
| `moodRadio` | mood (string) |
| `notForRadio` | track (track) |
| `hybridSearch` | provider (string), on (bool) |
| `connect` | on (bool) |
| `renameDevice` | name (string) |
| `playOn` | id (string) |
| `bringBack` |  |
| `stopControlling` |  |
| `startRoom` |  |
| `joinRoom` | code (string) |
| `leaveRoom` |  |
| `roomForEveryone` | on (bool) |
| `roomParty` | on (bool) |
| `checkUpdates` |  |
| `showWindow` | `page`? (a Destination's name, e.g. `settings`, or `year` for the year in review): brings up the desktop app's own window there; refused by `noctorium web` |
| `phoneSignIn` |  |
| `cancelSignIn` |  |
| `cookies` | service (string), text (string) |
| `copyDesktop` | service (string) |
| `signOut` | service (string) |
| `channels` |  |
| `channel` | pageId (string), name (string), authUser (int), photoUrl (string) |
| `soundCloudUsername` | name (string) |
| `bandcampUsername` | name (string) |
| `bandcampGenres` | genres (string) |
| `spotify` |  |
| `spotifyPremium` |  |
| `spotifyPlayback` | onSpotify (bool) |
| `spotifyDevices` |  |
| `spotifyDevice` | id (string) |
| `spotifyPublicAdd` | link (string) |
| `spotifyPublicRemove` | id (string) |
| `appleMusicSignIn` | text (string) |
| `appleMusicDeveloperToken` | token (string) |
| `deezerProfile` | profile (string) |
| `tidalApp` | clientId (string), secret (string) |
| `tidal` |  |
| `lastfm` |  |
| `lastfmFinish` |  |
| `librefm` |  |
| `librefmFinish` |  |
| `listenbrainz` | token (string) |
| `noctoriumLogIn` | email (string), password (string) |
| `noctoriumBrowserSignIn` |  |
| `noctoriumBrowserSignInCancel` |  |
| `noctoriumVerify` | totp (string), telegram (string), backup (string) |
| `noctoriumTelegramCode` |  |
| `noctoriumProfile` | action (string) |
| `peopleSearch` | query (string) |
| `peopleList` | list (string) |
| `personOpen` | username (string) |
| `personClose` |  |
| `personFollow`, `personRemove` | username (string), type (string) |
| `noctoriumAvatar` | jpegBase64 (string) |
| `settingsButton` | placement (string) |
| `noctoriumVerifyCancel` |  |
| `noctoriumSignUp` | email (string), password (string), name (string) |
| `diagnostics` | key (string), index (int) |
