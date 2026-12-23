package app.noctorium.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull

/**
 * On Linux a secret goes in a file of its owner's, whatever keyring there is, or stays in memory for a caller that asks.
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
    private val asked = folder.resolve("asked")
    private fun store(secretTool: java.nio.file.Path? = null) =
        SecureCredentialStore(credentialPath = file, secretTool = { secretTool }, osName = "Linux")

    /** A secret-tool that writes down what it was asked, with "old" in its keyring, and that keyring open or locked. */
    private fun keyring(open: Boolean): java.nio.file.Path {
        org.junit.jupiter.api.Assumptions.assumeTrue("posix" in folder.fileSystem.supportedFileAttributeViews())
        val tool = folder.resolve("secret-tool")
        java.nio.file.Files.writeString(tool, """
            #!/bin/sh
            case "$*" in *noctorium.probe*) exit 1;; esac
            echo "$1" >> "$asked"
            [ -e "$folder/cleared" ] && exit 1
            case "$1" in
              search) echo "[/1]"; echo "label = Noctorium"; ${if (open) "echo 'secret = old'" else ":"};;
              lookup) printf old;;
              clear) touch "$folder/cleared";;
            esac
        """.trimIndent() + "\n")
        tool.toFile().setExecutable(true)
        return tool
    }

    private fun wasAsked() = if (java.nio.file.Files.exists(asked)) java.nio.file.Files.readAllLines(asked).toSet() else emptySet()

    @kotlin.test.AfterTest
    fun tidy() { folder.toFile().deleteRecursively() }

    @Test
    fun `a secret is there the next time, in a file only its owner reads`() {
        val first = store()
        first.put("test.token", "value")
        first.put("test.other", "another")

        assertEquals("value", store().get("test.token"))
        assertEquals(true, first.persistent)
        if ("posix" in file.fileSystem.supportedFileAttributeViews()) {
            assertEquals("rw-------", java.nio.file.attribute.PosixFilePermissions.toString(java.nio.file.Files.getPosixFilePermissions(file)))
        }

        store().remove("test.token")
        assertNull(store().get("test.token"))
        assertEquals("another", store().get("test.other"))
    }

    @Test
    fun `signing in and out asks nothing a locked keyring needs its password for`() {
        val tool = keyring(open = false)

        assertNull(store(tool).get("test.token"))
        store(tool).put("test.token", "value")
        assertEquals("value", store(tool).get("test.token"))
        store(tool).remove("test.token")

        assertEquals(setOf("search"), wasAsked())
        // And what is still locked away in there does not sign anybody back in once it is opened.
        assertNull(store(keyring(open = true)).get("test.token"))
    }

    @Test
    fun `a sign-in from an open keyring is moved to the file`() {
        val tool = keyring(open = true)

        assertEquals("old", store(tool).get("test.token"))

        assertEquals(setOf("search", "lookup", "clear"), wasAsked())
        assertEquals("old", store().get("test.token"))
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
