package app.noctorium.social

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertTrue

/** YouTube Music's song search, given a line of a song rather than its name: only with -Dnoctorium.live=true. */
class LyricsSearchLiveCheck {
    @Test
    fun `a line of lyrics finds its song`() {
        if (System.getProperty("noctorium.live") != "true") return
        val found = runBlocking {
            val keys = InnertubeKeyProvider().keys() ?: error("no YouTube Music keys")
            YouTubeMusicClient().searchSongs("waiting in a car waiting for a ride in the dark", 5, YouTubeSession(keys, null))
        }
        found.forEach { println("${it.title} - ${it.artistLine}") }
        assertTrue(found.any { it.title.contains("Midnight City", ignoreCase = true) }, "Midnight City among $found")
    }
}
