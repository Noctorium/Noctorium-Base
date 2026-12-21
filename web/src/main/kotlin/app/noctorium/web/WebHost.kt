package app.noctorium.web

import app.noctorium.playback.YtDlpService

/**
 * What the program serving the web player gives it: the terminal player (`noctorium web`) or the desktop app,
 * which serves it to the front-ends it opens.
 */
interface WebHost {
    /** The backend the browser's audio is fetched through. */
    val backend: YtDlpService

    /** This program's version, as the page's Settings shows it. */
    val version: String

    /** The desktop app, serving its front-ends: the page takes the app's own layout. The terminal player's is false. */
    val desktopApp: Boolean get() = false

    /** The desktop app's sign-ins, offered to copy: none (`DesktopSessions { null }`) in the desktop app itself. */
    val desktopSignIn: DesktopSessions

    /** Calls [listener] with each link the app opens and text it copies, so every open page does the same. */
    fun watchNotices(listener: (WebNotice) -> Unit)

    /**
     * The page's "Check for updates": looks, installs what it finds where this program can, and says what came
     * of it as [say] (text, and whether it failed).
     */
    suspend fun checkForUpdates(say: (String, Boolean) -> Unit)

    /**
     * Brings up the desktop app's own window, at [page] (a Destination's name, such as "settings") when given, for
     * what a front-end cannot show itself. False where there is no such window: the terminal player.
     */
    fun showWindow(page: String?): Boolean = false
}

/** What the app asked its platform to do that an open page does for it. */
sealed interface WebNotice {
    data class OpenLink(val url: String) : WebNotice
    data class Copied(val text: String) : WebNotice
}

/** Help texts the page shows beside some services' sign-ins. Shared with the terminal player's Settings. */
object ServiceHelp {

    /**
     * How Apple Music is signed in to from a terminal, which has no browser to show Apple's page in: shown here, by
     * `noctorium login applemusic`, and on the web.
     */
    val APPLE_MUSIC_HOW = listOf(
        "A terminal cannot show Apple's sign-in page, so the sign-in comes from a browser that can: sign in at " +
            "music.apple.com there, and Apple's web player keeps your Apple Music token in its media-user-token cookie.",
        "Open the browser's developer tools on music.apple.com and find its cookies (under Application in Chrome and " +
            "Edge, Storage in Firefox and Safari), then copy the value of media-user-token. A request's whole Cookie: " +
            "line, from the Network tab, does as well. It stays on this computer, in its credential store.",
        "Search, albums and links work without signing in; signing in adds your playlists and songs to the library, " +
            "and Home's rows from Apple Music.",
    )

}
