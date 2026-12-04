package app.noctorium.songfind

import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.Test
import kotlin.test.assertNotNull

/**
 * Shazam itself, asked about a real recording: only with -Dnoctorium.live=true and NOCTORIUM_SONGFIND_CLIP, raw
 * 16 kHz mono 16-bit samples of a known song (mpv's `--ao=pcm --ao-pcm-waveheader=no` writes one).
 */
class ShazamLiveCheck {
    @Test
    fun `Shazam knows a real song from its fingerprint`() {
        if (System.getProperty("noctorium.live") != "true") return
        val clip = System.getenv("NOCTORIUM_SONGFIND_CLIP")?.let(::File)?.takeIf(File::isFile) ?: return
        val bytes = ByteBuffer.wrap(clip.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        val samples = ShortArray(bytes.remaining() / 2) { bytes.getShort() }
        val song = runBlocking { Shazam().identify(samples) }
        println("Shazam heard: $song")
        assertNotNull(song, "Shazam knew the song")
    }
}
