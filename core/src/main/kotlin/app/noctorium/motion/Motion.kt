package app.noctorium.motion

import app.noctorium.settings.PageMotion
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

/** How a [Mote] is drawn: a soft glow, a small dot, or a streak running down from it. */
enum class MoteKind { GLOW, DOT, STREAK }

/**
 * One shape of a moving background, in a page's own terms: [x] and [y] from 0 to 1 across and down it, [radius] and
 * [length] as parts of its shorter side, [alpha] from 0 to 1, and [colour] as 0xAARRGGBB with the alpha left to [alpha].
 */
data class Mote(
    val x: Float,
    val y: Float,
    val radius: Float,
    val alpha: Float,
    val colour: Long,
    val kind: MoteKind,
    val length: Float = 0f,
)

/**
 * The shapes of each [PageMotion] at a moment: the same time, seed and beat always give the same shapes, so each app
 * only paints them. [beat] (0 to 1) swells them a little; [accent] and [base] are the colours to draw with (the
 * theme's accent and the cover's or the page's colour).
 */
object Motion {
    fun motes(motion: PageMotion, timeMs: Long, seed: Int = 0, beat: Float = 0f, accent: Long = 0xFF8B5CF6, base: Long = 0xFF1E1B4B): List<Mote> {
        val t = timeMs / 1000.0
        val swell = 1f + beat.coerceIn(0f, 1f) * .35f
        return when (motion) {
            PageMotion.NONE -> emptyList()
            PageMotion.AURORA -> List(5) { i ->
                val r = rand(seed, i)
                Mote(
                    x = wrap(r[0] + t * .012 * (1 + r[1])),
                    y = (.15 + .25 * r[2] + .08 * sin(t * .2 + r[3] * 2 * PI)).toFloat(),
                    radius = ((.35 + .25 * r[4]) * swell).toFloat(),
                    alpha = (.18 + .12 * (.5 + .5 * sin(t * .3 + i))).toFloat() * swell.coerceAtMost(1.2f),
                    colour = if (i % 2 == 0) accent else base,
                    kind = MoteKind.GLOW,
                )
            }
            PageMotion.DRIFT -> List(4) { i ->
                val r = rand(seed, i)
                Mote(
                    x = (.5 + .4 * sin(t * .05 * (1 + r[0]) + r[1] * 2 * PI)).toFloat(),
                    y = (.5 + .4 * sin(t * .04 * (1 + r[2]) + r[3] * 2 * PI)).toFloat(),
                    radius = ((.45 + .2 * r[4]) * swell).toFloat(),
                    alpha = .22f,
                    colour = if (i % 2 == 0) base else accent,
                    kind = MoteKind.GLOW,
                )
            }
            PageMotion.RAIN -> List(70) { i ->
                val r = rand(seed, i)
                val speed = .55 + .45 * r[1]
                Mote(
                    x = wrap(r[0] - t * .02),
                    y = wrap(r[2] + t * speed),
                    radius = .0015f,
                    alpha = (.18 + .2 * r[3]).toFloat() * swell.coerceAtMost(1.2f),
                    colour = 0xFFB8C7E0,
                    kind = MoteKind.STREAK,
                    length = (.03 + .03 * r[4]).toFloat(),
                )
            }
            PageMotion.SNOW -> List(80) { i ->
                val r = rand(seed, i)
                Mote(
                    x = wrap(r[0] + .02 * sin(t * (.4 + r[1]) + r[3] * 2 * PI)),
                    y = wrap(r[2] + t * (.025 + .035 * r[1])),
                    radius = ((.002 + .004 * r[4]) * swell).toFloat(),
                    alpha = (.45 + .4 * r[3]).toFloat(),
                    colour = 0xFFFFFFFF,
                    kind = MoteKind.DOT,
                )
            }
            PageMotion.STARS -> List(90) { i ->
                val r = rand(seed, i)
                Mote(
                    x = r[0].toFloat(),
                    y = r[2].toFloat(),
                    radius = ((.001 + .003 * r[4]) * swell).toFloat(),
                    alpha = (.25 + .65 * (.5 + .5 * sin(t * (.6 + 1.6 * r[1]) + r[3] * 2 * PI))).toFloat(),
                    colour = if (i % 9 == 0) accent else 0xFFFFFFFF,
                    kind = MoteKind.DOT,
                )
            }
        }.map { it.copy(alpha = it.alpha.coerceIn(0f, 1f)) }
    }

    private fun wrap(v: Double): Float = (v - floor(v)).toFloat()

    /** Five numbers from 0 to 1 for shape [i]: the same every time for a seed. */
    private fun rand(seed: Int, i: Int): DoubleArray {
        var s = (seed.toLong() * 0x9E3779B97F4A7C15uL.toLong()) xor (i.toLong() * 0xBF58476D1CE4E5B9uL.toLong()) xor 0x5DEECE66DL
        return DoubleArray(5) {
            s = s xor (s ushr 30); s *= -0x40a7b892e31b1a47L
            s = s xor (s ushr 27); s *= -0x6b2fb644ecceee15L
            s = s xor (s ushr 31)
            (s ushr 11).toDouble() / (1L shl 53).toDouble()
        }
    }
}
