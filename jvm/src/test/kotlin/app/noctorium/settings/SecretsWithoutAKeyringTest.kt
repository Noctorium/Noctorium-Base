package app.noctorium.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull

/**
 * On Linux, with no keyring answering, a secret goes in a file of its owner's, or stays in memory for a caller that asks.
 *
 * Told it is on Linux rather than left to find out. That used to mean skipping on Windows; now the same
 * test runs on every machine, and on a Mac it no longer reaches past the missing keyring into the real
 * keychain, which is the Mac's answer and is tested in [KeychainCredentialStoreTest].
 */
class SecretsWithoutAKeyringTest {
    @Test
    fun `with no keyring and no file to use a secret is refused`() {
        val store = SecureCredentialStore(credentialPath = null, secretTool = { null }, osName = "Linux")

        assertFailsWith<IllegalStateException> { store.put("test.token", "value") }
        assertNull(store.get("test.token"))
        assertFalse(store.persistent)
    }

    private val folder = java.nio.file.Files.createTempDirectory("noctorium-secrets")
    private val file = folder.resolve("noctorium").resolve("credentials.json")
    private fun store(secretTool: java.nio.file.Path? = null) =
        SecureCredentialStore(credentialPath = file, secretTool = { secretTool }, osName = "Linux")

    @kotlin.test.AfterTest
    fun tidy() { folder.toFile().deleteRecursively() }

    @Test
    fun `with no keyring a secret is there the next time, in a file only its owner reads`() {
        val first = store()
        first.put("test.token", "value")
        first.put("test.other", "another")

        assertEquals("value", store().get("test.token"))
        assertEquals(true, first.persistent)
        assertEquals(true, file.toString() in first.note.orEmpty())
        if ("posix" in file.fileSystem.supportedFileAttributeViews()) {
            assertEquals("rw-------", java.nio.file.attribute.PosixFilePermissions.toString(java.nio.file.Files.getPosixFilePermissions(file)))
        }

        store().remove("test.token")
        assertNull(store().get("test.token"))
        assertEquals("another", store().get("test.other"))
    }

    /** A keyring that answers and then will not keep anything: locked, and the question about it closed. */
    @Test
    fun `a keyring that refuses does not cost the sign-in`() {
        org.junit.jupiter.api.Assumptions.assumeTrue("posix" in file.fileSystem.supportedFileAttributeViews())
        val tool = folder.resolve("secret-tool")
        java.nio.file.Files.writeString(tool, "#!/bin/sh\n[ \"$1\" = store ] && { echo locked >&2; exit 1; }\nexit 1\n")
        tool.toFile().setExecutable(true)

        store(tool).put("test.token", "value")

        assertEquals("value", store(tool).get("test.token"))
    }

    @Test
    fun `held for the session, it is there until the program ends and nowhere on disk`() {
        val store = SecureCredentialStore(credentialPath = null, rememberForSession = true, secretTool = { null }, osName = "Linux")

        store.put("test.token", "value")

        assertEquals("value", store.get("test.token"))
        store.remove("test.token")
        assertNull(store.get("test.token"))
    }
}
