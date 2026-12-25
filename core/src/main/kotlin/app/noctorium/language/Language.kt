package app.noctorium.language

import java.time.format.DateTimeFormatter
import java.util.Locale

/** The language Noctorium is written in. A new one is an entry here and a file beside `language/ru.txt`. */
enum class Language(val displayName: String, internal val code: String?) {
    /** Whatever the computer or the phone is set to, where Noctorium has it; English otherwise. */
    SYSTEM("System", null),
    ENGLISH("English", "en"),
    RUSSIAN("Русский", "ru"),
    ;

    /** The one of [ENGLISH] and the rest that this comes to, on a machine set to [locale]. */
    fun chosen(locale: Locale = Locale.getDefault()): Language =
        if (this != SYSTEM) this else entries.firstOrNull { it.code == locale.language } ?: ENGLISH
}

/**
 * The language in use, and its texts. English until an app says otherwise, so the terminal player, the tests and
 * everything else that never asks for another stay in it.
 */
object Languages {
    @Volatile
    var current: Language = Language.ENGLISH
        private set

    @Volatile
    private var texts: Map<String, String> = emptyMap()

    /** Asked at every text: an app that draws reads its own state here, so what it drew is drawn again in the new language. */
    @Volatile
    var onRead: () -> Unit = {}

    /** Told when [use] changed the language. */
    @Volatile
    var onChange: () -> Unit = {}

    fun use(language: Language, locale: Locale = Locale.getDefault()) {
        val chosen = language.chosen(locale)
        if (chosen == current) return
        texts = if (chosen == Language.ENGLISH) emptyMap() else read(chosen)
        current = chosen
        onChange()
    }

    /** For dates and the names of days and months. */
    val locale: Locale get() { onRead(); return if (current == Language.RUSSIAN) Locale.forLanguageTag("ru") else Locale.ENGLISH }

    internal fun find(english: String): String? { onRead(); return texts[english] }

    /** `English<tab>Русский` a line, a new line in a text written `\n`. */
    internal fun read(language: Language): Map<String, String> =
        Languages::class.java.getResourceAsStream("/language/${language.code}.txt")?.bufferedReader(Charsets.UTF_8)?.useLines { lines ->
            lines.filter { '\t' in it }.associate { line ->
                line.substringBefore('\t').replace("\\n", "\n") to line.substringAfter('\t').replace("\\n", "\n")
            }
        }.orEmpty()
}

/**
 * [english] in the language in use, with each `{0}`, `{1}` in it replaced by the value it numbers. A text the
 * language does not have stays in English.
 *
 * Only for Noctorium's own words. The name of a song, an artist or a playlist never comes here except as a value.
 */
fun t(english: String, vararg values: Any?): String {
    val found = Languages.find(english) ?: english
    val text = if ('¦' in found) found.split('¦').let { it[russianForm(values.firstNotNullOfOrNull(::number) ?: 0, it.size)] } else found
    if (values.isEmpty()) return text
    return HOLE.replace(text) { hole -> values.getOrNull(hole.groupValues[1].toInt())?.toString() ?: "" }
}

private val HOLE = Regex("""\{(\d)\}""")

private fun number(value: Any?): Long? = when (value) {
    is Number -> value.toLong()
    // "1,204", as a count is often written before it gets here.
    is CharSequence -> value.filter(Char::isDigit).toString().takeIf { value.isNotEmpty() && value.all { c -> c.isDigit() || c in ",.   " } }?.toLongOrNull()
    else -> null
}

/** 1 песня, 2 песни, 5 песен: which of the three goes with [n]. */
internal fun russianForm(n: Long, forms: Int): Int = when {
    n % 100 in 11..14 -> 2
    n % 10 == 1L -> 0
    n % 10 in 2..4 -> 1
    else -> 2
}.coerceAtMost(forms - 1)

/** A date or time written as [pattern] says, in the language in use. */
fun dateFormat(pattern: String): DateTimeFormatter = DateTimeFormatter.ofPattern(pattern, Languages.locale)
