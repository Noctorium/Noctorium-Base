package app.noctorium.social

import app.noctorium.downloads.SoundDecoder
import app.noctorium.songfind.Shazam
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * TikTok asked for real: `-Dnoctorium.live=true`, and `NOCTORIUM_TIKTOK=<a video link>` for another video than
 * TikTok's own embed example. Reads the page, keeps the sound, decodes it with mpv and puts it to Shazam.
 */
class TikTokLiveCheck {
    @Test
    fun `a real TikTok is read, its sound kept, decoded and put to Shazam`() = runBlocking {
        if (System.getProperty("noctorium.live") != "true") return@runBlocking
        val link = System.getenv("NOCTORIUM_TIKTOK") ?: "https://www.tiktok.com/@scout2015/video/6718335390845095173"
        val sound = TikTok.open(link)
        println("sound: ${sound.title} by ${sound.author}, original=${sound.original}, audio=${sound.audioUrl != null}")
        val file = TikTok.download(sound, Files.createTempDirectory("tiktok").resolve("sound.mp3"))
        assertTrue(Files.size(file) > 1000)
        // NOCTORIUM_MPV where the tools are not where an installed Noctorium keeps them.
        val mpv = System.getenv("NOCTORIUM_MPV")?.let { java.nio.file.Path.of(it) } ?: app.noctorium.playback.BackendLocator.mpv()
        val samples = SoundDecoder.decode(file, mpv)
        println("decoded: ${samples?.size} samples")
        assertTrue((samples?.size ?: 0) > 16_000)
        println("Shazam: ${Shazam().identify(samples!!)}")
    }
}
