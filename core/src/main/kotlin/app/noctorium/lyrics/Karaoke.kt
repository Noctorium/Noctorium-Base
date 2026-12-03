package app.noctorium.lyrics

/**
 * Lyrics you can sing: how much of the line being sung has been sung, so each app fills its words with the accent
 * as they come. Real word times when the lyrics have them; otherwise the line's time, from its start to the next
 * line's, spread over its words by their length.
 */
object Karaoke {
    private val word = Regex("""\S+""")

    /** How many of [line]'s characters are sung at [positionMs], the next line starting at [nextStartMs]. */
    fun sung(line: LyricLine, nextStartMs: Long?, positionMs: Long): Int {
        val start = line.startTimeMs ?: return 0
        if (positionMs < start) return 0
        val words = word.findAll(line.text).map { it.range }.toList()
        if (words.isEmpty()) return 0
        // A long pause before the next line is not sung slowly: a line takes at most a fair singing time.
        val next = nextStartMs ?: Long.MAX_VALUE
        val timed = line.wordStartsMs.takeIf { it.size == words.size }
        val end = if (timed != null) minOf(next, timed.last() + maxOf(800L, (words.last().last - words.last().first + 1) * 180L))
        else minOf(next, start + maxOf(1_500L, line.text.length * 180L))
        val starts = timed ?: spread(words, start, end)
        val at = starts.indexOfLast { it <= positionMs }.coerceAtLeast(0)
        val wordEnd = starts.getOrNull(at + 1) ?: maxOf(end, starts[at] + 1)
        if (positionMs >= wordEnd) return words[at].last + 1
        val range = words[at]
        val length = range.last - range.first + 1
        val part = (positionMs - starts[at]).toDouble() / (wordEnd - starts[at])
        return range.first + (length * part).toInt().coerceIn(0, length)
    }

    /** When each of [words] starts, [start] to [end] shared by their length and a breath after each. */
    private fun spread(words: List<IntRange>, start: Long, end: Long): List<Long> {
        val weights = words.map { it.last - it.first + 2 }
        val total = weights.sum().toDouble()
        var before = 0
        return weights.map { weight -> (start + (end - start) * (before / total)).toLong().also { before += weight } }
    }
}
