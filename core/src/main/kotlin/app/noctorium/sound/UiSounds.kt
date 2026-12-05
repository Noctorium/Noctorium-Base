package app.noctorium.sound

import app.noctorium.settings.UiSoundPack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** What a button can sound for. */
enum class UiSound { CLICK, TOGGLE, LIKE, QUEUE, ERROR, STARTUP }

/**
 * The buttons' sounds, made in code rather than kept as files: a few notes each, of sine, square or noise, under a
 * quick fade. A clip is mono at [SAMPLE_RATE], each sample from -1 to 1; [pcm16] turns one into what a sound card takes.
 */
object UiSounds {
    const val SAMPLE_RATE = 44_100

    private enum class Wave { SINE, SQUARE, NOISE }

    /** One note: [hz] for [ms], starting [atMs] in, at [level]; [decay] is how quickly it fades (higher, sooner). */
    private data class Note(val hz: Double, val ms: Int, val atMs: Int = 0, val level: Double = .5, val wave: Wave = Wave.SINE, val decay: Double = 8.0)

    fun clip(pack: UiSoundPack, sound: UiSound): FloatArray {
        val notes = notes(pack, sound)
        if (notes.isEmpty()) return FloatArray(0)
        val length = notes.maxOf { it.atMs + it.ms } * SAMPLE_RATE / 1000
        val out = FloatArray(length)
        var noise = 0x2545F491L
        for (note in notes) {
            val start = note.atMs * SAMPLE_RATE / 1000
            val count = note.ms * SAMPLE_RATE / 1000
            for (i in 0 until count) {
                val t = i.toDouble() / SAMPLE_RATE
                val phase = (note.hz * t) % 1.0
                val wave = when (note.wave) {
                    Wave.SINE -> sin(2 * PI * phase)
                    Wave.SQUARE -> if (phase < .5) .6 else -.6
                    Wave.NOISE -> { noise = noise xor (noise shl 13); noise = noise xor (noise ushr 7); noise = noise xor (noise shl 17); (noise and 0xFFFF) / 32768.0 - 1.0 }
                }
                // A 2 ms rise keeps it from clicking, then the fade.
                val envelope = (i / (SAMPLE_RATE * .002)).coerceAtMost(1.0) * exp(-note.decay * t / (note.ms / 1000.0))
                out[start + i] += (wave * envelope * note.level).toFloat()
            }
        }
        val peak = out.maxOf { kotlin.math.abs(it) }
        if (peak > .95f) for (i in out.indices) out[i] *= .95f / peak
        return out
    }

    /** [clip] at [volume] (out of a hundred) as 16-bit little-endian samples. */
    fun pcm16(clip: FloatArray, volume: Int): ByteArray {
        val gain = volume.coerceIn(0, 100) / 100f
        val bytes = ByteArray(clip.size * 2)
        for (i in clip.indices) {
            val s = (clip[i] * gain * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            bytes[2 * i] = s.toByte()
            bytes[2 * i + 1] = (s shr 8).toByte()
        }
        return bytes
    }

    private fun notes(pack: UiSoundPack, sound: UiSound): List<Note> = when (pack) {
        UiSoundPack.NONE -> emptyList()
        UiSoundPack.SOFT -> when (sound) {
            UiSound.CLICK -> listOf(Note(1320.0, 45, level = .3, decay = 6.0))
            UiSound.TOGGLE -> listOf(Note(880.0, 60, level = .3), Note(1175.0, 70, atMs = 40, level = .25))
            UiSound.LIKE -> listOf(Note(1047.0, 120, level = .3), Note(1319.0, 160, atMs = 70, level = .3), Note(1568.0, 220, atMs = 140, level = .25))
            UiSound.QUEUE -> listOf(Note(784.0, 90, level = .3), Note(1047.0, 120, atMs = 60, level = .25))
            UiSound.ERROR -> listOf(Note(392.0, 140, level = .35), Note(330.0, 180, atMs = 110, level = .35))
            UiSound.STARTUP -> listOf(Note(523.0, 400, level = .25, decay = 4.0), Note(659.0, 400, atMs = 120, level = .25, decay = 4.0), Note(784.0, 600, atMs = 240, level = .25, decay = 4.0))
        }
        UiSoundPack.RETRO -> when (sound) {
            UiSound.CLICK -> listOf(Note(1760.0, 30, level = .2, wave = Wave.SQUARE, decay = 3.0))
            UiSound.TOGGLE -> listOf(Note(988.0, 40, level = .2, wave = Wave.SQUARE, decay = 2.0), Note(1319.0, 50, atMs = 40, level = .2, wave = Wave.SQUARE, decay = 2.0))
            UiSound.LIKE -> listOf(988.0, 1319.0, 1760.0, 2637.0).mapIndexed { i, hz -> Note(hz, 60, atMs = i * 50, level = .18, wave = Wave.SQUARE, decay = 2.0) }
            UiSound.QUEUE -> listOf(Note(660.0, 50, level = .2, wave = Wave.SQUARE, decay = 2.0), Note(990.0, 70, atMs = 50, level = .2, wave = Wave.SQUARE, decay = 2.0))
            UiSound.ERROR -> listOf(Note(196.0, 200, level = .22, wave = Wave.SQUARE, decay = 2.0))
            UiSound.STARTUP -> listOf(523.0, 659.0, 784.0, 1047.0).mapIndexed { i, hz -> Note(hz, 110, atMs = i * 90, level = .18, wave = Wave.SQUARE, decay = 1.5) }
        }
        UiSoundPack.TYPEWRITER -> when (sound) {
            UiSound.CLICK -> listOf(Note(0.0, 25, level = .35, wave = Wave.NOISE, decay = 10.0), Note(180.0, 25, level = .3, decay = 10.0))
            UiSound.TOGGLE -> listOf(Note(0.0, 25, level = .35, wave = Wave.NOISE, decay = 10.0), Note(0.0, 30, atMs = 60, level = .3, wave = Wave.NOISE, decay = 10.0))
            UiSound.LIKE, UiSound.STARTUP -> listOf(Note(0.0, 25, level = .3, wave = Wave.NOISE, decay = 10.0), Note(2093.0, 500, atMs = 40, level = .3, decay = 5.0))
            UiSound.QUEUE -> listOf(Note(0.0, 60, level = .3, wave = Wave.NOISE, decay = 4.0), Note(220.0, 60, level = .2, decay = 6.0))
            UiSound.ERROR -> listOf(Note(0.0, 25, level = .35, wave = Wave.NOISE, decay = 10.0), Note(0.0, 25, atMs = 70, level = .35, wave = Wave.NOISE, decay = 10.0), Note(0.0, 25, atMs = 140, level = .35, wave = Wave.NOISE, decay = 10.0))
        }
    }
}
