package app.noctorium.core

import app.noctorium.account.NoctoriumAccountClient
import app.noctorium.account.PeopleList
import app.noctorium.account.Person
import app.noctorium.core.AppStateHarness.waitFor
import app.noctorium.settings.InMemorySecretStore
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Finding and following people, against a service that is whatever the test says. */
class PeopleTest {
    private val asked = CopyOnWriteArrayList<String>()
    @Volatile private var following = false

    private fun bo() = """{"username":"bo","name":"Bo","avatarUrl":null,"private":true,"following":$following,"followsYou":true,"friends":$following,"you":false,"visible":$following,"followers":${if (following) 2 else "null"},"followed":${if (following) 1 else "null"},"joined":null,"nowPlaying":{"title":"Song","artist":"Band","updatedAt":"2026-12-10T10:00:00Z"},"recentPlays":[{"title":"Old","artist":"Band","provider":"YOUTUBE_MUSIC","playedAt":"2026-12-10T09:00:00Z"}]}"""

    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { x ->
            val body = x.requestBody.readBytes().decodeToString()
            asked += "${x.requestMethod} ${x.requestURI} $body".trim()
            val signedIn = x.requestHeaders.getFirst("Authorization") == "Bearer good"
            val path = x.requestURI.path
            val (status, said) = when {
                !signedIn -> 401 to """{"error":"Not signed in."}"""
                path == "/api/auth/me" -> 200 to """{"user":{"id":7,"email":"a@b.test","displayName":"Ada","username":"ada","private":false,"people":{"friends":${if (following) 1 else 0},"followers":1,"following":${if (following) 1 else 0}}}}"""
                path == "/api/people/nobody" -> 400 to """{"error":"There is nobody with that username."}"""
                path == "/api/people/bo" && x.requestMethod == "POST" -> {
                    following = "\"follow\"" in body
                    200 to """{"person":${bo()}}"""
                }
                path == "/api/people/bo" -> 200 to """{"person":${bo()}}"""
                path == "/api/people" -> 200 to """{"people":[${bo()}]}"""
                else -> 404 to "{}"
            }
            x.sendResponseHeaders(status, said.toByteArray().size.toLong())
            x.responseBody.use { it.write(said.toByteArray()) }
        }
        start()
    }

    @AfterTest
    fun close() = server.stop(0)

    private fun signedIn(check: (AppState) -> Unit) {
        val secrets = InMemorySecretStore().apply { put("noctorium.session_token", "good") }
        AppStateHarness.state(credentials = secrets, accountClient = NoctoriumAccountClient("http://127.0.0.1:${server.address.port}")).use { state ->
            waitFor("signing in") { state.account.value.user != null }
            check(state)
        }
    }

    @Test
    fun `the account says its username, privacy and people`() = signedIn { state ->
        val user = state.account.value.user!!
        assertEquals("ada", user.username)
        assertFalse(user.private)
        assertEquals(1, user.followers)
        state.changeNoctoriumProfile("privacy", mapOf("private" to "true"))
        waitFor("the change") { asked.any { it.startsWith("POST /api/account/profile") && "\"private\":\"true\"" in it } }
    }

    @Test
    fun `people are searched for as they are typed, and only the last word counts`() = signedIn { state ->
        state.searchPeople("b")
        assertTrue(state.people.value.found.isEmpty())
        state.searchPeople("b")
        state.searchPeople("bo & co")
        waitFor("them") { state.people.value.found.isNotEmpty() }
        assertEquals(listOf("GET /api/people?q=bo+%26+co"), asked.filter { "q=" in it })
        assertEquals("@bo · Follows you", state.people.value.found.single().line)
        assertEquals("Follow back", state.people.value.found.single().followLabel)
        state.searchPeople("")
        waitFor("the list") { asked.any { "list=friends" in it } }
        state.showPeople(PeopleList.FOLLOWERS)
        waitFor("the other list") { asked.any { "list=followers" in it } }
    }

    @Test
    fun `following back makes friends, wherever they are shown`() = signedIn { state ->
        state.searchPeople("bo")
        waitFor("them") { state.people.value.found.isNotEmpty() }
        state.openPerson("bo")
        waitFor("their profile") { state.people.value.opened != null }
        assertTrue(state.people.value.opened!!.about.contains("private"))
        state.followPerson(state.people.value.found.single())
        waitFor("friends") { state.people.value.found.single().friends }
        assertEquals("2 followers · follows 1", state.people.value.opened!!.about)
        waitFor("the count") { state.account.value.user?.friends == 1 }
        state.followPerson(state.people.value.found.single())
        waitFor("not any more") { !state.people.value.found.single().following }
        assertTrue(asked.any { "unfollow" in it })
        state.removeFollower(state.people.value.found.single())
        waitFor("the removal") { asked.any { "\"remove\"" in it } }
        state.closePerson()
        assertNull(state.people.value.opened)
    }

    @Test
    fun `Users searches people, is offered only signed in, and an opened profile says what they play`() = signedIn { state ->
        assertTrue(SearchKind.USERS in state.searchKinds())
        state.setSearchKind(SearchKind.USERS)
        state.search("bo")
        waitFor("them") { state.people.value.found.isNotEmpty() }
        assertEquals("bo", state.ui.value.searchQuery)
        assertTrue(asked.any { "q=bo" in it })
        state.openPerson("bo")
        waitFor("their profile") { state.people.value.opened != null }
        assertEquals("Song", state.people.value.opened!!.nowPlaying?.title)
        assertEquals("Old", state.people.value.opened!!.recentPlays?.single()?.title)
        state.closePerson()
    }

    @Test
    fun `a refusal is said`() = signedIn { state ->
        state.followPerson(Person("nobody", "Nobody"))
        waitFor("why") { state.people.value.error == "There is nobody with that username." }
    }
}
