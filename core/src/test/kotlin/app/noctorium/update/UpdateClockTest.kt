package app.noctorium.update

import app.noctorium.core.AppStateHarness
import app.noctorium.core.AppStateHarness.waitFor
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** When Noctorium looks for a newer one by itself: at once, and then six hours after the last answer. */
class UpdateClockTest {
    private var now = 1_800_000_000_000
    private val clock = UpdateClock { now }
    private val github = MockWebServer().apply { start() }

    @AfterTest
    fun stop() = github.shutdown()

    private fun hours(hours: Int, minutes: Int = 0) = (hours * 60 + minutes) * 60_000L

    private fun state(checks: Boolean = true) = AppStateHarness.state(
        checkForUpdates = checks,
        updateChecker = UpdateChecker(Version.parse("1.0.0"), UpdateChannel.WINDOWS_INSTALLER, apiBase = github.url("/").toString().trimEnd('/')),
        updateClock = clock,
    )

    private fun release(tag: String) = MockResponse().setBody("""{"tag_name": "$tag", "html_url": "https://example/$tag", "assets": []}""")

    @Test
    fun `due at once, not at five hours fifty nine, and due at six`() {
        assertTrue(clock.due())
        clock.answered()
        assertFalse(clock.due())
        now += hours(5, 59)
        assertFalse(clock.due())
        now += hours(0, 1)
        assertTrue(clock.due())
    }

    @Test
    fun `a clock moved back does not stop the looking`() {
        clock.answered()
        now -= hours(48)
        assertTrue(clock.due())
    }

    @Test
    fun `an app kept alive for days is offered the new version when it is opened`() {
        github.enqueue(release("v1.0.0"))
        state().use { state ->
            waitFor("the look at launch") { github.requestCount == 1 && !clock.due() && !state.updates.value.busy }
            state.checkForUpdatesIfDue()
            Thread.sleep(100)
            assertEquals(1, github.requestCount, "asked again before it was time")

            github.enqueue(release("v1.1.0"))
            now += hours(72)
            state.checkForUpdatesIfDue()
            waitFor("the offer") { state.updates.value.prompt?.version?.toString() == "1.1.0" }

            // Not now: the same version is not asked about again, though it is still there in Settings.
            state.dismissUpdate()
            waitFor("the answer kept") { state.settings.value.preferences.updates.dismissedVersion == "1.1.0" }
            github.enqueue(release("v1.1.0"))
            now += hours(6)
            state.checkForUpdatesIfDue()
            waitFor("the next look") { github.requestCount == 3 && !clock.due() && !state.updates.value.busy }
            assertNull(state.updates.value.prompt)
            assertEquals("1.1.0", state.updates.value.available?.version?.toString())
        }
    }

    @Test
    fun `one that got no answer is asked again without waiting`() {
        github.enqueue(MockResponse().setResponseCode(500))
        state().use { state ->
            waitFor("the look at launch") { github.requestCount == 1 && !state.updates.value.busy }
            assertTrue(clock.due())
            assertNull(state.updates.value.message, "a quiet failure was said aloud")
            github.enqueue(release("v1.1.0"))
            state.checkForUpdatesIfDue()
            waitFor("the offer") { state.updates.value.prompt != null }
        }
    }

    @Test
    fun `switched off, nothing is asked`() {
        github.enqueue(release("v1.0.0"))
        state().use { state ->
            waitFor("the look at launch") { github.requestCount == 1 && !clock.due() }
            state.setUpdateCheckOnLaunch(false)
            waitFor("the switch") { !state.settings.value.preferences.updates.checkOnLaunch }
            now += hours(72)
            state.checkForUpdatesIfDue()
            Thread.sleep(100)
            assertEquals(1, github.requestCount)
        }
        state(checks = false).use { it.checkForUpdatesIfDue() }
        assertEquals(1, github.requestCount, "the terminal player's own state asked")
    }
}