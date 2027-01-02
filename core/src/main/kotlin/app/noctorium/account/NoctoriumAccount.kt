package app.noctorium.account

import app.noctorium.language.t
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import app.noctorium.net.Http
import java.time.Instant

/** `NOCTORIUM_SERVICE_URL`: one server of one's own, or a preview, standing in for both of the addresses below. */
private fun serviceOverride(): String? = System.getenv("NOCTORIUM_SERVICE_URL")?.trim()?.trimEnd('/')?.takeIf(String::isNotBlank)

/** Listening statistics: listens reported, figures read, what is playing. The `noctorium-service` Vercel project. */
fun defaultServiceUrl(): String = serviceOverride() ?: "https://stats.noctorium.xyz"

/**
 * The Noctorium account: signing in, two-step verification, the Connect key, Last.fm and ListenBrainz. Since 0.39 its
 * own server; an app from before still asks the stats address, which passes those requests on to it.
 */
fun defaultAccountUrl(): String = serviceOverride() ?: "https://account.noctorium.xyz"

/** Someone signed in to the account service, with what the account screen needs: their picture, and which proofs a change asks for. */
data class NoctoriumUser(
    val id: Long,
    val email: String,
    val displayName: String,
    val avatarUrl: String? = null,
    val hasPassword: Boolean = true,
    val twoStep: TwoStep = TwoStep(),
    val linked: LinkedServices = LinkedServices(),
    /** What people find the account by; null from a service from before usernames. */
    val username: String? = null,
    /** Private: the rest of its profile is for its friends. */
    val private: Boolean = false,
    /** Whether the profile shows what is playing and was played, to whoever may see it. On unless turned off. */
    val shareListening: Boolean = true,
    /** Whether friends see what is playing in their Friends row, and may join the room it is played in. Off until switched on. */
    val friendsActivity: Boolean = false,
    /** Whether people on other Noctorium servers can find this account. On unless turned off. */
    val findable: Boolean = true,
    val friends: Int = 0,
    val followers: Int = 0,
    val following: Int = 0,
) {
    /** How many are in [list], for its tab. */
    fun count(list: PeopleList): Int = when (list) {
        PeopleList.FRIENDS -> friends
        PeopleList.FOLLOWERS -> followers
        PeopleList.FOLLOWING -> following
    }

    data class TwoStep(val totp: Boolean = false, val telegram: Boolean = false)
    data class LinkedServices(val discord: Boolean = false, val telegram: Boolean = false)
}

/** What a change on the account screen came to: the service's words when it said no, and the new token after an email or password change. */
data class ProfileChange(val error: String? = null, val token: String? = null, val deleted: Boolean = false)

/** What the listener has listened to, as the service counts it. */
data class ListeningStats(
    val streams: Int = 0,
    val uniqueTracks: Int = 0,
    val artists: Int = 0,
    val hours: Double = 0.0,
)

/** One finished listen, waiting to be reported. */
/** What is playing, for the Discord status and Telegram bio the account service shows. */
data class NowPlayingReport(
    val title: String,
    val artist: String,
    val album: String?,
    val artworkUrl: String?,
    val url: String?,
    val provider: String,
    val durationMs: Long,
    val positionMs: Long,
)

data class PlayReport(
    /** The player's own id for this listen, so a retry cannot be counted as a second one. */
    val clientId: String,
    val provider: String,
    val trackId: String,
    val title: String,
    val artist: String,
    val msPlayed: Long,
    val playedAt: Instant,
)

/**
 * Signing in from a browser: the code to show and the page to open, and the secret this app alone keeps to collect
 * its token with once the listener has allowed it there -- with Discord, Telegram or their email.
 */
data class DeviceSignInStart(
    val code: String,
    val pollToken: String,
    val url: String,
    val expiresInSeconds: Long,
    val intervalSeconds: Long,
)

/** What waiting for a browser sign-in came to. */
sealed interface DeviceSignInPoll {
    data object Waiting : DeviceSignInPoll
    data class SignedIn(val result: AccountResult.Success) : DeviceSignInPoll
    /** Expired, already used, or refused: the message says which, and the wait is over. */
    data class Over(val message: String) : DeviceSignInPoll
    /** The service could not be reached this time; worth asking again. */
    data object Unreachable : DeviceSignInPoll
}

/** Last.fm and ListenBrainz as linked to the account: what an app connects itself with when it signs in. */
data class LinkedScrobblers(
    val lastFmUsername: String? = null,
    val lastFmSessionKey: String? = null,
    val listenBrainzUsername: String? = null,
    val listenBrainzToken: String? = null,
)

/**
 * Two-step verification, asked for after the password: the ways the account can be verified ("totp" for an
 * authenticator app, "telegram" for a code the login bot sends), whether strict mode needs every one of them, what is
 * already proved, and the service's words about the last try, when there was one.
 */
data class VerificationChallenge(
    val ticket: String,
    val methods: List<String>,
    val strict: Boolean,
    val done: List<String> = emptyList(),
    val message: String? = null,
) {
    /** What is still to be given: in strict mode every way not yet proved, otherwise any one of them. */
    val stillNeeded: List<String> get() = if (strict) methods - done.toSet() else methods
}

sealed interface AccountResult {
    data class Success(val user: NoctoriumUser, val token: String) : AccountResult
    /** The service answered, and said no. The message is the service's own and is safe to show. */
    data class Refused(val message: String) : AccountResult
    /** The service could not be reached at all, which is a different problem from being refused. */
    data class Unreachable(val message: String) : AccountResult
    /** The password was right, and the account's two-step verification asks for a code before the token. */
    data class Verify(val challenge: VerificationChallenge) : AccountResult
}

/**
 * Talks to the Noctorium account service.
 *
 * The service is the same one the website uses, so an account made in either place works in both. Signing
 * in returns a token which stands in for the password from then on; the password itself is never stored,
 * and is not kept in memory beyond the one request that sends it.
 */
class NoctoriumAccountClient(
    private val baseUrl: String = defaultServiceUrl(),
    private val http: Http = Http(),
    /** Where sign-in and the account are asked: the account server, or [baseUrl] when a test or a server of one's own gives one. */
    private val accountUrl: String = if (baseUrl == defaultServiceUrl()) defaultAccountUrl() else baseUrl,
) {
    private val json = Json { ignoreUnknownKeys = true }

    /** A server somebody else runs, when the listener is on one: asked for everything in place of Noctorium's own. */
    @Volatile var server: NoctoriumServer? = null

    /** Each sign-in and the server it is for, "" being Noctorium's own. A request made before a move can be sent after it. */
    private val homes = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** Whether [token] may be sent to [at]. A sign-in not met before is [at]'s own from then on. */
    fun belongs(token: String, at: NoctoriumServer?): Boolean {
        val here = at?.account.orEmpty()
        return (homes.putIfAbsent(token, here) ?: here) == here
    }

    /**
     * Trimming happens here rather than being left to the caller.
     *
     * This is the boundary, and a stray space around an address would otherwise reach the service as a
     * different address. The password is never trimmed: whitespace inside it is part of it.
     */
    suspend fun signUp(email: String, password: String, displayName: String, inviteCode: String = ""): AccountResult =
        authenticate(
            "/api/auth/signup",
            buildJsonObject {
                put("email", email.trim())
                put("password", password)
                put("displayName", displayName.trim())
                if (inviteCode.isNotBlank()) put("inviteCode", inviteCode.trim())
            },
        )

    suspend fun logIn(email: String, password: String): AccountResult =
        authenticate(
            "/api/auth/login",
            buildJsonObject {
                put("email", email.trim())
                put("password", password)
            },
        )

    /** Confirms a stored token still stands, and says who it belongs to. */
    suspend fun whoAmI(token: String): NoctoriumUser? {
        val reply = send("GET", "/api/auth/me", token = token) ?: return null
        if (reply.first !in 200..299) return null
        return userFrom(parse(reply.second)?.get("user")?.jsonObject ?: return null)
    }

    /**
     * The key this account uses to recognise its own devices on a local network.
     *
     * Derived by the service from the same secret that signs tokens, so it is the same for every device
     * on the account and is stored nowhere. Asked for once after signing in and then kept, because Connect
     * is at its most useful when the internet is not working and would be worthless if it needed this
     * every time.
     */
    suspend fun connectKey(token: String): String? {
        val reply = send("GET", "/api/connect/key", token = token) ?: return null
        if (reply.first !in 200..299) return null
        return parse(reply.second)?.get("key")?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank)
    }

    /** The full statistics over [range], with days and hours [tzMinutes] east of UTC. */
    suspend fun fullStats(token: String, range: StatsRange, tzMinutes: Int, limit: Int = 10): AccountStats? {
        val reply = send("GET", "/api/stats?range=${range.code}&tz=$tzMinutes&limit=$limit", token = token) ?: return null
        if (reply.first !in 200..299) return null
        return AccountStats.parse(reply.second)
    }

    suspend fun stats(token: String): ListeningStats? {
        val reply = send("GET", "/api/stats", token = token) ?: return null
        if (reply.first !in 200..299) return null
        val body = parse(reply.second) ?: return null
        return ListeningStats(
            streams = body["streams"]?.jsonPrimitive?.intOrNull ?: 0,
            uniqueTracks = body["uniqueTracks"]?.jsonPrimitive?.intOrNull ?: 0,
            artists = body["artists"]?.jsonPrimitive?.intOrNull ?: 0,
            hours = body["hours"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
        )
    }

    /**
     * Reports finished listens.
     *
     * Returns whether the service took them. A false answer means they should be kept and offered again,
     * which is safe: each carries an id the service refuses a second time, so nothing is double counted.
     */
    suspend fun submit(plays: List<PlayReport>, token: String): Boolean {
        if (plays.isEmpty()) return true
        val body = buildJsonObject {
            put(
                "plays",
                buildJsonArray {
                    plays.forEach { play ->
                        add(
                            buildJsonObject {
                                put("clientId", play.clientId)
                                put("provider", play.provider)
                                put("trackId", play.trackId)
                                put("title", play.title)
                                put("artist", play.artist)
                                put("msPlayed", play.msPlayed)
                                put("playedAt", play.playedAt.toString())
                            },
                        )
                    }
                },
            )
        }
        val reply = send("POST", "/api/plays", token = token, body = body.toString()) ?: return false
        return reply.first in 200..299
    }

    /**
     * Says what is playing now -- or, with null, that nothing is -- for the listener's Discord status and Telegram
     * bio, which the account service passes to the servers that show them. Fire and forget: a missed one is
     * corrected by the next.
     */
    suspend fun nowPlaying(token: String, track: NowPlayingReport?, room: String? = null) {
        val body = buildJsonObject {
            room?.let { put("room", it) }
            if (track == null) {
                put("track", kotlinx.serialization.json.JsonNull)
            } else {
                put(
                    "track",
                    buildJsonObject {
                        put("title", track.title)
                        put("artist", track.artist)
                        track.album?.let { put("album", it) }
                        track.artworkUrl?.let { put("artworkUrl", it) }
                        track.url?.let { put("url", it) }
                        put("provider", track.provider)
                        if (track.durationMs > 0) put("durationMs", track.durationMs)
                        put("positionMs", track.positionMs)
                    },
                )
            }
        }
        send("POST", "/api/now-playing", token = token, body = body.toString())
    }

    /** What the account has linked; null when the service could not be reached or refused the token. */
    suspend fun scrobblers(token: String): LinkedScrobblers? {
        val reply = send("GET", "/api/scrobblers", token = token) ?: return null
        if (reply.first !in 200..299) return null
        val body = parse(reply.second) ?: return null
        fun part(name: String) = body[name] as? JsonObject
        val lastFm = part("lastfm")
        val listenBrainz = part("listenbrainz")
        return LinkedScrobblers(
            lastFmUsername = lastFm?.get("username")?.jsonPrimitive?.contentOrNull,
            lastFmSessionKey = lastFm?.get("sessionKey")?.jsonPrimitive?.contentOrNull,
            listenBrainzUsername = listenBrainz?.get("username")?.jsonPrimitive?.contentOrNull,
            listenBrainzToken = listenBrainz?.get("token")?.jsonPrimitive?.contentOrNull,
        )
    }

    /** Saves a connection made in this app to the account, for every other app to take. True when it was kept. */
    suspend fun saveLastFm(token: String, username: String, sessionKey: String): Boolean =
        send("PUT", "/api/scrobblers/lastfm", token, buildJsonObject { put("username", username); put("sessionKey", sessionKey) }.toString())
            ?.first in 200..299

    suspend fun saveListenBrainz(token: String, listenBrainzToken: String): Boolean =
        send("PUT", "/api/scrobblers/listenbrainz", token, buildJsonObject { put("token", listenBrainzToken) }.toString())
            ?.first in 200..299

    /** Home's Jump back in as the account has it, newest first; null when the service could not be reached or refused the token. */
    suspend fun recentSongs(token: String): List<app.noctorium.domain.Track>? = recentFrom(send("GET", "/api/account/recent", token))

    /** Adds [track], played [at], to the account's Jump back in, and returns the list as it now is. */
    suspend fun addRecentSong(token: String, track: app.noctorium.domain.Track, at: Instant): List<app.noctorium.domain.Track>? {
        val song = JsonObject(songJson(track) + ("playedAt" to kotlinx.serialization.json.JsonPrimitive(at.toString())))
        return recentFrom(send("PUT", "/api/account/recent", token, buildJsonObject { put("songs", buildJsonArray { add(song) }) }.toString()))
    }

    private fun recentFrom(reply: Pair<Int, String>?): List<app.noctorium.domain.Track>? {
        if (reply == null || reply.first !in 200..299) return null
        val songs = parse(reply.second)?.get("songs") as? kotlinx.serialization.json.JsonArray ?: return null
        return songs.mapNotNull { song -> (song as? JsonObject)?.let(::trackFrom) }
    }

    /** The playlists made with friends: [path] under `/api/playlists`, read, or posted to with a [body]. See [app.noctorium.playlists.SharedPlaylists]. */
    suspend fun sharedPlaylists(token: String, path: String, body: JsonObject?): app.noctorium.playlists.SharedReply {
        val reply = send(if (body == null) "GET" else "POST", "/api/playlists$path", token, body?.toString())
            ?: return app.noctorium.playlists.SharedReply(0, error = UNREACHABLE)
        val parsed = parse(reply.second)
        return app.noctorium.playlists.SharedReply(reply.first, parsed, refusal(reply, parsed).takeIf { reply.first !in 200..299 })
    }

    /** The settings the account keeps for its devices: see [app.noctorium.settings.SettingsSync]. */
    fun settingsStore(token: String) = object : app.noctorium.settings.SettingsStore {
        override suspend fun kept(): app.noctorium.settings.KeptSettings? {
            val reply = send("GET", "/api/account/settings", token) ?: return null
            if (reply.first !in 200..299) return null
            return app.noctorium.settings.KeptSettings((parse(reply.second) ?: return null)["settings"] as? JsonObject)
        }

        override suspend fun change(settings: app.noctorium.settings.NamedSettings, replace: Boolean): Boolean {
            val body = buildJsonObject { put("settings", JsonObject(settings)); if (replace) put("replace", true) }
            return send("PUT", "/api/account/settings", token, body.toString())?.first in 200..299
        }
    }

    /** The listener's own playlists, kept with the account where they chose that. */
    fun playlistCloud(token: String) = app.noctorium.playlists.AccountPlaylistCloud { method, path, body -> send(method, path, token, body) }

    suspend fun forgetSettings(token: String): Boolean = send("DELETE", "/api/account/settings", token)?.first in 200..299

    /** The friends who show what they play and are playing now, the latest first. */
    suspend fun friendsActivity(token: String): PeopleReply = people(send("GET", "/api/people?activity=now", token))

    /** One action of the account screen (see `/api/account/profile`): [fields] are sent as they are. */
    suspend fun changeProfile(token: String, action: String, fields: Map<String, String>): ProfileChange {
        val body = buildJsonObject { put("action", action); fields.forEach { (name, value) -> put(name, value) } }
        val at = server
        val reply = send("POST", "/api/account/profile", token, body.toString()) ?: return ProfileChange(error = UNREACHABLE)
        val parsed = parse(reply.second)
        if (reply.first !in 200..299) return ProfileChange(error = refusal(reply, parsed))
        return ProfileChange(token = parsed?.get("token")?.jsonPrimitive?.contentOrNull?.also { belongs(it, at) }, deleted = action == "delete")
    }

    /** A new profile picture, sent as the JPEG itself. */
    suspend fun uploadAvatar(token: String, jpeg: ByteArray): ProfileChange {
        val reply = send("POST", "/api/account/avatar", token, bytes = jpeg) ?: return ProfileChange(error = UNREACHABLE)
        return ProfileChange(error = refusal(reply, parse(reply.second)).takeIf { reply.first !in 200..299 })
    }

    // --- Other people: see [Person] ---

    suspend fun searchPeople(token: String, query: String): PeopleReply = people(send("GET", "/api/people?q=${java.net.URLEncoder.encode(query, "UTF-8")}", token))

    suspend fun people(token: String, list: PeopleList): PeopleReply = people(send("GET", "/api/people?list=${list.code}", token))

    /** One person, with the rest of their profile where the listener may see it. */
    suspend fun person(token: String, username: String): PeopleReply = people(send("GET", personPath(username), token))

    /** `follow`, `unfollow`, or `remove`, which takes them off the listener's own followers: the person as they then are. */
    suspend fun actOnPerson(token: String, username: String, action: String): PeopleReply =
        people(send("POST", personPath(username), token, buildJsonObject { put("action", action) }.toString()))

    private fun personPath(username: String) = "/api/people/${java.net.URLEncoder.encode(username, "UTF-8")}"

    private fun people(reply: Pair<Int, String>?): PeopleReply {
        if (reply == null) return PeopleReply(error = UNREACHABLE)
        val parsed = parse(reply.second)
        if (reply.first !in 200..299) return PeopleReply(error = refusal(reply, parsed))
        return runCatching {
            val one = parsed?.get("person")
            PeopleReply(
                if (one != null) listOf(json.decodeFromJsonElement(Person.serializer(), one))
                else json.decodeFromJsonElement(kotlinx.serialization.builtins.ListSerializer(Person.serializer()), parsed!!.getValue("people")),
            )
        }.getOrElse { PeopleReply(error = t("The service replied with something unexpected.")) }
    }

    /** Sends a Telegram code to prove a change with: null once sent, or the service's words for why not. */
    suspend fun sendProfileTelegramCode(token: String): String? {
        val reply = send("POST", "/api/account/security", token, buildJsonObject { put("action", "telegram-send") }.toString())
            ?: return UNREACHABLE
        return if (reply.first in 200..299) null else refusal(reply, parse(reply.second))
    }

    private fun refusal(reply: Pair<Int, String>, parsed: JsonObject?): String =
        parsed?.get("error")?.jsonPrimitive?.contentOrNull ?: t("The service refused that (HTTP {0}).", reply.first)

    /** Starts signing in from a browser: null when the service could not be reached or said no. */
    /** Null too where another server names a page that is not its own: it is opened in the browser. */
    suspend fun startDeviceSignIn(): DeviceSignInStart? = askDeviceSignIn()?.takeIf { start -> server?.let { start.url.startsWith("${it.account}/") } ?: true }

    private suspend fun askDeviceSignIn(): DeviceSignInStart? {
        val reply = send("POST", "/api/auth/device", body = "{}") ?: return null
        if (reply.first !in 200..299) return null
        val body = parse(reply.second) ?: return null
        return DeviceSignInStart(
            code = body["code"]?.jsonPrimitive?.contentOrNull ?: return null,
            pollToken = body["pollToken"]?.jsonPrimitive?.contentOrNull ?: return null,
            url = body["url"]?.jsonPrimitive?.contentOrNull ?: return null,
            expiresInSeconds = body["expiresIn"]?.jsonPrimitive?.longOrNull ?: 600,
            intervalSeconds = (body["interval"]?.jsonPrimitive?.longOrNull ?: 3).coerceIn(1, 30),
        )
    }

    suspend fun pollDeviceSignIn(pollToken: String): DeviceSignInPoll {
        val at = server
        val reply = send("GET", "/api/auth/device/poll?token=${java.net.URLEncoder.encode(pollToken, Charsets.UTF_8)}")
            ?: return DeviceSignInPoll.Unreachable
        val parsed = parse(reply.second)
        return when (reply.first) {
            202 -> DeviceSignInPoll.Waiting
            in 200..299 -> {
                val token = parsed?.get("token")?.jsonPrimitive?.contentOrNull
                val user = parsed?.get("user")?.jsonObject?.let(::userFrom)
                if (token.isNullOrBlank() || user == null) DeviceSignInPoll.Over(t("The service replied with something unexpected."))
                else DeviceSignInPoll.SignedIn(AccountResult.Success(user, token.also { belongs(it, at) }))
            }
            in 500..599 -> DeviceSignInPoll.Unreachable
            else -> DeviceSignInPoll.Over(
                parsed?.get("error")?.jsonPrimitive?.contentOrNull ?: t("That sign-in did not go through. Start again."),
            )
        }
    }

    /** Sends the Telegram code for [challenge]'s sign-in: null once sent, or the service's words for why not. */
    suspend fun sendTelegramCode(challenge: VerificationChallenge): String? {
        val reply = send("POST", "/api/auth/challenge/telegram", body = buildJsonObject { put("challenge", challenge.ticket) }.toString())
            ?: return t("Could not reach the Noctorium service.")
        if (reply.first in 200..299) return null
        return parse(reply.second)?.get("error")?.jsonPrimitive?.contentOrNull ?: t("The code could not be sent (HTTP {0}).", reply.first)
    }

    /**
     * The codes for [challenge]'s sign-in: whichever are given count. Success once enough is proved; [AccountResult.Verify]
     * again with what is proved so far and what was wrong; [AccountResult.Refused] once the sign-in has expired.
     */
    suspend fun verify(challenge: VerificationChallenge, totp: String? = null, telegram: String? = null, backup: String? = null): AccountResult =
        authenticate(
            "/api/auth/challenge/verify",
            buildJsonObject {
                put("challenge", challenge.ticket)
                totp?.takeIf(String::isNotBlank)?.let { put("totp", it.trim()) }
                telegram?.takeIf(String::isNotBlank)?.let { put("telegram", it.trim()) }
                backup?.takeIf(String::isNotBlank)?.let { put("backup", it.trim()) }
            },
        )

    private fun challengeFrom(parsed: JsonObject, message: String?): VerificationChallenge? {
        val ticket = parsed["challenge"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank) ?: return null
        fun list(name: String) = (parsed[name] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
        return VerificationChallenge(
            ticket = ticket,
            methods = list("methods"),
            strict = parsed["strict"]?.jsonPrimitive?.contentOrNull == "true",
            done = list("done"),
            message = message,
        )
    }

    private suspend fun authenticate(path: String, body: JsonObject): AccountResult {
        val at = server
        val reply = send("POST", path, body = body.toString())
            ?: return AccountResult.Unreachable(t("Could not reach the Noctorium service."))
        val parsed = parse(reply.second)
        // Two-step verification: the password was right, and a code comes next. The first answer's `error` is worded for
        // apps too old to ask for one; a later one's says what was wrong with the code, and is worth showing.
        val asked = parsed?.let { challengeFrom(it, it["error"]?.jsonPrimitive?.contentOrNull?.takeIf { path.endsWith("/verify") }) }
        if (asked != null) return AccountResult.Verify(asked)
        if (reply.first !in 200..299) {
            // The service words its own refusals, and they are written to be shown as they are.
            return AccountResult.Refused(
                parsed?.get("error")?.jsonPrimitive?.contentOrNull
                    ?: t("The service refused that (HTTP {0}).", reply.first),
            )
        }
        val token = parsed?.get("token")?.jsonPrimitive?.contentOrNull
        val user = parsed?.get("user")?.jsonObject?.let(::userFrom)
        if (token.isNullOrBlank() || user == null) {
            return AccountResult.Unreachable(t("The service replied with something unexpected."))
        }
        belongs(token, at)
        return AccountResult.Success(user, token)
    }

    private fun userFrom(node: JsonObject): NoctoriumUser? {
        val id = node["id"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: return null
        val email = node["email"]?.jsonPrimitive?.contentOrNull ?: return null
        val name = node["displayName"]?.jsonPrimitive?.contentOrNull ?: email.substringBefore('@')
        fun flag(part: String, name: String) = (node[part] as? JsonObject)?.get(name)?.jsonPrimitive?.contentOrNull == "true"
        fun count(of: String) = (node["people"] as? JsonObject)?.get(of)?.jsonPrimitive?.intOrNull ?: 0
        return NoctoriumUser(
            id, email, name,
            avatarUrl = node["avatarUrl"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank),
            // An older service does not say; a password is then the likelier answer, and the field is only offered.
            hasPassword = node["hasPassword"]?.jsonPrimitive?.contentOrNull != "false",
            twoStep = NoctoriumUser.TwoStep(flag("twoStep", "totp"), flag("twoStep", "telegram")),
            linked = NoctoriumUser.LinkedServices(flag("linked", "discord"), flag("linked", "telegram")),
            username = node["username"]?.jsonPrimitive?.contentOrNull,
            private = node["private"]?.jsonPrimitive?.contentOrNull == "true",
            shareListening = node["shareListening"]?.jsonPrimitive?.contentOrNull != "false",
            friendsActivity = node["friendsActivity"]?.jsonPrimitive?.contentOrNull == "true",
            findable = node["findable"]?.jsonPrimitive?.contentOrNull != "false",
            friends = count("friends"),
            followers = count("followers"),
            following = count("following"),
        )
    }

    private companion object {
        val UNREACHABLE: String get() = t("Could not reach the Noctorium service.")
    }

    private fun parse(body: String): JsonObject? =
        runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()

    /**
     * One request to the Noctorium service.
     *
     * Null means the service could not be reached at all, which every caller treats differently from a
     * refusal: a listen that could not be reported is kept and offered again, whereas one the service
     * rejected is not.
     */
    private suspend fun send(
        method: String,
        path: String,
        token: String? = null,
        body: String? = null,
        bytes: ByteArray? = null,
    ): Pair<Int, String>? {
        // Listening goes to the stats server; signing in and everything else about the account, to the account server.
        val stats = listOf("/api/stats", "/api/plays", "/api/now-playing", "/api/scrobble").any { path == it || path.startsWith("$it?") }
        val other = server
        if (!token.isNullOrBlank() && !belongs(token, other)) return null
        val reply = http.send(
            url = "${if (stats) other?.stats ?: baseUrl else other?.account ?: accountUrl}$path",
            method = method,
            headers = buildMap {
                put("Accept", "application/json")
                token?.takeIf(String::isNotBlank)?.let { put("Authorization", "Bearer $it") }
            },
            body = body,
            bytes = bytes,
            contentType = if (bytes != null) "image/jpeg" else "application/json; charset=utf-8",
        )
        return if (reply.status == Http.UNREACHABLE) null else reply.status to reply.body
    }
}

/** A song as the account server keeps one: enough for any app to show it and play it again. */
internal fun songJson(track: app.noctorium.domain.Track): JsonObject = buildJsonObject {
    put("provider", track.provider.name)
    put("id", track.id)
    put("title", track.title)
    put("artist", track.artistLine)
    track.artworkUrl?.let { put("artworkUrl", it) }
    put("sourceUrl", track.sourceUrl)
    track.durationMs?.let { put("durationMs", it) }
}

/** [songJson] read back; null for a song of a service this build does not know, from a newer app. */
internal fun trackFrom(song: JsonObject): app.noctorium.domain.Track? {
    fun text(name: String) = song[name]?.jsonPrimitive?.contentOrNull
    val provider = text("provider")?.let { name -> app.noctorium.domain.ProviderType.entries.firstOrNull { it.name == name } } ?: return null
    return app.noctorium.domain.Track(
        provider = provider,
        id = text("id") ?: return null,
        title = text("title") ?: return null,
        artists = text("artist")?.takeIf(String::isNotBlank)?.let { listOf(app.noctorium.domain.Artist("", it, provider)) }.orEmpty(),
        durationMs = song["durationMs"]?.jsonPrimitive?.longOrNull,
        artworkUrl = text("artworkUrl"),
        sourceUrl = text("sourceUrl") ?: return null,
    )
}
