package app.noctorium.spotify

import app.noctorium.settings.NoctoriumPreferences

/**
 * The Spotify app Noctorium signs in through.
 *
 * Noctorium has none of its own any more: [BUILT_IN_CLIENT_ID] is the place for one, and it is empty. The listener
 * registers one, and its client id saved in the settings is used. A client id names an application and authorises
 * nothing -- the PKCE flow in [SpotifyAuth] is the one Spotify made for programs that cannot keep a secret.
 * NOCTORIUM_SPOTIFY_CLIENT_ID points a build at another app without touching anybody's settings.
 */
object SpotifyApplication {
    const val BUILT_IN_CLIENT_ID = ""

    /** The client id in force: the listener's own when one is saved, otherwise this build's; blank for none. */
    fun clientId(own: String): String =
        own.trim().takeIf(String::isNotBlank)
            ?: System.getenv("NOCTORIUM_SPOTIFY_CLIENT_ID")?.trim()?.takeIf(String::isNotBlank)
            ?: BUILT_IN_CLIENT_ID
}

/** Whether the listener signs in through a Spotify app of their own rather than Noctorium's. */
val NoctoriumPreferences.usesOwnSpotifyApp: Boolean get() = spotifyClientId.isNotBlank()
