package app.noctorium.songfind

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import java.util.zip.CRC32
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sin

/**
 * The fingerprint Shazam reads: peaks of the sound's spectrum, found and written the way its own apps do.
 *
 * The algorithm is the one SongRec (GPL-3.0, like Noctorium) worked out from Shazam's Android app, as Noctorium
 * Song Find has it in Rust and Dart: the sound at 16 kHz in one channel, a 2048-point FFT every 128 samples under a
 * Hann window, each spectrum spread over its neighbours in frequency and time, and the points that stand out from
 * everything around them kept as peaks, in four bands. Only these peaks are ever sent, never the sound.
 */
class ShazamSignature internal constructor(val samples: Int, internal val bands: List<List<Peak>>) {
    internal data class Peak(val pass: Int, val magnitude: Int, val bin: Int)

    val peakCount: Int get() = bands.sumOf { it.size }
    val milliseconds: Long get() = samples.toLong() * 1000 / SAMPLE_RATE

    /** The signature in Shazam's binary format. */
    fun encode(): ByteArray {
        val body = ByteBuffer.allocate(64 + peakCount * 10 + 64).order(ByteOrder.LITTLE_ENDIAN)
        body.putInt(0xcafe2580.toInt()) // magic
        body.putInt(0) // CRC-32 of everything after it, written last
        body.putInt(0) // size of everything after the header, written last
        body.putInt(0x94119c00.toInt()) // magic
        repeat(3) { body.putInt(0) }
        body.putInt(3 shl 27) // 16 kHz, as Shazam numbers its sample rates
        repeat(2) { body.putInt(0) }
        body.putInt(samples + (SAMPLE_RATE * 0.24f).toInt())
        body.putInt((15 shl 19) + 0x40000)
        body.putInt(0x40000000)
        body.putInt(0) // the size again, written last
        bands.forEachIndexed { band, peaks ->
            if (peaks.isEmpty()) return@forEachIndexed
            val packed = ByteBuffer.allocate(peaks.size * 10).order(ByteOrder.LITTLE_ENDIAN)
            var pass = 0
            for (peak in peaks) {
                if (peak.pass - pass >= 255) {
                    packed.put(0xff.toByte())
                    packed.putInt(peak.pass)
                    pass = peak.pass
                }
                packed.put((peak.pass - pass).toByte())
                packed.putShort(peak.magnitude.toShort())
                packed.putShort(peak.bin.toShort())
                pass = peak.pass
            }
            body.putInt(0x60030040 + band)
            body.putInt(packed.position())
            body.put(packed.array(), 0, packed.position())
            while (body.position() % 4 != 0) body.put(0)
        }
        val out = body.array().copyOf(body.position())
        val size = out.size - 48
        ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN).putInt(8, size).putInt(52, size)
        val crc = CRC32().apply { update(out, 8, out.size - 8) }.value
        ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN).putInt(4, crc.toInt())
        return out
    }

    /** As Shazam's request carries it. */
    fun uri(): String = "data:audio/vnd.shazam.sig;base64," + Base64.getEncoder().encodeToString(encode())

    companion object {
        const val SAMPLE_RATE = 16_000

        /** What Shazam needs to be sure, and no more is sent. */
        const val MAX_SECONDS = 12

        /** The signature of 16 kHz mono samples; only the first [MAX_SECONDS] are used. */
        fun of(samples: ShortArray, count: Int = samples.size): ShazamSignature {
            val generator = Generator()
            generator.feed(samples, minOf(count, SAMPLE_RATE * MAX_SECONDS))
            return generator.finish()
        }
    }

    private class Generator {
        private val window = DoubleArray(FFT_SIZE) { 0.5 - 0.5 * cos(2 * PI * (it + 1) / (FFT_SIZE + 1)) }
        private val ring = ShortArray(FFT_SIZE)
        private var ringAt = 0
        private val spectra = Array(HISTORY) { FloatArray(BINS) }
        private var spectraAt = 0
        private val spread = Array(HISTORY) { FloatArray(BINS) }
        private var spreadAt = 0
        private var spreadWritten = 0
        private val re = DoubleArray(FFT_SIZE)
        private val im = DoubleArray(FFT_SIZE)
        private var samples = 0
        private val bands = List(4) { mutableListOf<Peak>() }

        fun feed(input: ShortArray, count: Int) {
            var at = 0
            while (at + 128 <= count) {
                samples += 128
                fft(input, at)
                spreadPeaks()
                if (spreadWritten >= 46) recognisePeaks()
                at += 128
            }
        }

        fun finish() = ShazamSignature(samples, bands)

        private fun back(at: Int, by: Int) = Math.floorMod(at + by, HISTORY)

        private fun fft(input: ShortArray, from: Int) {
            System.arraycopy(input, from, ring, ringAt, 128)
            ringAt = (ringAt + 128) % FFT_SIZE
            for (i in 0 until FFT_SIZE) {
                re[i] = ring[(ringAt + i) % FFT_SIZE] * window[i]
                im[i] = 0.0
            }
            Fft.transform(re, im)
            val out = spectra[spectraAt]
            for (i in 0 until BINS) out[i] = max(((re[i] * re[i] + im[i] * im[i]) / (1 shl 17)).toFloat(), 1e-10f)
            spectraAt = (spectraAt + 1) % HISTORY
        }

        private fun spreadPeaks() {
            val next = spectra[back(spectraAt, -1)].copyOf()
            for (i in 0..BINS - 3) next[i] = max(max(next[i], next[i + 1]), next[i + 2])
            for (i in 0 until BINS) {
                for (before in intArrayOf(1, 3, 6)) {
                    val former = spread[back(spreadAt, -before)]
                    former[i] = max(former[i], next[i])
                }
            }
            spread[spreadAt] = next
            spreadAt = (spreadAt + 1) % HISTORY
            spreadWritten++
        }

        private fun loudness(v: Float) = ln(max(v, 1f / 64).toDouble()) * 1477.3 + 6144.0

        private fun recognisePeaks() {
            val minus46 = spectra[back(spectraAt, -46)]
            val minus49 = spread[back(spreadAt, -49)]
            val pass = spreadWritten - 46
            for (bin in 10..1014) {
                val here = minus46[bin]
                if (here < 1f / 64 || here < minus49[bin - 1]) continue
                var around = 0f
                for (offset in NEAR) around = max(around, minus49[bin + offset])
                if (here <= around) continue
                for (offset in EARLIER) around = max(around, spread[back(spreadAt, offset)][bin - 1])
                if (here <= around) continue

                val magnitude = loudness(here)
                val before = loudness(minus46[bin - 1])
                val after = loudness(minus46[bin + 1])
                val variation1 = magnitude * 2 - before - after
                if (variation1 <= 0) continue
                val variation2 = (after - before) * 32 / variation1
                val corrected = (bin * 64 + variation2.toInt()) and 0xffff
                val hz = corrected * (SAMPLE_RATE / 2f / 1024f / 64f)
                val band = when {
                    hz >= 250 && hz < 520 -> 0
                    hz >= 520 && hz < 1450 -> 1
                    hz >= 1450 && hz < 3500 -> 2
                    hz >= 3500 && hz <= 5500 -> 3
                    else -> continue
                }
                bands[band] += Peak(pass, magnitude.toInt().coerceIn(0, 0xffff), corrected)
            }
        }

        companion object {
            const val FFT_SIZE = 2048
            const val BINS = FFT_SIZE / 2 + 1
            const val HISTORY = 256
            val NEAR = intArrayOf(-10, -7, -4, -3, 1, 2, 5, 8)
            val EARLIER = intArrayOf(-53, -45, 165, 172, 179, 186, 193, 200, 214, 221, 228, 235, 242, 249)
        }
    }
}

/** An in-place radix-2 FFT, for the 2048 points above: small enough that a library would cost more than it saves. */
internal object Fft {
    private val tables = HashMap<Int, Pair<DoubleArray, DoubleArray>>()

    fun transform(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        require(n and (n - 1) == 0) { "a power of two" }
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) {
                re[i] = re[j].also { re[j] = re[i] }
                im[i] = im[j].also { im[j] = im[i] }
            }
        }
        val (cosines, sines) = synchronized(tables) {
            tables.getOrPut(n) { DoubleArray(n / 2) { cos(-2 * PI * it / n) } to DoubleArray(n / 2) { sin(-2 * PI * it / n) } }
        }
        var length = 2
        while (length <= n) {
            val half = length / 2
            val step = n / length
            for (start in 0 until n step length) {
                for (k in 0 until half) {
                    val wr = cosines[k * step]
                    val wi = sines[k * step]
                    val a = start + k
                    val b = a + half
                    val tr = re[b] * wr - im[b] * wi
                    val ti = re[b] * wi + im[b] * wr
                    re[b] = re[a] - tr
                    im[b] = im[a] - ti
                    re[a] += tr
                    im[a] += ti
                }
            }
            length = length shl 1
        }
    }
}
