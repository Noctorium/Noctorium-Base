package app.noctorium.discord

import app.noctorium.language.t
import app.noctorium.playback.PlaybackState
import app.noctorium.playback.PlaybackStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import java.time.Instant
import java.util.UUID

/**
 * Keeps Discord's card in step with playback.
 *
 * Discord rate-limits activity updates, so this only sends when the payload actually changes and never more
 * often than [MINIMUM_INTERVAL_MS]. Connection is lazy and failure is quiet: a listener without Discord open
 * should never see an error about it.
 */
class DiscordPresenceManager(
    private val client: DiscordIpcClient = DiscordIpcClient(),
    private val nowEpochSeconds: () -> Long = { Instant.now().epochSecond },
    private val elapsedMillis: () -> Long = { System.currentTimeMillis() },
) : PresenceReporter {
    private val mutableStatus = MutableStateFlow(DiscordPresenceStatus())
    override val status: StateFlow<DiscordPresenceStatus> = mutableStatus.asStateFlow()

    private var settings = DiscordPresenceSettings()
    private var lastPayload: JsonObject? = null

    /** The next card goes out even if it is the last one again: that one was not taken, or no longer counts. */
    @Volatile private var resend = false

    /** The song on the card and when it started, by the clock. See [startOf]. */
    private var started: Pair<String, Long>? = null
    private var lastSentAt = 0L
    private var updateJob: Job? = null

    override fun apply(settings: DiscordPresenceSettings, playback: PlaybackState, scope: CoroutineScope) {
        val changed = this.settings != settings
        this.settings = settings
        if (changed) {
            // Force the next publish through, since the shape of the card may have changed entirely.
            resend = true
            if (!settings.enabled) {
                scope.launch { clear() }
                return
            }
        }
        publish(playback, scope)
    }

    override fun publish(playback: PlaybackState, scope: CoroutineScope) {
        if (!settings.enabled) return
        val playing = playback.status == PlaybackStatus.PLAYING
        // Nothing on, nothing on the card: left up, Discord ran the last song to its end and kept it there. Idle with a
        // song still named is that song over, and no other after it.
        val activity = playback.track?.takeIf { playback.status != PlaybackStatus.IDLE }?.let { track ->
            buildPresenceActivity(
                settings = settings,
                track = track,
                positionMs = playback.positionMs,
                durationMs = playback.durationMs,
                playing = playing,
                nowEpochSeconds = startOf(track.queueKey, playback.positionMs) + playback.positionMs / 1_000,
            )
        }
        if (activity == lastPayload && !resend) return
        resend = false
        lastPayload = activity
        mutableStatus.update { it.copy(preview = activity.toPreview()) }

        // A change arriving inside the throttle window is held back, not thrown away. Discarding it loses
        // a pause outright: the position stops changing the moment playback does, so nothing arrives
        // afterwards to carry the change through, and the card is left with a bar running on its own.
        // Cancelling any waiting send first means a newer state simply replaces an older one still queued.
        // The card is not taken away at once: between two songs there is often nothing on for a moment.
        val wait = maxOf(MINIMUM_INTERVAL_MS - (elapsedMillis() - lastSentAt), if (activity == null) BEFORE_HIDING_MS else 0)
        updateJob?.cancel()
        updateJob = scope.launch {
            if (wait > 0) delay(wait)
            if (activity == null && !client.connected) return@launch
            lastSentAt = elapsedMillis()
            if (!client.connected && !client.connect(settings.resolvedApplicationId())) {
                resend = true
                mutableStatus.value = DiscordPresenceStatus(
                    connected = false,
                    lastMessage = t("Discord is not running, or the desktop client is not signed in."),
                    preview = mutableStatus.value.preview,
                )
                return@launch
            }
            val sent = client.setActivity(activity, UUID.randomUUID().toString())
            if (!sent) resend = true
            mutableStatus.update { it.copy(
                connected = sent,
                lastMessage = when {
                    !sent -> t("Discord closed the connection.")
                    activity == null -> t("Activity hidden.")
                    else -> t("Your activity is live on Discord.")
                },
            ) }
        }
    }

    /**
     * When the song on now started, in seconds of the clock, and the same answer for as long as it plays on. Worked out
     * afresh each time it went back and forth by one, the clock and the song not turning a second at the same moment, and
     * every turn was a new card: more than Discord takes, which could then drop the one that said the song was over.
     */
    private fun startOf(song: String, positionMs: Long): Long {
        val now = nowEpochSeconds() - positionMs / 1_000
        started?.let { (which, at) -> if (which == song && kotlin.math.abs(now - at) <= SAME_START_SECONDS) return at }
        started = song to now
        return now
    }

    override suspend fun clear() {
        updateJob?.cancel()
        lastPayload = null
        if (client.connected) client.setActivity(null, UUID.randomUUID().toString())
        mutableStatus.value = DiscordPresenceStatus(connected = client.connected, lastMessage = t("Activity hidden."))
    }

    /** Tries a connection right away so the settings screen can report whether Discord answered. */
    override suspend fun testConnection(applicationId: String): String {
        client.disconnect()
        resend = true
        val connected = client.connect(applicationId)
        mutableStatus.update { it.copy(connected = connected) }
        return if (connected) {
            t("Connected to the Discord client.")
        } else {
            t("Could not reach Discord. Check that the desktop app is running and signed in.")
        }
    }

    override fun close() = client.disconnect()

    private companion object {
        /** Discord takes five activities in twenty seconds. */
        const val MINIMUM_INTERVAL_MS = 4_000L
        const val BEFORE_HIDING_MS = 1_000L

        /** Further than this from where the song was thought to have started is a seek, or a wait for the network. */
        const val SAME_START_SECONDS = 2
    }
}

internal fun JsonObject?.toPreview(): DiscordPreview? {
    if (this == null) return null
    fun text(name: String) = this[name]?.toString()?.trim('"').orEmpty()
    val assets = this["assets"] as? JsonObject
    val buttons = (this["buttons"] as? kotlinx.serialization.json.JsonArray)
        ?.mapNotNull { (it as? JsonObject)?.get("label")?.toString()?.trim('"') }
        .orEmpty()
    return DiscordPreview(
        details = text("details"),
        state = text("state"),
        largeText = assets?.get("large_text")?.toString()?.trim('"').orEmpty(),
        buttons = buttons,
    )
}
