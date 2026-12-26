package app.noctorium.core

import app.noctorium.core.AppStateHarness.waitFor
import kotlin.concurrent.thread
import kotlin.test.Test

class LibraryReloadTest {
    @Test
    fun `reloads that replace each other never leave the library loading`() {
        AppStateHarness.state().use { state ->
            repeat(150) {
                List(3) { thread { state.refreshLibrary(force = true) } }.forEach(Thread::join)
                waitFor("reload $it to end") { state.library.value.loaded && !state.library.value.loading }
            }
        }
    }
}