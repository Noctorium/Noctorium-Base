package app.noctorium.playback

import app.noctorium.language.t
import app.noctorium.domain.ProviderType
import app.noctorium.domain.Track
import app.noctorium.player.NoctoriumPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.nio.file.Path

/**
 * Noctorium's own player on a computer. Finds a song's audio exactly as [MpvPlaybackEngine] does -- a download first,
 * then the song cache, then the stream -- so the two always agree on what plays. What it does not do yet (equaliser,
 * booster, speed, crossfade, visualiser) it leaves to [PlaybackEngine]'s do-nothing defaults.
 */
class NoctoriumPlaybackEngine(
    private val resolver: YtDlpService,
    private val downloadedFile: (Track) -> Path? = { null },
    private val songCache: SongCache? = null,
) : PlaybackEngine {
    private val player = NoctoriumPlayer()
    private val mutableState = MutableStateFlow(PlaybackState())
    override val state: StateFlow<PlaybackState> = mutableState.asStateFlow()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val playMutex = Mutex()
    private var ticker: Job? = null

    private suspend fun mediaAddress(track: Track): Pair<String, Boolean> {
        (downloadedFile(track) ?: songCache?.file(track))?.let { return it.toString() to true }
        val address = if (track.provider == ProviderType.RADIO) track.sourceUrl else resolver.resolveAudio(track.sourceUrl)
        return address to false
    }

    override suspend fun play(track: Track) = playMutex.withLock {
        // Cancelled while it waited its turn: a song chosen since has played, and must not be stood down.
        currentCoroutineContext().ensureActive()
        ticker?.cancel()
        mutableState.update { it.copy(status = PlaybackStatus.RESOLVING, track = track, errorMessage = null, positionMs = 0, durationMs = track.durationMs ?: 0, loops = 0, format = null) }
        PlaybackLog.event("playback_requested", mapOf("track" to track.queueKey, "player" to "noctorium"))
        val failed = runCatching {
            val (address, file) = mediaAddress(track)
            if (file) {
                player.playFile(address, durationHintMs = track.durationMs ?: 0)
            } else {
                val agent = resolver.userAgentFor(address)
                player.playAddress(address, agent?.let { mapOf("User-Agent" to it) }.orEmpty(), durationHintMs = track.durationMs ?: 0)
            }
            // Until the song has started or said why not: a fallback to the standard player needs the answer now.
            var now = player.state()
            val until = System.currentTimeMillis() + START_TIMEOUT_MS
            while (now.status == NoctoriumPlayer.Status.LOADING || now.status == NoctoriumPlayer.Status.IDLE) {
                if (System.currentTimeMillis() > until) error("The song took too long to start.")
                delay(20)
                now = player.state()
            }
            if (now.status == NoctoriumPlayer.Status.ERROR) error(now.message ?: t("The song could not be played."))
            mutableState.update { it.from(now) }
        }.exceptionOrNull()
        if (failed != null) {
            player.stop()
            mutableState.update { it.copy(status = PlaybackStatus.ERROR, errorMessage = failed.message ?: t("Playback failed")) }
            PlaybackLog.event("playback_failed", mapOf("track" to track.queueKey, "player" to "noctorium", "message" to (failed.message ?: "unknown")))
            if (failed is kotlinx.coroutines.CancellationException) throw failed
            return@withLock
        }
        PlaybackLog.event("playback_started", mapOf("track" to track.queueKey, "player" to "noctorium"))
        follow()
    }

    /** The player's own state, four times a second, into the app's. */
    private fun follow() {
        ticker = scope.launch {
            while (isActive) {
                val now = player.state()
                mutableState.update { it.from(now) }
                if (now.status == NoctoriumPlayer.Status.ENDED || now.status == NoctoriumPlayer.Status.ERROR) break
                delay(250)
            }
        }
    }

    private fun PlaybackState.from(now: NoctoriumPlayer.State): PlaybackState = copy(
        status = when (now.status) {
            NoctoriumPlayer.Status.PLAYING, NoctoriumPlayer.Status.LOADING -> PlaybackStatus.PLAYING
            NoctoriumPlayer.Status.PAUSED -> PlaybackStatus.PAUSED
            NoctoriumPlayer.Status.ERROR -> PlaybackStatus.ERROR
            // The end of a song, the way the queue knows it: idle, with the song still in hand.
            NoctoriumPlayer.Status.ENDED, NoctoriumPlayer.Status.IDLE -> PlaybackStatus.IDLE
        },
        errorMessage = if (now.status == NoctoriumPlayer.Status.ERROR) t("Playback stopped. {0}", now.message.orEmpty()).trim() else null,
        positionMs = if (now.status == NoctoriumPlayer.Status.ENDED) maxOf(now.durationMs, durationMs) else now.positionMs,
        durationMs = now.durationMs.takeIf { it > 0 } ?: durationMs,
        loops = now.loops,
        format = StreamFormat(now.codec, now.sampleRate.takeIf { it > 0 }, now.channels.takeIf { it > 0 }, now.bitrateKbps?.let { it * 1000 }),
    )

    override suspend fun pause() {
        player.pause()
        mutableState.update { if (it.status == PlaybackStatus.PLAYING) it.copy(status = PlaybackStatus.PAUSED) else it }
    }

    override suspend fun resume() {
        player.resume()
        mutableState.update { if (it.status == PlaybackStatus.PAUSED) it.copy(status = PlaybackStatus.PLAYING) else it }
    }

    override suspend fun seekTo(positionMs: Long) {
        player.seek(positionMs)
        mutableState.update { it.copy(positionMs = positionMs) }
    }

    override suspend fun stop() {
        ticker?.cancel()
        player.stop()
        mutableState.update { it.copy(status = PlaybackStatus.IDLE, positionMs = 0) }
    }

    override suspend fun setVolume(value: Float) {
        player.volume = value
        mutableState.update { it.copy(volume = value) }
    }

    override suspend fun setMuted(muted: Boolean) {
        player.muted = muted
        mutableState.update { it.copy(isMuted = muted) }
    }

    override suspend fun setLooping(enabled: Boolean) {
        player.looping = enabled
    }

    /** No booster yet: the switch is shown as unavailable. */
    override suspend fun setVolumeBoost(enabled: Boolean) = mutableState.update { it.copy(volumeBoostAvailable = false) }
    override suspend fun setVolumeBoostPercent(percent: Int) = setVolumeBoost(percent > VolumeBoost.OFF_PERCENT)

    override fun close() {
        ticker?.cancel()
        player.close()
    }

    private companion object {
        const val START_TIMEOUT_MS = 30_000L
    }
}
