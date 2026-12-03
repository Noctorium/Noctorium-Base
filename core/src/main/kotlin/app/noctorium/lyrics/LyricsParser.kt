package app.noctorium.lyrics

import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

internal object LyricsParser {
    private val timestamp = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val enhancedTimestamp = Regex("""<\d{1,3}:\d{2}(?:[.:]\d{1,3})?>""")

    fun fromLrc(syncedLyrics: String?, plainLyrics: String?): Pair<List<LyricLine>, Boolean> {
        val timed = syncedLyrics.orEmpty().lineSequence().flatMap { rawLine ->
            val stamps = timestamp.findAll(rawLine).toList()
            val text = rawLine.replace(timestamp, "").replace(enhancedTimestamp, "").trim()
            val words = wordStarts(rawLine.replace(timestamp, ""), text)
            if (text.isBlank()) emptySequence() else stamps.asSequence().map { match ->
                LyricLine(text, millis(match.groupValues[1], match.groupValues[2], match.groupValues[3]), words)
            }
        }.sortedBy { it.startTimeMs }.toList()

        if (timed.isNotEmpty()) return timed to true
        return plainLyrics.orEmpty().lineSequence()
            .map(String::trimEnd)
            .filter(String::isNotBlank)
            .map(::LyricLine)
            .toList() to false
    }

    private fun millis(minutes: String, seconds: String, fraction: String): Long {
        val ms = when (fraction.length) {
            1 -> fraction.toLongOrNull()?.times(100) ?: 0
            2 -> fraction.toLongOrNull()?.times(10) ?: 0
            else -> fraction.take(3).padEnd(3, '0').toLongOrNull() ?: 0
        }
        return ((minutes.toLongOrNull() ?: 0) * 60 + (seconds.toLongOrNull() ?: 0)) * 1_000 + ms
    }

    private val wordStamp = Regex("""<(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?>""")

    /**
     * When each word of [text] starts, from the `<mm:ss.xx>` stamps of an enhanced LRC [line] (without its line
     * stamps): a word takes the stamp of the piece it starts in. Empty when the line has no such stamps, or a word
     * comes before the first.
     */
    private fun wordStarts(line: String, text: String): List<Long> {
        val stamps = wordStamp.findAll(line).toList()
        if (stamps.isEmpty()) return emptyList()
        // The time of each letter of the line, with the stamps taken out.
        val times = ArrayList<Long?>()
        val letters = StringBuilder()
        var now: Long? = null
        var at = 0
        for (stamp in stamps + listOf(null)) {
            val end = stamp?.range?.first ?: line.length
            for (c in line.substring(at, end)) { letters.append(c); times.add(now) }
            if (stamp != null) {
                now = millis(stamp.groupValues[1], stamp.groupValues[2], stamp.groupValues[3])
                at = stamp.range.last + 1
            }
        }
        val lead = letters.indexOf(text).takeIf { it >= 0 } ?: return emptyList()
        return Regex("""\S+""").findAll(text).toList().map { times[lead + it.range.first] ?: return emptyList() }.toList()
    }

    fun fromTtml(ttml: String): List<LyricLine> {
        if (ttml.isBlank()) return emptyList()
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            setFeature("http://xml.org/sax/features/external-general-entities", false)
            setFeature("http://xml.org/sax/features/external-parameter-entities", false)
            setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "")
            setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "")
        }
        val document = factory.newDocumentBuilder().parse(ByteArrayInputStream(ttml.toByteArray(Charsets.UTF_8)))
        val paragraphs = document.getElementsByTagNameNS("*", "p")
        return buildList {
            repeat(paragraphs.length) { index ->
                val element = paragraphs.item(index) as? Element ?: return@repeat
                val text = element.textContent?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
                val start = parseTtmlTime(element.getAttribute("begin"))
                if (text.isNotBlank()) add(LyricLine(text, start))
            }
        }.sortedBy { it.startTimeMs ?: Long.MAX_VALUE }
    }

    private fun parseTtmlTime(value: String): Long? {
        if (value.isBlank()) return null
        value.removeSuffix("s").toDoubleOrNull()?.let { seconds ->
            if (!value.contains(':')) return (seconds * 1_000).toLong()
        }
        val parts = value.split(':')
        if (parts.size != 3) return null
        val hours = parts[0].toLongOrNull() ?: return null
        val minutes = parts[1].toLongOrNull() ?: return null
        val seconds = parts[2].toDoubleOrNull() ?: return null
        return ((hours * 3_600 + minutes * 60 + seconds) * 1_000).toLong()
    }
}
