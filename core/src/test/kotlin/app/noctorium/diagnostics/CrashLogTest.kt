package app.noctorium.diagnostics

import java.nio.file.Files
import java.time.Instant
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CrashLogTest {
    private val folder = Files.createTempDirectory("noctorium-crashes")
    private val before = Thread.getDefaultUncaughtExceptionHandler()

    private fun start(endsWithIt: Boolean = false) {
        // Whatever the last start put there would otherwise be passed on to, and write twice.
        Thread.setDefaultUncaughtExceptionHandler { _, _ -> }
        CrashLog.install("Noctorium", "Windows 11", endsWithIt, folder)
    }

    private fun failOnAThread(error: Throwable) = Thread({ throw error }, "worker-1").apply { start(); join() }

    @AfterTest
    fun clean() {
        Thread.setDefaultUncaughtExceptionHandler(before)
        CrashLog.screen = { null }
        CrashLog.dismiss()
        folder.toFile().deleteRecursively()
    }

    @Test
    fun `a run that ended over an error is told of at the next start, once`() {
        start()
        assertNull(CrashLog.notice.value)
        CrashLog.screen = { "LIBRARY" }
        CrashLog.fatal(IllegalStateException("x"))
        CrashLog.closed()
        start()
        val told = assertNotNull(CrashLog.notice.value).text
        listOf("Noctorium", "System: Windows 11", "Page: LIBRARY", "Error: java.lang.IllegalStateException", "at app.noctorium.diagnostics.CrashLogTest").forEach { assertTrue(it in told, told) }
        CrashLog.closed()
        start()
        assertNull(CrashLog.notice.value)
        assertEquals(1, CrashLog.all().size, "still there to look at")
    }

    @Test
    fun `an error on the side that ended nothing is kept, and not told of`() {
        start()
        failOnAThread(RuntimeException("x"))
        CrashLog.closed()
        start()
        assertNull(CrashLog.notice.value)
        assertEquals(1, CrashLog.all().size)
    }

    @Test
    fun `an error in a run that never got to close is told of, and a power cut with no error is not`() {
        start()
        start()
        assertNull(CrashLog.notice.value)
        failOnAThread(RuntimeException("x"))
        // Times are kept to the millisecond, and no real run starts within the one before it ended in.
        Thread.sleep(3)
        start()
        assertNotNull(CrashLog.notice.value)
        // That one is of an earlier run by now.
        start()
        assertNull(CrashLog.notice.value)
    }

    @Test
    fun `on a phone every such error ends it`() {
        start(endsWithIt = true)
        failOnAThread(RuntimeException("x"))
        start(endsWithIt = true)
        assertNotNull(CrashLog.notice.value)
    }

    @Test
    fun `nothing of the listener's is in it`() {
        val home = System.getProperty("user.home")
        val cause = java.io.IOException("Could not open $home\\Music\\Secret Song.mp3 from https://example.com/?token=abc123")
        val text = CrashLog.describe(IllegalStateException("No audio for “Secret Song” by Somebody, sam@example.com", cause))
        listOf("Secret", "Somebody", "example.com", "token", home).forEach { assertFalse(it in text, text) }
        assertTrue("Caused by: java.io.IOException" in text)
        // The system's own words stay, without the places in them.
        val library = CrashLog.describe(UnsatisfiedLinkError("Can't load library: $home\\AppData\\skiko.dll"))
        assertTrue("Can't load library: ~" in library && home !in library, library)
        assertTrue("/home/" !in CrashLog.describe(NoClassDefFoundError("/home/sam/x https://a.b/c")))
    }

    @Test
    fun `the last five are kept, and one that fails over and over is written once`() {
        repeat(8) {
            start()
            CrashLog.fatal(RuntimeException("x"))
            Thread.sleep(3)
        }
        assertEquals(5, CrashLog.all().size)
        assertEquals(CrashLog.all().sortedByDescending { it.at }, CrashLog.all())
        CrashLog.clear()
        assertEquals(0, CrashLog.all().size)
        start()
        repeat(20) { failOnAThread(RuntimeException("x")); Thread.sleep(2) }
        assertEquals(1, CrashLog.all().size)
    }

    @Test
    fun `the address for an issue is short enough for GitHub, however long the error`() {
        fun deep(n: Int): Nothing = if (n == 0) throw RuntimeException("x", RuntimeException("y")) else deep(n - 1)
        val text = CrashLog.describe(runCatching { deep(80) }.exceptionOrNull()!!)
        val url = CrashLog.issueUrl(CrashReport(Instant.EPOCH, "Noctorium 0.79.0\n$text"))
        assertTrue(url.length <= 7_500, "${url.length}")
        assertTrue(url.startsWith("https://github.com/Noctorium/Noctorium-Installer/issues/new?title=Crash%3A+RuntimeException&body="), url.take(120))
    }

    @Test
    fun `what Android says of a crash outside the code is told of, unless it is the same one`() {
        start(endsWithIt = true)
        CrashLog.fromSystem(Instant.parse("2026-12-25T10:00:00Z"), "A crash in a system library")
        assertTrue("Reason: A crash in a system library" in assertNotNull(CrashLog.notice.value).text)
        CrashLog.fromSystem(Instant.parse("2026-12-25T10:00:20Z"), "A crash in a system library")
        assertEquals(1, CrashLog.all().size)
    }
}
