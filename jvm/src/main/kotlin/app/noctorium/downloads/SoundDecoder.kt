package app.noctorium.downloads

import app.noctorium.playback.BackendLocator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

/**
 * A sound file as Song Find hears it: its first twelve seconds at 16 kHz in one channel, decoded by the mpv that
 * plays everything else. For `AppState.soundDecoder`, so a TikTok sound nobody has named can be put to Shazam.
 */
object SoundDecoder {
    suspend fun decode(file: Path, mpv: Path? = BackendLocator.mpv()): ShortArray? = withContext(Dispatchers.IO) {
        val player = mpv ?: return@withContext null
        val raw = Files.createTempFile("noctorium-sound", ".raw")
        try {
            val process = ProcessBuilder(
                player.toString(), "--no-config", "--no-video", "--really-quiet", "--length=12",
                "--audio-samplerate=16000", "--audio-channels=mono", "--of=s16le", "--oac=pcm_s16le", "--o=$raw", "--", file.toString(),
            ).redirectErrorStream(true).start()
            process.inputStream.use { it.readAllBytes() }
            if (!process.waitFor(60, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                return@withContext null
            }
            val bytes = Files.readAllBytes(raw)
            if (process.exitValue() != 0 || bytes.size < 2) return@withContext null
            ShortArray(bytes.size / 2).also { ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(it) }
        } finally {
            Files.deleteIfExists(raw)
        }
    }
}
