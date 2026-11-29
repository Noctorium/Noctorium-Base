package app.noctorium.playback

import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A yt-dlp found on PATH, five months old, had every YouTube song answered 403. Its version is its release
 * date, and that is how its age is told -- not by the file's date, which is when it was copied.
 */
class YtDlpAgeTest {
    private val now = Instant.parse("2026-11-29T12:00:00Z").toEpochMilli()

    @Test
    fun `a release's version is its date`() {
        val age = ytDlpReleaseAgeMillis("2026.07.04\n", now)!!
        assertEquals(148, TimeUnit.MILLISECONDS.toDays(age))
        assertTrue(age > TimeUnit.DAYS.toMillis(PlaybackToolInstaller.YT_DLP_MAX_AGE_DAYS))
    }

    @Test
    fun `a nightly's version is its date too`() {
        assertEquals(6, TimeUnit.MILLISECONDS.toDays(ytDlpReleaseAgeMillis("2026.11.23.232425", now)!!))
    }

    @Test
    fun `anything that is not a date says nothing`() {
        assertNull(ytDlpReleaseAgeMillis("", now))
        assertNull(ytDlpReleaseAgeMillis("yt-dlp: command not found", now))
        assertNull(ytDlpReleaseAgeMillis("2026.13.40", now))
    }
}
