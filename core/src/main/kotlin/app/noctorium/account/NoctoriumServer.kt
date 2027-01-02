package app.noctorium.account

import app.noctorium.language.t
import app.noctorium.net.Http
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URI

/** The domain of Noctorium's own server, which everybody is on who has chosen no other. */
const val NOCTORIUM_DOMAIN = "noctorium.xyz"

/**
 * A Noctorium server somebody else runs, as it says of itself at `/.well-known/noctorium`. One that answers only on
 * the computer it is on has no [domain], and its people cannot be found from anywhere else.
 */
@Serializable
data class NoctoriumServer(
    val name: String,
    val domain: String?,
    val account: String,
    val stats: String,
    val together: String,
    /** Who may make an account there: "open", "code" for whoever has its invite code, or "closed". */
    val signups: String = "open",
) {
    /** What it is called beside its name: where it is. */
    val address: String get() = domain ?: account.substringAfter("://")

    /** Who may make an account there, in words. */
    val signupsLine: String get() = when (signups) {
        "code" -> t("Making an account there needs an invite code from whoever runs it.")
        "closed" -> t("It takes no new accounts.")
        else -> t("Anyone can make an account there.")
    }
}

/** Looking for a server: it, or why it cannot be used, in words for the listener. */
sealed interface ServerAnswer {
    data class Found(val server: NoctoriumServer) : ServerAnswer
    /** Noctorium's own was typed: no other is wanted. */
    data object OurOwn : ServerAnswer
    data class No(val why: String) : ServerAnswer
}

/** Which server this app signs in to, and the one being looked at instead of it. [current] is null for Noctorium's own. */
data class ServerChoice(
    val current: NoctoriumServer? = null,
    val found: NoctoriumServer? = null,
    val looking: Boolean = false,
    val problem: String? = null,
) {
    /** What [username] is to people on other servers, or null where there are none. */
    fun fullName(username: String): String? = (if (current == null) NOCTORIUM_DOMAIN else current.domain)?.let { "@$username@$it" }
}

/** Before signing in to, or up on, a server somebody else runs. */
val OTHER_SERVER_ABOUT: String get() =
    t("This server is run by somebody else, not by Noctorium. Whoever runs it can see what is kept there: your name, email, playlists, likes and what you play. Choose one you trust.")

private val DOMAIN = Regex("""([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z][a-z0-9-]{0,61}[a-z0-9]""")
private val THIS_COMPUTER = Regex("""(localhost|127\.0\.0\.1)(:\d{1,5})?""")

/** Asks the server at [typed], a domain however it was written, what it is. */
suspend fun findNoctoriumServer(typed: String, http: Http = Http()): ServerAnswer {
    val place = typed.trim().lowercase().substringAfter("://").substringBefore('/').removePrefix("@").trimEnd('.')
    // A server being tried on this very computer has no certificate, and needs none.
    val here = THIS_COMPUTER.matches(place)
    if (place == NOCTORIUM_DOMAIN || place.endsWith(".$NOCTORIUM_DOMAIN")) return ServerAnswer.OurOwn
    if (!here && (place.length > 100 || !DOMAIN.matches(place))) return ServerAnswer.No(t("Type the server's address, like music.example.com."))

    val reply = http.send("${if (here) "http" else "https"}://$place/.well-known/noctorium", headers = mapOf("Accept" to "application/json"), timeoutSeconds = 12)
    if (reply.status == Http.UNREACHABLE) return ServerAnswer.No(t("{0} could not be reached. Check the address and your connection.", place))
    val none = ServerAnswer.No(t("There is no Noctorium server at {0}.", place))
    val said = reply.takeIf { it.ok }?.let { runCatching { Json.parseToJsonElement(it.body).jsonObject }.getOrNull() } ?: return none
    fun text(name: String) = runCatching { said[name]?.jsonPrimitive?.contentOrNull }.getOrNull()
    val version = runCatching { said["noctorium"]?.jsonPrimitive?.intOrNull }.getOrNull() ?: return none
    if (version != 1) return ServerAnswer.No(t("That server needs a newer Noctorium."))

    // Passwords go to these, so only to https, or to this computer itself where that is what was typed.
    fun service(name: String): String? = text(name)?.trimEnd('/')?.takeIf { url ->
        val uri = runCatching { URI(url) }.getOrNull() ?: return@takeIf false
        uri.host != null && uri.userInfo == null && uri.query == null && uri.fragment == null &&
            (uri.scheme == "https" || here && uri.scheme == "http" && THIS_COMPUTER.matches(uri.authority))
    }
    val domain = text("domain")
    if (if (here) domain != null && !DOMAIN.matches(domain) else domain != place) return none
    return ServerAnswer.Found(
        NoctoriumServer(
            name = text("name")?.filterNot(Char::isISOControl)?.trim()?.take(60)?.takeIf(String::isNotBlank) ?: place,
            domain = domain,
            account = service("account") ?: return none,
            stats = service("stats") ?: return none,
            together = service("together") ?: return none,
            signups = text("signups")?.takeIf { it in setOf("open", "code", "closed") } ?: "open",
        ),
    )
}
