package app.noctorium.core

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class LikesStoreTest {
    @Test
    fun heartsComeBackAfterARestart() {
        val path = Files.createTempDirectory("likes").resolve("likes.json")
        LikesStore(path).save(setOf("yt:abc", "sc:123"))
        assertEquals(setOf("yt:abc", "sc:123"), LikesStore(path).load())
    }

    @Test
    fun nothingSavedOrUnreadableIsNoHearts() {
        val dir = Files.createTempDirectory("likes")
        assertEquals(emptySet(), LikesStore(dir.resolve("none.json")).load())
        val broken = dir.resolve("broken.json").also { Files.writeString(it, "{not json") }
        assertEquals(emptySet(), LikesStore(broken).load())
        assertEquals(emptySet(), LikesStore(null).load())
    }
}
