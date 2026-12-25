package app.noctorium.diagnostics

import app.noctorium.language.t
import app.noctorium.platform.TextFiles
import app.noctorium.settings.AppDirectories
import app.noctorium.update.AppVersion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant

/** One error nothing in Noctorium dealt with, as it is kept on this device and as the listener may choose to send it. */
data class CrashReport(val at: Instant, val text: String) {
    /** What went wrong in a line, for a list: "NullPointerException", or Android's words. */
    val title: String
        get() = text.lineSequence().firstOrNull { it.startsWith("Error: ") }?.substringAfterLast('.')
            ?: text.lineSequence().firstOrNull { it.startsWith("Reason: ") }?.removePrefix("Reason: ")
            ?: "Closed by itself"

    companion object {
        /** What an app says of a report at the next start, and beside the kept ones in Settings. */
        val NOTICE_TITLE get() = t("Noctorium closed by itself last time")
        val NOTICE get() = t("It ran into an error. You can report it: that opens a page on GitHub in your browser with the details filled in, for you to read and send. They say what went wrong in Noctorium, and nothing about you or your music. Nothing is sent by itself.")
    }
}

/**
 * What went wrong when Noctorium stopped by itself, written to a file here and never sent anywhere by Noctorium.
 *
 * A report is meant to be put on a public page by the listener, so it holds nothing of theirs: which kind of error,
 * where in the code, which Noctorium and which system, and which page was open. The words of an error are left out
 * unless the system wrote them itself ([OWN_WORDS]), because Noctorium's own errors say song names and addresses.
 */
object CrashLog {
    private const val KEPT = 5
    private const val MOST_CHARACTERS = 12_000
    private const val RUNNING = "running"
    private const val FATAL = "fatal"

    @Volatile private var folder: Path? = null
    @Volatile private var system = ""
    @Volatile private var app = "Noctorium"
    @Volatile private var recorded = false

    /** The page that is open, by its name in the code. */
    @Volatile var screen: () -> String? = { null }

    private val mutableNotice = MutableStateFlow<CrashReport?>(null)

    /** The report of the last run, when that run ended with it; null once it was dealt with. */
    val notice: StateFlow<CrashReport?> = mutableNotice.asStateFlow()

    /**
     * Called first of all by each application. Everything after it that nothing catches is written down, and then goes
     * on to whatever dealt with it before. [endsWithIt] says such an error always ends the application, as on a phone;
     * elsewhere only [fatal] ones do, and those of a run that never got to [closed].
     */
    fun install(app: String, system: String, endsWithIt: Boolean = false, folder: Path? = AppDirectories.resolve("crashes")) {
        this.app = app
        this.system = system
        this.folder = folder
        recorded = false
        runCatching {
            val before = all().firstOrNull()
            val ended = exists(FATAL) || (exists(RUNNING) && before != null && before.at >= startedAt())
            mutableNotice.value = before?.takeIf { ended }
            forget(FATAL)
            mark(RUNNING)
        }
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            record(error, thread.name, fatal = endsWithIt)
            if (previous != null) previous.uncaughtException(thread, error) else error.printStackTrace()
        }
    }

    /** An error the application is about to close over. */
    fun fatal(error: Throwable) = record(error, Thread.currentThread().name, fatal = true)

    /** Noctorium was closed the ordinary way. */
    fun closed() = forget(RUNNING)

    fun dismiss() {
        mutableNotice.value = null
    }

    /** What Android says of a run that ended outside the code above: a crash in a system library, or no answer. */
    fun fromSystem(at: Instant, reason: String) {
        if (all().any { kotlin.math.abs(it.at.toEpochMilli() - at.toEpochMilli()) < 60_000 }) return
        val report = CrashReport(at, heading(at, null, reason))
        if (keep(report)) mutableNotice.value = report
    }

    /** The newest first. */
    fun all(): List<CrashReport> = runCatching {
        files().mapNotNull { file -> TextFiles.read(file)?.let { CrashReport(Instant.ofEpochMilli(stamp(file)!!), it) } }
    }.getOrDefault(emptyList())

    fun clear() {
        runCatching { files().forEach(Files::deleteIfExists) }
        dismiss()
    }

    /** Noctorium's page for a new issue with [report] filled in: the listener reads it there, and sends it or does not. */
    fun issueUrl(report: CrashReport): String {
        fun encoded(text: String) = java.net.URLEncoder.encode(text, "UTF-8")
        val start = "https://github.com/Noctorium/Noctorium-Installer/issues/new?title=" + encoded("Crash: ${report.title.take(80)}") + "&body="
        val asked = "What were you doing when it closed?\n\n\n"
        // GitHub refuses an address much over 8,000 characters.
        var body = report.text
        while (start.length + encoded("$asked```\n$body\n```").length > 7_500) body = body.dropLast(200)
        return start + encoded("$asked```\n$body\n```")
    }

    private fun record(error: Throwable, thread: String, fatal: Boolean) {
        // Never lets writing a report become an error of its own.
        runCatching {
            if (fatal) mark(FATAL)
            // One broken thing can fail a hundred times a second: the first of a run says it, and the fatal one.
            if (recorded && !fatal) return
            recorded = true
            val now = Instant.now()
            keep(CrashReport(now, heading(now, thread, null) + "\n" + describe(error)))
        }
    }

    private fun heading(at: Instant, thread: String?, reason: String?): String = listOfNotNull(
        "$app ${AppVersion.name}",
        "System: $system",
        "When: $at",
        runCatching { screen() }.getOrNull()?.let { "Page: $it" },
        thread?.let { "Thread: ${plain(it)}" },
        reason?.let { "Reason: $it" },
    ).joinToString("\n")

    /** The error and what caused it: kinds and places in the code, with [OWN_WORDS]' words. */
    internal fun describe(error: Throwable): String = buildString {
        val seen = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Throwable, Boolean>())
        var next: Throwable? = error
        while (next != null && seen.add(next) && length < MOST_CHARACTERS) {
            append(if (seen.size == 1) "Error: " else "Caused by: ").append(next.javaClass.name).append('\n')
            if (next.javaClass.name in OWN_WORDS) next.message?.let { append("  ").append(withoutPlaces(it.take(400))).append('\n') }
            next.stackTrace.take(60).forEach { append("  at ").append(it).append('\n') }
            next = next.cause
        }
    }.take(MOST_CHARACTERS).trimEnd()

    /** Threads are named by the code, but a few with what they are for. */
    private fun plain(thread: String): String = thread.takeIf { it.matches(Regex("[A-Za-z0-9 ._@#-]{1,60}")) } ?: "other"

    private fun withoutPlaces(text: String): String {
        val home = System.getProperty("user.home").orEmpty()
        return (if (home.length > 3) text.replace(home, "~", ignoreCase = true) else text)
            .replace(Regex("""\b\w+://\S+"""), "[address]")
            .replace(Regex("""(?i)([a-z]:)?[\\/](users|home)[\\/][^\\/\s"']+"""), "~")
    }

    /** Errors whose words Java or the system writes: which class, which index, which library. */
    private val OWN_WORDS = setOf(
        "java.lang.NullPointerException", "java.lang.ClassCastException", "java.lang.IndexOutOfBoundsException",
        "java.lang.ArrayIndexOutOfBoundsException", "java.lang.ArithmeticException", "java.lang.OutOfMemoryError",
        "java.lang.NoClassDefFoundError", "java.lang.ClassNotFoundException", "java.lang.NoSuchMethodError",
        "java.lang.NoSuchFieldError", "java.lang.AbstractMethodError", "java.lang.UnsatisfiedLinkError",
    )

    // --- Files: <time in milliseconds>.txt each, and the two marks

    private fun stamp(file: Path): Long? = file.fileName.toString().removeSuffix(".txt").toLongOrNull()

    private fun files(): List<Path> {
        val dir = folder?.takeIf(Files::isDirectory) ?: return emptyList()
        return Files.newDirectoryStream(dir, "*.txt").use { it.filter { file -> stamp(file) != null } }.sortedByDescending { stamp(it) }
    }

    private fun keep(report: CrashReport): Boolean = runCatching {
        TextFiles.write(folder!!.resolve("${report.at.toEpochMilli()}.txt"), report.text)
        files().drop(KEPT).forEach(Files::deleteIfExists)
    }.isSuccess

    private fun exists(name: String) = folder?.let { Files.exists(it.resolve(name)) } == true
    private fun mark(name: String) { folder?.let { TextFiles.write(it.resolve(name), Instant.now().toEpochMilli().toString()) } }
    private fun forget(name: String) { runCatching { folder?.let { Files.deleteIfExists(it.resolve(name)) } } }
    private fun startedAt(): Instant = Instant.ofEpochMilli(folder?.let { TextFiles.read(it.resolve(RUNNING)) }?.trim()?.toLongOrNull() ?: Long.MAX_VALUE / 2)
}
