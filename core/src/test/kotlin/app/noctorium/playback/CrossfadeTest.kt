package app.noctorium.playback

import app.noctorium.domain.ProviderType
import app.noctorium.domain.Track
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CrossfadeTest {
    private val song = Track(provider = ProviderType.YOUTUBE_MUSIC, id = "a", title = "A", artists = emptyList(), sourceUrl = "https://music.youtube.com/watch?v=a")
    private fun at(positionMs: Long, durationMs: Long = 200_000, status: PlaybackStatus = PlaybackStatus.PLAYING) =
        PlaybackState(status = status, track = song, positionMs = positionMs, durationMs = durationMs)

    private fun go(state: PlaybackState, seconds: Int = 5, hasNext: Boolean = true, inAlbum: Boolean = false, repeatOne: Boolean = false) =
        Crossfade.startNextNow(state, seconds, hasNext, inAlbum, repeatOne)

    @Test
    fun `starts the next song the fade's length before the end`() {
        assertFalse(go(at(194_999)))
        assertTrue(go(at(195_000)))
    }

    @Test
    fun `off, nothing next, an album, repeat-one, paused or a short song never fade`() {
        assertFalse(go(at(199_000), seconds = 0))
        assertFalse(go(at(199_000), hasNext = false))
        assertFalse(go(at(199_000), inAlbum = true))
        assertFalse(go(at(199_000), repeatOne = true))
        assertFalse(go(at(199_000, status = PlaybackStatus.PAUSED)))
        assertFalse(go(at(14_000, durationMs = 14_000)))
        assertFalse(go(at(5_000, durationMs = 0)))
    }
}
