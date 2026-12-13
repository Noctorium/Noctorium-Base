package app.noctorium.playback

import app.noctorium.domain.ProviderType
import app.noctorium.domain.Track
import java.nio.file.Files
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SongLevelsTest {
    private fun song(id: String) = Track(provider = ProviderType.YOUTUBE_MUSIC, id = id, title = id, artists = emptyList(), sourceUrl = "https://music.youtube.com/watch?v=$id")

    @Test
    fun `a song is brought to the target and never clipped`() {
        assertEquals(-6.0, SongLevels.gainDb(SongLevels.Level(-8.0, 0.0)))
        assertEquals(6.0, SongLevels.gainDb(SongLevels.Level(-30.0, -20.0)), "at most six up")
        assertEquals(1.0, SongLevels.gainDb(SongLevels.Level(-18.0, -2.0)), "no further up than its loudest sample allows")
        assertEquals(0.0, SongLevels.gainDb(SongLevels.Level(-18.0, 0.5)))
        assertEquals(-12.0, SongLevels.gainDb(SongLevels.Level(0.0, 0.0)), "at most twelve down")
        assertEquals(0.0, SongLevels.gainDb(null), "a song not measured plays as it is")
    }

    @Test
    fun `levels are kept across a restart`() {
        val file = Files.createTempDirectory("levels").resolve("song-levels.json")
        SongLevels { file }.remember(song("a"), SongLevels.Level(-9.5, -0.3))
        SongLevels { file }.remember(song("quiet"), SongLevels.Level(Loudness.SILENCE, -90.0))
        val again = SongLevels { file }
        assertEquals(SongLevels.Level(-9.5, -0.3), again.level(song("a")))
        assertNull(again.level(song("quiet")), "silence is not a level")
    }

    @Test
    fun `the summary is read from mpv's log`() {
        val log = """
            [  59.522][v][ffmpeg] Summary:
            [  59.522][v][ffmpeg]   Integrated loudness:
            [  59.522][v][ffmpeg]     I:         -33.8 LUFS
            [  59.522][v][ffmpeg]     Threshold: -43.8 LUFS
            [  59.522][v][ffmpeg]   True peak:
            [  59.522][v][ffmpeg]     Peak:      -29.5 dBFS
        """.trimIndent().lines()
        assertEquals(SongLevels.Level(-33.8, -29.5), SongLevels.fromEbur128(log))
        assertNull(SongLevels.fromEbur128(listOf("nothing measured")))
    }

    @Test
    fun `measured a buffer at a time, a song comes out as measured whole`() {
        val rate = 48_000
        val samples = FloatArray(rate * 2 * 3) { i -> (0.25 * sin(2 * PI * 1_000 * (i / 2) / rate)).toFloat() }
        val whole = Loudness.integrated(samples, 2, rate)
        val meter = Loudness.Meter(2, rate)
        var at = 0
        while (at < samples.size) {
            val frames = minOf(1_237, (samples.size - at) / 2)
            meter.add(samples, at, frames)
            at += frames * 2
        }
        assertEquals(whole, meter.integrated(), 1e-9)
        assertTrue(abs(meter.peak - (-12.04)) < 0.05, "a quarter of full scale is -12 dBFS: ${meter.peak}")
    }
}
