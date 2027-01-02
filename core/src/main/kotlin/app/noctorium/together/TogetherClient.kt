package app.noctorium.together

import app.noctorium.account.NoctoriumServer
import app.noctorium.language.t
import app.noctorium.net.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/** A room said no. [over]: being in it is, too -- it has ended, or the account is signed out. */
class TogetherRefused(message: String, val over: Boolean) : Exception(message)

/** Talks to the Listen Together server, as the account whose token it is given. */
class TogetherClient(
    private val baseUrl: String = defaultListenUrl(),
    private val http: Http = Http(),
    private val streams: OkHttpClient = Http.shared,
    private val clock: () -> Long = System::currentTimeMillis,
    /** Whether a sign-in is for that server: leaving a room can be sent after the listener has moved to another. */
    private val belongs: (token: String, server: NoctoriumServer?) -> Boolean = { _, _ -> true },
) {
    private val json = Json { ignoreUnknownKeys = true }

    /** A server somebody else runs, when the listener is on one. */
    @Volatile var server: NoctoriumServer? = null

    val address: String get() = addressFor(null)

    /** Where to ask, with [token] when there is one. */
    private fun addressFor(token: String?): String {
        val at = server
        if (token != null && !belongs(token, at)) throw TogetherRefused(t("Sign in to your Noctorium account to listen together."), over = true)
        return at?.together ?: baseUrl
    }

    private suspend fun ask(method: String, path: String, token: String?, body: String? = null): JsonObject {
        val headers = buildMap {
            put("Accept", "application/json")
            token?.let { put("Authorization", "Bearer $it") }
        }
        val reply = http.send(addressFor(token) + path, method, headers, body = body, timeoutSeconds = 12)
        if (reply.status == Http.UNREACHABLE) throw IOException(t("The room could not be reached. Check your connection."))
        val said = runCatching { json.parseToJsonElement(reply.body).jsonObject }.getOrNull()
        if (!reply.ok) {
            throw TogetherRefused(
                said?.get("error")?.jsonPrimitive?.contentOrNull ?: t("Listen Together answered {0}.", reply.status),
                over = reply.status == 401 || reply.status == 404,
            )
        }
        return said ?: throw IOException(t("Listen Together said something that was not understood."))
    }

    /** The listener's id, as rooms know them. */
    suspend fun myId(token: String): Long =
        ask("GET", "/api/me", token)["user"]?.jsonObject?.get("id")?.jsonPrimitive?.longOrNull ?: throw IOException(t("Listen Together did not say who you are."))

    suspend fun create(token: String): String =
        ask("POST", "/api/rooms", token, "{}")["code"]?.jsonPrimitive?.contentOrNull ?: throw IOException(t("The room could not be made."))

    suspend fun act(token: String, code: String, action: JsonObject): RoomView = view(ask("POST", "/api/rooms/$code", token, action.toString()))

    suspend fun leave(token: String, code: String) {
        ask("DELETE", "/api/rooms/$code", token)
    }

    private fun view(said: JsonObject): RoomView = json.decodeFromJsonElement(RoomView.serializer(), said)

    /** How far the server's clock is ahead of this one's, from the quickest of a few answers: the least guessed at. */
    suspend fun clockOffset(): Long {
        var best = Long.MAX_VALUE
        var offset = 0L
        repeat(CLOCK_READINGS) {
            val sent = clock()
            val server = ask("GET", "/api/time", null)["now"]?.jsonPrimitive?.longOrNull ?: return@repeat
            val received = clock()
            if (received - sent < best) {
                best = received - sent
                offset = server - (sent + received) / 2
            }
        }
        return offset
    }

    /** Joins [code] and tells [onView] of the room at each change, until the server ends the stream. */
    suspend fun listen(token: String, code: String, onView: suspend (RoomView) -> Unit): Unit = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${addressFor(token)}/api/rooms/$code/events")
            .header("Authorization", "Bearer $token")
            .header("Accept", "text/event-stream")
            .build()
        // The server says it is there every twenty seconds, so twice that without a word is a lost connection.
        val call = streams.newBuilder().readTimeout(45, TimeUnit.SECONDS).callTimeout(0, TimeUnit.SECONDS).build().newCall(request)
        // A read waits in the socket, which leaving the room has to be able to end.
        val watch = launch {
            try {
                awaitCancellation()
            } finally {
                call.cancel()
            }
        }
        try {
            call.execute().use { reply ->
                if (!reply.isSuccessful) {
                    val said = runCatching { json.parseToJsonElement(reply.body?.string().orEmpty()).jsonObject["error"]?.jsonPrimitive?.contentOrNull }.getOrNull()
                    if (reply.code == 401 || reply.code == 404) throw TogetherRefused(said ?: t("That room has ended."), over = true)
                    throw IOException(said ?: t("Listen Together answered {0}.", reply.code))
                }
                val lines = reply.body!!.source()
                var event = ""
                while (true) {
                    val line = lines.readUtf8Line() ?: return@use
                    currentCoroutineContext().ensureActive()
                    when {
                        line.startsWith("event:") -> event = line.substringAfter(':').trim()
                        line.startsWith("data:") -> {
                            if (event == "ended") throw TogetherRefused(t("The room has ended."), over = true)
                            runCatching { view(json.parseToJsonElement(line.substringAfter(':')).jsonObject) }.getOrNull()?.let { onView(it) }
                        }
                        line.isEmpty() -> event = ""
                    }
                }
            }
        } finally {
            watch.cancel()
        }
    }

    private companion object {
        const val CLOCK_READINGS = 5
    }
}
