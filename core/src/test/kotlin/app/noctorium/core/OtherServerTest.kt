package app.noctorium.core

import app.noctorium.together.TogetherClient
import app.noctorium.together.TogetherRefused
import app.noctorium.account.NoctoriumAccountClient
import app.noctorium.account.NoctoriumServer
import app.noctorium.account.ServerAnswer
import app.noctorium.account.findNoctoriumServer
import app.noctorium.core.AppStateHarness.waitFor
import app.noctorium.net.Http
import app.noctorium.settings.InMemorySecretStore
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Signing in to a Noctorium server somebody else runs, and never telling one server about a sign-in to another. */
class OtherServerTest {
    /** A server that knows one token and writes down what it was asked and with which. */
    private class Service(val token: String, val name: String) {
        val asked = CopyOnWriteArrayList<Pair<String, String?>>()
        val server = MockWebServer()
        val address by lazy { "127.0.0.1:${server.port}" }

        init {
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val path = request.requestUrl!!.encodedPath
                    val bearer = request.getHeader("Authorization")?.removePrefix("Bearer ")
                    asked += path to bearer
                    val user = """{"id":7,"email":"ada@example.com","displayName":"Ada of $name","username":"ada"}"""
                    return when (path) {
                        "/.well-known/noctorium" -> MockResponse().setBody(
                            """{"noctorium":1,"domain":null,"name":"$name","account":"http://$address","stats":"http://$address","together":"http://$address/together","signups":"code"}""",
                        )
                        "/api/auth/login" -> MockResponse().setBody("""{"token":"$token","user":{"id":7,"email":"ada@example.com","displayName":"Ada of $name"}}""")
                        "/api/auth/signup" ->
                            if ("\"inviteCode\":\"letmein\"" in request.body.readUtf8()) MockResponse().setResponseCode(201).setBody("""{"token":"$token","user":$user}""")
                            else MockResponse().setResponseCode(403).setBody("""{"error":"This server needs an invite code. Ask whoever runs it."}""")
                        "/api/auth/device" -> MockResponse().setBody("""{"code":"ABCD-EFGH","pollToken":"p","url":"https://phishing.example/device","expiresIn":600,"interval":1}""")
                        else -> if (bearer != token) MockResponse().setResponseCode(401) else if (path == "/api/auth/me") MockResponse().setBody("""{"user":$user}""") else MockResponse().setResponseCode(404)
                    }
                }
            }
            server.start()
        }
    }

    private val ours = Service("token-of-ours", "Ours")
    private val other = Service("token-of-theirs", "Bo's place")
    private val secrets = InMemorySecretStore()

    @AfterTest
    fun close() = listOf(ours, other).forEach { it.server.shutdown() }

    private fun app(check: (AppState) -> Unit) =
        AppStateHarness.state(credentials = secrets, accountClient = NoctoriumAccountClient("http://${ours.address}")).use(check)

    private fun AppState.moveTo(service: Service): NoctoriumServer {
        findServer(service.address)
        waitFor("the server") { server.value.found != null }
        val found = server.value.found!!
        useServer(found)
        waitFor("being on it") { server.value.current == found && !account.value.busy }
        return found
    }

    @Test
    fun `a server is looked at, then used, and is still the one after a restart`() {
        app { state ->
            state.findServer(" http://${other.address}/ ")
            waitFor("the server") { state.server.value.found != null }
            assertEquals("Bo's place", state.server.value.found!!.name)
            assertNull(state.server.value.current, "looking is not using")
            state.forgetFoundServer()
            state.moveTo(other)
            assertEquals("http://${other.address}/together", state.together.value.address)

            state.signUpToNoctorium("ada@example.com", "long enough password", "Ada")
            waitFor("the refusal") { "invite code" in state.account.value.message.orEmpty() }
            state.signUpToNoctorium("ada@example.com", "long enough password", "Ada", "letmein")
            waitFor("signing up") { state.account.value.signedIn }
            assertEquals("Ada of Bo's place", state.account.value.user!!.displayName)
            // An account is on one server: no moving while signed in.
            state.useServer(null)
            assertEquals("Bo's place", state.server.value.current?.name)
        }
        app { state ->
            waitFor("being signed in") { state.account.value.signedIn }
            assertEquals("Bo's place", state.server.value.current?.name)
            state.signOutOfNoctorium()
            waitFor("the sign-in gone") { secrets.get("noctorium.session_token") == null }
            assertEquals("Bo's place", state.server.value.current?.name, "signing out is not leaving the server")
            state.useServer(null)
            waitFor("Noctorium's own") { state.server.value.current == null && !state.server.value.looking }
            state.logInToNoctorium("ada@example.com", "long enough password")
            waitFor("signing in") { state.account.value.signedIn }
            assertEquals("Ada of Ours", state.account.value.user!!.displayName)
            waitFor("the username, which signing in does not answer") { state.account.value.user?.username == "ada" }
        }
        assertTrue(ours.asked.none { it.second == other.token }, ours.asked.toString())
        assertTrue(other.asked.none { it.second == ours.token }, other.asked.toString())
    }

    /** A request made while signed in, sent after the listener signed out and moved. */
    @Test
    fun `a sign-in goes to its own server alone, for the account and for rooms`() = runBlocking {
        fun at(service: Service) = "http://${service.address}".let { NoctoriumServer(service.name, null, it, it, "$it/together", "open") }
        val account = NoctoriumAccountClient("http://${ours.address}")
        val rooms = TogetherClient("http://${ours.address}/together", belongs = account::belongs)
        account.logIn("ada@example.com", "long enough password")
        assertNotNull(account.whoAmI(ours.token))
        account.server = at(other)
        rooms.server = at(other)
        assertNull(account.whoAmI(ours.token))
        assertFailsWith<TogetherRefused> { rooms.leave(ours.token, "ABCDEF") }
        assertFailsWith<TogetherRefused> { rooms.listen(ours.token, "ABCDEF") {} }
        assertTrue(other.asked.isEmpty(), other.asked.toString())
        account.logIn("ada@example.com", "long enough password")
        assertNotNull(account.whoAmI(other.token))
        account.server = null
        assertNotNull(account.whoAmI(ours.token))
        assertNull(account.whoAmI(other.token))
        assertTrue(ours.asked.none { it.second == other.token }, ours.asked.toString())
    }

    /** With no connection at launch nobody is signed in, yet the sign-in is kept: it must not follow to another server. */
    @Test
    fun `a sign-in kept while its server was away never reaches another`() {
        secrets.put("noctorium.session_token", "kept for later")
        app { state ->
            waitFor("the question") { ours.asked.any { it.first == "/api/auth/me" } }
            state.moveTo(other)
            assertNull(secrets.get("noctorium.session_token"))
            state.useNoctoriumSession("kept for later")
            waitFor("the answer") { state.account.value.message != null }
        }
        assertTrue(other.asked.none { it.second == "kept for later" }, other.asked.toString())
    }

    @Test
    fun `a server cannot open a page that is not its own to sign in at`() = app { state ->
        state.moveTo(other)
        state.startDeviceSignIn()
        waitFor("the refusal") { state.account.value.message != null }
        assertNull(state.account.value.deviceSignIn)
    }

    @Test
    fun `a link to a room on another server says so`() = app { state ->
        secrets.put("noctorium.session_token", ours.token)
        state.joinRoom("https://music.example.com/together/ABCDEF")
        waitFor("the answer") { "another server" in state.together.value.message.orEmpty() }
    }

    @Test
    fun `what a server says of itself is believed only so far`() {
        var said = ""
        val http = Http(
            OkHttpClient.Builder().addInterceptor { chain ->
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(if (said.isEmpty()) 404 else 200).message("")
                    .body(said.toResponseBody("application/json".toMediaType())).build()
            }.build(),
        )
        fun ask(typed: String, body: String = said): ServerAnswer { said = body; return runBlocking { findNoctoriumServer(typed, http) } }
        fun about(domain: String = "music.example.com", account: String = "https://music.example.com", version: Int = 1) =
            """{"noctorium":$version,"domain":"$domain","name":"Bo's\n place","account":"$account","stats":"https://music.example.com","together":"https://music.example.com/together","signups":"whatever"}"""

        val found = ask(" HTTPS://Music.Example.com/login ", about()) as ServerAnswer.Found
        assertEquals("music.example.com", found.server.domain)
        assertEquals("open", found.server.signups)
        assertEquals("Bo's place", found.server.name)
        assertEquals(ServerAnswer.OurOwn, ask("noctorium.xyz"))
        assertEquals(ServerAnswer.OurOwn, ask("https://account.noctorium.xyz"))
        for (wrong in listOf(about(domain = "noctorium.xyz"), about(account = "http://music.example.com"), about(account = "https://me@music.example.com"), about(account = "ftp://x"), "{}", "[1]", "<html>", "")) {
            assertTrue(ask("music.example.com", wrong) is ServerAnswer.No, wrong)
        }
        assertTrue("newer" in (ask("music.example.com", about(version = 2)) as ServerAnswer.No).why)
        for (odd in listOf("", "music", "10.0.0.1", "a b.com", "music.example.com:8443")) assertTrue(ask(odd, about()) is ServerAnswer.No, odd)
    }
}
