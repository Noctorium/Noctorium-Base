package app.noctorium.social

import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class SoundCloudClientIdTest {
    private val id = "abcdefghijklmnopqrstuvwxyz0123"

    @Test
    fun theIdIsScrapedOnceAndReusedAfterARestart() = runBlocking {
        val path = Files.createTempDirectory("sc").resolve("soundcloud-client-id.txt")
        var fetches = 0
        val site: suspend (String) -> String? = { url ->
            fetches++
            if (url == SoundCloudClientIdProvider.HOME) """<script src="https://a.sndcdn.com/app.js"></script>""" else """client_id:"$id""""
        }
        assertEquals(id, SoundCloudClientIdProvider(path, site).clientId())
        val before = fetches
        assertEquals(id, SoundCloudClientIdProvider(path, site).clientId())
        assertEquals(before, fetches, "the second launch read the saved id instead of scraping")
    }

    @Test
    fun anInvalidatedIdIsScrapedAgain() = runBlocking {
        val path = Files.createTempDirectory("sc").resolve("soundcloud-client-id.txt")
        Files.writeString(path, id)
        val provider = SoundCloudClientIdProvider(path) { null }
        assertEquals(id, provider.clientId())
        provider.invalidate()
        assertEquals(null, provider.clientId())
    }
}
