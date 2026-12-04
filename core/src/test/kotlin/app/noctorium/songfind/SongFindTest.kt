package app.noctorium.songfind

import app.noctorium.net.Http
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SongFindTest {
    /** A chord that moves, so there are peaks in more than one place and time (the same tune Song Find tests with). */
    private fun tune(seconds: Int): ShortArray {
        val notes = floatArrayOf(440f, 554.37f, 659.25f, 880f, 1174.66f, 2349.3f, 4186f)
        return ShortArray(16_000 * seconds) { i ->
            val t = i / 16_000f
            val step = (t * 4).toInt()
            var v = 0.0
            notes.forEachIndexed { n, f -> if ((step + n) % 3 != 0) v += sin(2 * PI * f * t) / notes.size }
            (v * 20_000).toInt().toShort()
        }
    }

    @Test
    fun `silence has no peaks`() {
        val signature = ShazamSignature.of(ShortArray(16_000 * 5))
        assertEquals(0, signature.peakCount)
        assertEquals(16_000 * 5, signature.samples)
    }

    @Test
    fun `a tune has peaks in its bands, in order`() {
        val signature = ShazamSignature.of(tune(6))
        assertTrue(signature.peakCount > 20, "${signature.peakCount}")
        assertTrue(signature.bands.count { it.isNotEmpty() } >= 3)
        signature.bands.forEach { band -> assertTrue(band.zipWithNext().all { (a, b) -> a.pass <= b.pass }) }
    }

    @Test
    fun `the binary is shaped as Shazam reads it`() {
        val bytes = ShazamSignature.of(tune(4)).encode()
        val words = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(0xcafe2580.toInt(), words.getInt(0))
        assertEquals(0x94119c00.toInt(), words.getInt(12))
        assertEquals(bytes.size - 48, words.getInt(8))
        assertEquals(words.getInt(8), words.getInt(52))
        assertEquals(CRC32().apply { update(bytes, 8, bytes.size - 8) }.value.toInt(), words.getInt(4))
        assertEquals(0, bytes.size % 4)
        assertTrue(ShazamSignature.of(tune(4)).uri().startsWith("data:audio/vnd.shazam.sig;base64,"))
    }

    @Test
    fun `only twelve seconds are used`() {
        val signature = ShazamSignature.of(ShortArray(16_000 * 30))
        assertEquals(16_000 * 12, signature.samples)
        assertEquals(12_000, signature.milliseconds)
    }

    @Test
    fun `the FFT finds a tone in its bin`() {
        val re = DoubleArray(64) { sin(2 * PI * 5 * it / 64) }
        val im = DoubleArray(64)
        Fft.transform(re, im)
        val power = DoubleArray(33) { re[it] * re[it] + im[it] * im[it] }
        assertEquals(5, power.indices.maxBy { power[it] })
        assertEquals(32.0, kotlin.math.sqrt(power[5]), 1e-9)
    }

    @Test
    fun `an answer with a match is read`() {
        val reply = Json.parseToJsonElement(
            """{"matches":[{"id":"1"}],"track":{"title":"Midnight City","subtitle":"M83",
            "url":"https://www.shazam.com/track/54474034/midnight-city","isrc":"FR6V81141061",
            "images":{"coverart":"https://is1.example/400.jpg","coverarthq":"https://is1.example/800.jpg"},
            "sections":[{"type":"SONG","metadata":[{"title":"Album","text":"Hurry Up, We're Dreaming"},{"title":"Released","text":"2011"}]}],
            "hub":{"options":[{"actions":[{"uri":"https://music.apple.com/us/album/x?i=1"}]}],
            "providers":[{"actions":[{"uri":"spotify:search:x"},{"uri":"spotify:track:6GyFP1nfCDB8lbD2bG0Hq9"}]}]}}}""",
        ).jsonObject
        val song = Shazam.read(reply)!!
        assertEquals("Midnight City", song.title)
        assertEquals("M83", song.artist)
        assertEquals("Hurry Up, We're Dreaming", song.album)
        assertEquals("2011", song.year)
        assertEquals("https://is1.example/800.jpg", song.cover)
        assertEquals("https://open.spotify.com/track/6GyFP1nfCDB8lbD2bG0Hq9", song.spotify)
        assertEquals("M83 Midnight City", song.query)
        assertTrue(song.appleMusic!!.startsWith("https://music.apple.com/"))
    }

    @Test
    fun `an answer without a match is nothing`() {
        assertNull(Shazam.read(Json.parseToJsonElement("""{"matches":[],"retryms":12000}""").jsonObject))
        assertNull(Shazam.read(Json.parseToJsonElement("{}").jsonObject))
    }

    @Test
    fun `listening asks at four, eight and twelve seconds, and stops at the first song`() = runTest {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"matches":[]}"""))
            server.enqueue(MockResponse().setBody("""{"matches":[{"id":"1"}],"track":{"title":"Found","subtitle":"Someone"}}"""))
            val sound = tune(12)
            var at = 0
            var closed = false
            val source = object : ListeningSource {
                override suspend fun read(into: ShortArray, offset: Int, count: Int): Int {
                    val n = minOf(count, 1_000, sound.size - at)
                    if (n <= 0) return -1
                    System.arraycopy(sound, at, into, offset, n)
                    at += n
                    return n
                }
                override fun close() { closed = true }
            }
            val song = Shazam(Http(), server.url("/").toString().trimEnd('/')).listen(source)
            assertEquals("Found", song?.title)
            assertEquals(2, server.requestCount)
            assertEquals(16_000 * 8, at, "stopped listening once the song was found")
            assertTrue(closed)
            val asked = server.takeRequest()
            assertTrue(asked.path!!.startsWith("/discovery/v5/en/US/android/-/tag/"))
            assertTrue(asked.body.readUtf8().contains("data:audio/vnd.shazam.sig;base64,"))
        }
    }
}
