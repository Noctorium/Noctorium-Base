package app.noctorium.together

import app.noctorium.language.t
import app.noctorium.domain.Track
import app.noctorium.playback.PlaybackStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlin.math.abs

/** This device's player, as much of it as a room needs. [app.noctorium.core.AppState] is one. */
interface TogetherHost {
    val status: PlaybackStatus

    /** How far into its song the player is at this moment. */
    val positionMs: Long

    /** Shows the room's queue as this player's, without touching what plays. */
    fun showQueue(tracks: List<Track>, index: Int)

    /** Starts the queue's song at [index], as [showQueue] last gave it, with whatever was playing silent meanwhile. */
    suspend fun start(index: Int)
    suspend fun pause()
    suspend fun resume()
    suspend fun seekTo(positionMs: Long)
    suspend fun stop()
}

/**
 * Being in a room: hearing from it, doing what its listeners do, and keeping this player where it is.
 *
 * The room never says where its song is, only where it was and when. This works out the rest by the server's clock,
 * and puts the player there when it has drifted further than anybody would hear.
 */
class TogetherManager(
    private val host: TogetherHost,
    private val token: () -> String?,
    private val scope: CoroutineScope,
    private val client: TogetherClient = TogetherClient(),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /** In no room, on the server the listener is on. */
    private fun none(message: String? = null) = TogetherState(message = message, address = client.address)

    private val mutableState = MutableStateFlow(none())
    val state: StateFlow<TogetherState> = mutableState.asStateFlow()

    private var job: Job? = null
    @Volatile private var offset = 0L

    /** The item the player was last given, and whether it was told to play: what it is compared with at each change. */
    @Volatile private var loaded: String? = null
    private var shown: List<RoomSong> = emptyList()
    private var wasPlaying = false
    private var seekAt = 0L
    private var measured = true
    private var lag = 0L

    fun create() = enter { signedIn -> client.create(signedIn) }

    /** Joins the room [text] names: its code, or its address. */
    fun join(text: String) {
        val code = roomCodeIn(text)
        when {
            code == null -> say(t("A room's code is six letters and numbers."))
            roomHostIn(text).let { it != null && it != roomHostIn("${client.address}/x") } ->
                say(t("That room is on another server. Listening together does not work across servers yet."))
            else -> enter { code }
        }
    }

    private fun enter(find: suspend (String) -> String) {
        val before = job
        job = scope.launch {
            before?.cancelAndJoin()
            mutableState.value = none().copy(busy = true)
            try {
                val signedIn = token() ?: throw TogetherRefused(t("Sign in to your Noctorium account to listen together."), over = true)
                val me = client.myId(signedIn)
                val code = find(signedIn)
                offset = client.clockOffset()
                mutableState.update { it.copy(myId = me) }
                stay(signedIn, code)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (why: Exception) {
                mutableState.value = none(why.message ?: t("The room could not be joined."))
            } finally {
                forget()
            }
        }
    }

    /** Until left, or over: listening, and starting again whenever the connection ends. */
    private suspend fun stay(token: String, code: String) = coroutineScope {
        val keeping = launch {
            while (true) {
                delay(KEEP_EVERY_MS)
                mutableState.value.view?.let { keep(it.room) }
            }
        }
        val telling = launch {
            while (true) {
                delay(CLOCK_AGAIN_MS)
                runCatching { offset = client.clockOffset() }
            }
        }
        try {
            var wait = 1_000L
            while (true) {
                try {
                    client.listen(token, code) { view ->
                        wait = 1_000L
                        take(view, live = true)
                    }
                    // The server ends each stream after a few minutes, and is asked for another.
                    delay(KEEP_EVERY_MS)
                    continue
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (refused: TogetherRefused) {
                    throw refused
                } catch (lost: Exception) {
                    // Never in it at all, rather than in it and cut off: nothing to wait for.
                    if (mutableState.value.view == null) throw lost
                }
                mutableState.update { it.copy(live = false) }
                delay(wait)
                wait = (wait * 2).coerceAtMost(15_000L)
            }
        } finally {
            keeping.cancel()
            telling.cancel()
            // Said without waiting for the connection to be noticed gone, so the others see it at once.
            withContext(NonCancellable) { runCatching { client.leave(token, code) } }
        }
    }

    private suspend fun take(view: RoomView, live: Boolean) {
        var newer = false
        mutableState.update { now ->
            newer = now.view == null || view.version >= now.view.version
            if (newer) now.copy(view = view, busy = false, live = live || now.live) else now
        }
        if (newer) keep(view.room)
    }

    private val mutex = Mutex()

    /** Makes the player what the room is. Every half second, and at once when the room changes. */
    private suspend fun keep(room: Room) {
        if (!mutex.tryLock()) return
        try {
            follow(room)
        } finally {
            mutex.unlock()
        }
    }

    private suspend fun follow(room: Room) {
        val now = clock()
        val tracks = room.queue.map { it.toTrack() }
        if (room.queue != shown || loaded != room.song?.item) {
            shown = room.queue
            // A song from a service this version does not know is left out, and the index moved to match.
            host.showQueue(tracks.filterNotNull(), if (room.song == null) -1 else tracks.take(room.at).count { it != null })
        }
        val song = room.song
        if (song == null) {
            if (loaded != null) host.stop()
            loaded = null
            wasPlaying = false
            return
        }
        val track = tracks[room.at]
        val wanted = room.positionAt(now + offset)
        if (song.item != loaded) {
            if (!room.playing) {
                // Nothing is started in a room that is paused; what was on before it stops.
                if (loaded != null || host.status == PlaybackStatus.PLAYING) host.pause()
                wasPlaying = false
                return
            }
            loaded = song.item
            wasPlaying = true
            seekAt = now
            measured = true
            if (track == null) host.stop() else host.start(tracks.take(room.at).count { it != null })
            return
        }
        if (room.playing != wasPlaying) {
            wasPlaying = room.playing
            if (!room.playing) {
                host.pause()
                // Everybody paused at the same place, so that they carry on from it.
                if (abs(host.positionMs - wanted) > CLOSE_ENOUGH_MS) host.seekTo(wanted)
                return
            }
            seekAt = now - SETTLE_MS
            host.resume()
        }
        // A player this listener paused by themselves -- a call, their headphones pulled out -- is left paused.
        if (!room.playing || host.status != PlaybackStatus.PLAYING) return
        val actual = host.positionMs
        if (!measured && now - seekAt > MEASURE_AFTER_MS) {
            lag = (lag + (wanted - actual) / 2).coerceIn(0, MOST_LAG_MS)
            measured = true
        }
        if (now - seekAt < SETTLE_MS || abs(wanted - actual) < CLOSE_ENOUGH_MS) return
        // Past its end, the song is over and somebody's player is about to say so.
        if (song.durationMs != null && wanted >= song.durationMs - 1_000) return
        seekAt = now
        measured = false
        host.seekTo(wanted + lag)
    }

    /** Back in time with the room, for a listener who paused by themselves and pressed play. */
    fun catchUp() {
        scope.launch {
            seekAt = 0
            host.resume()
        }
    }

    /** The room's song from the start of looking for it, for a listener whose player could not play it. */
    fun tryAgain() {
        loaded = null
        scope.launch { mutableState.value.view?.let { keep(it.room) } }
    }

    /** The player reached the end of its song: the room moves on, once, however many say so. */
    fun ended() {
        loaded?.let { send(RoomAction.item("ended", it), quiet = true) }
    }

    /** The room's item at [index] of the queue this player shows. */
    fun itemAt(index: Int): String? = shown.filter { it.toTrack() != null }.getOrNull(index)?.item

    private class Sent(val code: String, val action: JsonObject, val quiet: Boolean)

    /** One at a time, so that a room is told things in the order they were pressed. */
    private val outgoing = Channel<Sent>(Channel.UNLIMITED)

    init {
        scope.launch {
            for (sent in outgoing) {
                try {
                    val signedIn = token() ?: continue
                    if (mutableState.value.code != sent.code) continue
                    val view = client.act(signedIn, sent.code, sent.action)
                    if (mutableState.value.code == sent.code) take(view, live = false)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (why: Exception) {
                    if (!sent.quiet) say(why.message ?: t("The room did not take that."))
                }
            }
        }
    }

    fun send(action: JsonObject, quiet: Boolean = false) {
        mutableState.value.code?.let { outgoing.trySend(Sent(it, action, quiet)) }
    }

    fun say(message: String?) = mutableState.update { it.copy(message = message) }

    /** The client was pointed at another server: the next room's address is there. */
    fun moved() = mutableState.update { it.copy(address = client.address) }

    /** Leaves the room. The music plays on here, as this listener's own. */
    fun leave() {
        job?.cancel()
        mutableState.value = none()
    }

    private fun forget() {
        loaded = null
        shown = emptyList()
        wasPlaying = false
        mutableState.update { if (it.view == null && !it.busy) it else none(it.message) }
    }

    internal companion object {
        const val KEEP_EVERY_MS = 500L
        const val CLOCK_AGAIN_MS = 120_000L

        /** Closer than this nobody in another place hears. */
        const val CLOSE_ENOUGH_MS = 350L

        /** A seek is a moment of loading itself: another is not tried until it has settled. */
        const val SETTLE_MS = 3_000L
        const val MEASURE_AFTER_MS = 1_500L
        const val MOST_LAG_MS = 1_500L
    }
}
