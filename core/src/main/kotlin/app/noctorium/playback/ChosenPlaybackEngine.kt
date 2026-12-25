package app.noctorium.playback

import app.noctorium.language.t
import app.noctorium.domain.Track
import app.noctorium.settings.EqualizerSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

/**
 * The listener's choice of player: the standard one (mpv on a computer, Media3 on a phone) or Noctorium's own.
 *
 * Standard is the default, and stays the one in use until [useOurs] is set. Ours is built only the first time it is
 * wanted, and a change of choice is followed at the next song, never in the middle of one. A song ours cannot start --
 * a stream it does not read yet, a library missing on this device -- plays on the standard player instead, and
 * [fallback] says why, for the setting to show.
 *
 * Settings the player keeps (volume, mute, repeat, the equaliser and the rest) go to both, so whichever plays next
 * already has them; what ours does not do yet it ignores, as [PlaybackEngine]'s defaults do.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ChosenPlaybackEngine(
    private val standard: PlaybackEngine,
    /** Builds Noctorium's own player; may throw, when its library cannot be loaded here. */
    private val buildOurs: () -> PlaybackEngine,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) : PlaybackEngine {

    /** Whether the listener chose Noctorium's own player. Followed at the next song. */
    @Volatile var useOurs: Boolean = false

    private val mutableFallback = MutableStateFlow<String?>(null)

    /** Why the last song played on the standard player though ours was chosen; null when it did not. */
    val fallback: StateFlow<String?> = mutableFallback.asStateFlow()

    private var ours: PlaybackEngine? = null
    private var oursFailed: String? = null
    private val active = MutableStateFlow(standard)

    /** Which player is playing now: true for ours. The phone's media session follows it. */
    // Set with the switch itself, not derived on another thread: whoever reads it right after play() sees the truth.
    private val mutableOursActive = MutableStateFlow(false)
    val oursActive: StateFlow<Boolean> = mutableOursActive.asStateFlow()

    override val state: StateFlow<PlaybackState> = active.flatMapLatest { it.state }.stateIn(scope, SharingStarted.Eagerly, standard.state.value)
    override val analysis: StateFlow<AudioAnalysis?> = active.flatMapLatest { it.analysis }.stateIn(scope, SharingStarted.Eagerly, null)
    override val analysisKind: AudioAnalysisKind get() = active.value.analysisKind
    override val crossfades: Boolean get() = active.value.crossfades

    // What the player keeps, so ours starts with it when it is first built.
    private var volume: Float? = null
    private var muted: Boolean? = null
    private var looping: Boolean? = null

    /** Ours, built now if it has not been; null when it cannot be here. */
    private suspend fun oursOrNull(): PlaybackEngine? {
        ours?.let { return it }
        if (oursFailed != null) return null
        val built = runCatching(buildOurs).getOrElse {
            oursFailed = t("Noctorium player could not start on this device: {0}", it.message ?: it::class.simpleName)
            return null
        }
        volume?.let { built.setVolume(it) }
        muted?.let { built.setMuted(it) }
        looping?.let { built.setLooping(it) }
        ours = built
        return built
    }

    override suspend fun play(track: Track) {
        val wanted = if (useOurs) oursOrNull() else standard
        if (useOurs && wanted == null) mutableFallback.value = oursFailed
        val engine = wanted ?: standard
        switchTo(engine)
        if (engine === standard) {
            if (!useOurs) mutableFallback.value = null
            return standard.play(track)
        }
        try {
            engine.play(track)
            if (engine.state.value.status != PlaybackStatus.ERROR) {
                mutableFallback.value = null
                return
            }
            mutableFallback.value = t("Played with the standard player: {0}", engine.state.value.errorMessage ?: t("Noctorium player could not start this song"))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            mutableFallback.value = t("Played with the standard player: {0}", error.message ?: error::class.simpleName)
        }
        engine.stop()
        switchTo(standard)
        standard.play(track)
    }

    /** The other one stops first: two players never sound at once. */
    private suspend fun switchTo(engine: PlaybackEngine) {
        val was = active.value
        if (was === engine) return
        runCatching { was.stop() }
        active.value = engine
        mutableOursActive.value = engine !== standard
    }

    override suspend fun pause() = active.value.pause()
    override suspend fun resume() = active.value.resume()
    override suspend fun seekTo(positionMs: Long) = active.value.seekTo(positionMs)
    override suspend fun stop() = active.value.stop()

    private suspend fun both(call: suspend (PlaybackEngine) -> Unit) {
        call(standard)
        ours?.let { call(it) }
    }

    override suspend fun setVolume(value: Float) {
        volume = value
        both { it.setVolume(value) }
    }

    override suspend fun setMuted(muted: Boolean) {
        this.muted = muted
        both { it.setMuted(muted) }
    }

    override suspend fun setLooping(enabled: Boolean) {
        looping = enabled
        both { it.setLooping(enabled) }
    }

    override suspend fun setVolumeBoost(enabled: Boolean) = both { it.setVolumeBoost(enabled) }
    override suspend fun setVolumeBoostPercent(percent: Int) = both { it.setVolumeBoostPercent(percent) }
    override suspend fun setEqualizer(settings: EqualizerSettings) = both { it.setEqualizer(settings) }
    override suspend fun setSpeed(speed: Float) = both { it.setSpeed(speed) }
    override suspend fun setCrossfade(ms: Long) = both { it.setCrossfade(ms) }
    override suspend fun setAnalysis(wanted: AudioAnalysisKind) = both { it.setAnalysis(wanted) }

    override fun setSongCache(on: Boolean, maxBytes: Long) = standard.setSongCache(on, maxBytes)
    override fun songCacheBytes(): Long = standard.songCacheBytes()
    override fun clearSongCache() = standard.clearSongCache()
    override suspend fun loadAhead(track: Track, address: String) = standard.loadAhead(track, address)
    override suspend fun setSameLoudness(on: Boolean) = both { it.setSameLoudness(on) }
    override suspend fun setFollowed(on: Boolean) = both { it.setFollowed(on) }

    override fun close() {
        runCatching { standard.close() }
        runCatching { ours?.close() }
    }
}
