package app.noctorium.playback

import app.noctorium.settings.Equalizer
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.log10

/** What an engine can tell about the sound it is playing: a spectrum, the channels' levels, or nothing. */
enum class AudioAnalysisKind { NONE, LEVELS, SPECTRUM }

/**
 * One look at the sound, measured from the audio itself: never a pattern standing in for it.
 *
 * Every value is from 0 to 1, decibels mapped by [Visualiser.level] so that every player draws the same sound
 * at the same height. [bands] are the spectrum, low to high, at [Visualiser.BAND_CENTRES_HZ] -- empty where the
 * engine can only see levels; [peaks] and [rms] are each channel's, left first -- empty where it cannot see
 * those either.
 */
data class AudioAnalysis(
    val bands: List<Float> = emptyList(),
    val peaks: List<Float> = emptyList(),
    val rms: List<Float> = emptyList(),
) {
    /** What this frame holds, which can be less than the engine's best: mpv has bands for mono and stereo only. */
    val kind: AudioAnalysisKind
        get() = when {
            bands.isNotEmpty() -> AudioAnalysisKind.SPECTRUM
            peaks.isNotEmpty() || rms.isNotEmpty() -> AudioAnalysisKind.LEVELS
            else -> AudioAnalysisKind.NONE
        }
}

/**
 * The numbers a visualiser is drawn from, the same on every player.
 *
 * Ten bands, an octave each, centred where the equaliser's ten are, so the bars and the equaliser's sliders
 * talk about the same parts of the sound: mpv splits the audio at [BAND_EDGES_HZ] with a crossover and
 * measures each band's RMS; a player with an FFT adds up the bins between the same edges ([bandLevels]).
 */
object Visualiser {
    /** How often a playing engine says what the sound is doing. Enough for movement to read as movement. */
    const val FRAMES_PER_SECOND = 30

    /** The time between two of those. */
    const val FRAME_MS = 1_000L / FRAMES_PER_SECOND

    /** The quietest level drawn above nothing, in dBFS. Each band of real music sits well above it. */
    const val FLOOR_DB = -60f

    /** The bands' centres: the equaliser's. */
    val BAND_CENTRES_HZ: List<Int> = Equalizer.BANDS_HZ

    /** Where one band ends and the next begins: half an octave either side of each centre. */
    val BAND_EDGES_HZ: List<Int> = listOf(44, 88, 177, 354, 707, 1_414, 2_828, 5_657, 11_314)

    /** How many bands a spectrum has. */
    val BAND_COUNT: Int get() = BAND_CENTRES_HZ.size

    /** [decibels] (dBFS) as a height from 0 to 1: [FLOOR_DB] and anything quieter is 0, full scale is 1. */
    fun level(decibels: Float): Float =
        if (decibels.isNaN()) 0f else ((decibels - FLOOR_DB) / -FLOOR_DB).coerceIn(0f, 1f)

    /** The band [hz] falls in, from 0 for the lowest. */
    fun bandOf(hz: Float): Int = BAND_EDGES_HZ.indexOfFirst { hz < it }.let { if (it < 0) BAND_COUNT - 1 else it }

    /**
     * Band levels from a spectrum, for a player that has one -- an FFT of the samples on a phone, a browser's
     * AnalyserNode -- measured the way mpv's bands are, so the bars stand at the same heights everywhere.
     *
     * [binMeanSquare] is each bin's share of the signal's mean square, normalised so that the bins of a signal
     * add up to its mean square: for an N-point FFT of real samples with window w, 2·|X[k]|² / (N·Σw²) for the
     * bins between DC and Nyquist. [binHz] is the width of a bin, the sample rate over N. Each band is the
     * decibels of what its bins add up to -- its RMS -- through [level]. Bin 0, the DC, belongs to no band.
     */
    fun bandLevels(binMeanSquare: FloatArray, binHz: Float): List<Float> {
        val sums = DoubleArray(BAND_COUNT)
        for (k in 1 until binMeanSquare.size) {
            val power = binMeanSquare[k]
            if (power.isNaN() || power <= 0f) continue
            sums[bandOf(k * binHz)] += power.toDouble()
        }
        return sums.map { sum -> if (sum <= 0.0) 0f else level((10 * log10(sum)).toFloat()) }
    }
}

/**
 * The visualiser as it moves on screen, the same on every player: [bars] spread smoothly from the ten measured bands,
 * rising quickly but eased so a frame's jitter does not flicker, falling under gravity, with a cap held a moment over
 * each at the highest it reached. [step] it once per screen frame with the latest measurement.
 */
class VisualiserMotion(val barCount: Int = DEFAULT_BARS, channels: Int = 2) {
    val bars = FloatArray(barCount)
    val caps = FloatArray(barCount)
    val rms = FloatArray(channels)
    val peaks = FloatArray(channels)
    private val falling = FloatArray(barCount)
    private val capFalling = FloatArray(barCount)
    private val capHeld = FloatArray(barCount)
    private val levelFalling = FloatArray(channels * 2)

    /** Whether everything has come to rest at nothing, so a screen can stop drawing frames until the sound returns. */
    val silent: Boolean get() = bars.all { it <= 0f } && caps.all { it <= 0f } && rms.all { it <= 0f } && peaks.all { it <= 0f }

    /** Moves on by [seconds] towards [frame]; without [moving] (animations off) everything stands where the frame says. */
    fun step(frame: AudioAnalysis?, seconds: Float, moving: Boolean = true) {
        val wanted = spread(frame?.bands.orEmpty(), barCount)
        val dt = seconds.coerceIn(0f, .1f)
        val rise = 1f - exp(-RISE_PER_SECOND * dt)
        for (i in 0 until barCount) {
            bars[i] = if (!moving) wanted[i] else ease(bars[i], wanted[i], rise, dt, falling, i)
            if (!moving || bars[i] >= caps[i]) {
                caps[i] = bars[i]
                capHeld[i] = 0f
                capFalling[i] = 0f
            } else if (capHeld[i] < CAP_HOLD_SECONDS) {
                capHeld[i] += dt
            } else {
                capFalling[i] += CAP_GRAVITY * dt
                caps[i] = (caps[i] - capFalling[i] * dt).coerceAtLeast(bars[i])
            }
        }
        for (c in rms.indices) {
            val r = frame?.rms?.getOrNull(c) ?: frame?.rms?.firstOrNull() ?: 0f
            val p = frame?.peaks?.getOrNull(c) ?: frame?.peaks?.firstOrNull() ?: 0f
            rms[c] = if (!moving) r else ease(rms[c], r, rise, dt, levelFalling, c * 2)
            peaks[c] = if (!moving) p else ease(peaks[c], p, 1f, dt, levelFalling, c * 2 + 1)
        }
    }

    /** Up eased by [rise], down under gravity, whose speed [speeds] keeps from frame to frame. */
    private fun ease(shown: Float, wanted: Float, rise: Float, dt: Float, speeds: FloatArray, at: Int): Float {
        if (wanted >= shown) {
            speeds[at] = 0f
            return shown + (wanted - shown) * rise
        }
        speeds[at] += GRAVITY * dt
        return (shown - speeds[at] * dt).coerceAtLeast(wanted)
    }

    companion object {
        /** Enough bars to read as a spectrum rather than as ten blocks, few enough to stay bars on a phone. */
        const val DEFAULT_BARS = 48

        /** How quickly a bar closes on a louder frame: most of the way in a frame and a half at 60 a second. */
        const val RISE_PER_SECOND = 38f

        /** How a bar falls once the sound under it drops, in heights a second each second: all the way in about half a second. */
        const val GRAVITY = 7f

        /** How long a cap stays at a peak before it falls, and how it falls then. */
        const val CAP_HOLD_SECONDS = .45f
        const val CAP_GRAVITY = 2.2f

        /**
         * The treble's lift, in height per band: music is quieter the higher it goes, about 3 dB an octave, which
         * would leave the right of every spectrum all but empty. Each octave band is lifted by those 3 dB.
         */
        const val TILT_PER_BAND = 3f / -Visualiser.FLOOR_DB

        /**
         * The measured [bands] as [count] heights, low to high: a smooth curve through them (Catmull-Rom, so it
         * passes through each band's own height), with the treble lifted by [TILT_PER_BAND]. Nothing for no bands.
         */
        fun spread(bands: List<Float>, count: Int): FloatArray {
            val out = FloatArray(count)
            if (bands.isEmpty() || count <= 0) return out
            val tilted = FloatArray(bands.size) { i -> if (bands[i] <= 0f) 0f else (bands[i] + TILT_PER_BAND * i).coerceIn(0f, 1f) }
            if (tilted.size == 1 || count == 1) return out.apply { fill(tilted.average().toFloat()) }
            val last = tilted.size - 1
            fun at(i: Int) = tilted[i.coerceIn(0, last)]
            for (j in 0 until count) {
                val x = j * last.toFloat() / (count - 1)
                val i = floor(x).toInt().coerceAtMost(last - 1)
                val t = x - i
                val (p0, p1, p2, p3) = listOf(at(i - 1), at(i), at(i + 1), at(i + 2))
                val y = .5f * (2 * p1 + (-p0 + p2) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t * t + (-p0 + 3 * p1 - 3 * p2 + p3) * t * t * t)
                out[j] = y.coerceIn(0f, 1f)
            }
            return out
        }
    }
}