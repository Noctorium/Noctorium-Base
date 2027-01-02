package app.noctorium.core

import app.noctorium.core.AppStateHarness.waitFor
import app.noctorium.settings.InMemorySecretStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The whole way through a real server of noctorium-server's, running on this computer with SIGNUPS=code: looked at, an
 * account made, signed in to again, a person found, and a room. Off unless it is named:
 *
 *     NOCTORIUM_TRY_SERVER=localhost:8787 NOCTORIUM_TRY_CODE=… ./gradlew :core:test --tests "*OtherServerLiveCheck*"
 */
class OtherServerLiveCheck {
    @Test
    fun `an app lives on a server of one's own`() {
        val address = System.getenv("NOCTORIUM_TRY_SERVER")?.takeIf(String::isNotBlank) ?: return
        val code = System.getenv("NOCTORIUM_TRY_CODE").orEmpty()
        val who = "try${System.currentTimeMillis().toString(36)}"
        AppStateHarness.state(credentials = InMemorySecretStore()).use { state ->
            state.findServer(address)
            waitFor("the server") { !state.server.value.looking }
            val found = checkNotNull(state.server.value.found) { state.server.value.problem.orEmpty() }
            state.useServer(found)
            waitFor("being on it") { state.server.value.current == found }

            state.signUpToNoctorium("$who@example.com", "a made-up password", who, "not the code")
            waitFor("the refusal") { state.account.value.message != null && !state.account.value.busy }
            assertTrue("invite code" in state.account.value.message!!, state.account.value.message)
            state.signUpToNoctorium("$who@example.com", "a made-up password", who, code)
            waitFor("signing up: ${state.account.value.message}") { state.account.value.signedIn }
            waitFor("the username") { state.account.value.user?.username != null }
            val username = state.account.value.user!!.username!!

            state.startRoom()
            waitFor("the room: ${state.together.value.message}") { state.together.value.inRoom }
            assertTrue(state.together.value.link!!.startsWith("${found.together}/"), state.together.value.link)
            state.leaveRoom()

            state.signOutOfNoctorium()
            waitFor("being out") { !state.account.value.signedIn }
            state.logInToNoctorium("$who@example.com", "a made-up password")
            waitFor("signing in again") { state.account.value.signedIn }
            waitFor("the same username") { state.account.value.user?.username == username }
            state.searchPeople(username)
            waitFor("the search") { state.people.value.let { !it.loading && it.searching } }
            assertEquals(null, state.people.value.error)

            state.signOutOfNoctorium()
            waitFor("being out again") { !state.account.value.signedIn }
            state.startDeviceSignIn()
            waitFor("the browser's page") { state.account.value.deviceSignIn != null }
            assertTrue(state.account.value.deviceSignIn!!.url.startsWith("${found.account}/"))
            state.cancelDeviceSignIn()
        }
    }
}