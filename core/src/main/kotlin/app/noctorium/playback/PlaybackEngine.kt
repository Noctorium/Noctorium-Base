package app.noctorium.playback

import app.noctorium.domain.Track
import app.noctorium.settings.EqualizerSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class PlaybackStatus { IDLE, RESOLVING, PLAYING, PAUSED, ERROR }

data class PlaybackState(
    val status: PlaybackStatus = PlaybackStatus.IDLE,
    val track: Track? = null,
    val errorMessage: String? = null,
    val volume: Float = .72f,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val isMuted: Boolean = false,
    /** Whether the booster is on: [volumeBoostPercent] above 100, or an engine's boost from before there were levels. */
    val volumeBoostEnabled: Boolean = false,
    /**
     * How many times the track has started over without being reloaded.
     *
     * Goes up by one each time a looping player reaches the end and carries on from the top. It is how
     * the rest of the application notices that a repeat happened -- a listen to count, a scrobble to
     * send -- now that repeating a track no longer means fetching it again. Zero for every new track.
     */
    val loops: Int = 0,
    /**
     * The booster's level in force, as a percentage of the amplitude: [VolumeBoost.OFF_PERCENT] when it is off,
     * up to [VolumeBoost.MAX_PERCENT]. An engine from before there were levels leaves this at 100 even with its
     * boost on, which is what [volumeBoostEnabled] is still there to say.
     */
    val volumeBoostPercent: Int = VolumeBoost.OFF_PERCENT,
    /**
     * Whether this player can boost at all. False where the sound is made somewhere Noctorium cannot reach --
     * Spotify playing in Spotify's own app -- so the booster can say so instead of moving a slider that does
     * nothing. See [VolumeBoost.UNAVAILABLE].
     */
    val volumeBoostAvailable: Boolean = true,
    /**
     * What is playing, as far as the player can tell -- codec, channels, sample rate, bitrate -- for the status
     * bar: [StreamFormat.describe] writes it out. Null until the player knows, and for a new song until it does.
     */
    val format: StreamFormat? = null,
) {
    val isPlaying: Boolean get() = status == PlaybackStatus.PLAYING
}

interface PlaybackEngine : AutoCloseable {
    val state: StateFlow<PlaybackState>
    suspend fun play(track: Track)
    suspend fun pause()
    suspend fun resume()
    suspend fun setVolume(value: Float)

    /**
     * The booster as a switch, from before it had levels. On is whatever level the engine last had above 100%
     * ([VolumeBoost.FIRST_PERCENT] the first time); [setVolumeBoostPercent] is what the application now calls.
     */
    suspend fun setVolumeBoost(enabled: Boolean)
    suspend fun setMuted(muted: Boolean)
    suspend fun seekTo(positionMs: Long)

    /**
     * Stops whatever is playing and lets go of it: the player goes idle with no track, as when the queue is
     * cleared or another device takes over. The Stop button is not this -- it is [AppState.stop], a pause back
     * at the start that keeps the song ready to play again.
     */
    suspend fun stop()

    /**
     * Whether the track that is playing should start again from the top when it ends.
     *
     * Repeat-one used to be done above the player: the track ended, the queue answered with the same
     * track, and it was resolved and loaded all over again -- several seconds of silence, a spinner, and
     * the network asked twice for what it had just handed over. Both players can do this themselves
     * without a gap, so they are told, and report each time round through [PlaybackState.loops]. An
     * engine that cannot loop leaves this alone, and the queue's way still works for it.
     */
    suspend fun setLooping(enabled: Boolean) {}

    /**
     * The listener's equaliser, to be applied from now on and to every track after. Told at start and on
     * every change. An engine with no way of shaping the sound -- a browser tab, say -- leaves this alone.
     */
    suspend fun setEqualizer(settings: EqualizerSettings) {}

    /**
     * How fast to play, 1 being as recorded: from now on, and for every track after. Pitch stays where it
     * is, so a faster podcast does not become a chipmunk. An engine that cannot change speed leaves this
     * alone.
     */
    suspend fun setSpeed(speed: Float) {}

    /**
     * Whether this engine can overlap two songs: the one playing fading out under the next fading in, when
     * [play] is called while a song still plays. The application starts the next song [setCrossfade] early only
     * for an engine that can; any other goes on playing each song to its end.
     */
    val crossfades: Boolean get() = false

    /** How long a crossfade lasts, 0 for none: from now on, for every change of song while one plays. */
    suspend fun setCrossfade(ms: Long) {}

    /** Keeping each song on the disk as it plays, to play it again at once and offline: on or off, and the room it has. */
    fun setSongCache(on: Boolean, maxBytes: Long) {}

    /** How much the kept songs take now; 0 for an engine that keeps none. */
    fun songCacheBytes(): Long = 0

    fun clearSongCache() {}

    /**
     * Saves [track] into the song cache now, from [address], so that playing it next starts from the disk. Nothing
     * for an engine with no cache, a song already kept, or an address that is not a single file. Cancellable.
     */
    suspend fun loadAhead(track: Track, address: String) {}

    /** "Same loudness": each song measured once and played at [SongLevels.TARGET_LUFS] from then on, from the next song. */
    suspend fun setSameLoudness(on: Boolean) {}

    /**
     * Whether anything follows the place in the song from moment to moment: the seek bar on the screen, or something that
     * acts on it. With nothing following, a player on a battery may say where it is less often. See [positionTickMs].
     */
    suspend fun setFollowed(on: Boolean) {}

    /**
     * The booster's level, from [VolumeBoost.OFF_PERCENT] (off) to [VolumeBoost.MAX_PERCENT], applied at once
     * -- without a gap where the engine can -- and to every track after. Always behind a limiter, so a high
     * level is loud and not broken. Told at start and on every change, like the equaliser.
     *
     * The default is for an engine written before there were levels: anything above 100% is its old boost
     * switched on, and its state goes on saying [PlaybackState.volumeBoostEnabled] with the percentage at 100.
     * An engine that cannot boost at all leaves [PlaybackState.volumeBoostAvailable] false.
     */
    suspend fun setVolumeBoostPercent(percent: Int) {
        setVolumeBoost(VolumeBoost.isOn(percent))
    }

    /**
     * The most this engine can tell about the sound it plays: a spectrum, levels, or nothing. A frame of
     * [analysis] says what it actually holds, which can be less -- mpv gives a spectrum for mono and stereo,
     * and levels for anything else.
     */
    val analysisKind: AudioAnalysisKind get() = AudioAnalysisKind.NONE

    /**
     * What the sound is doing now, measured from the audio itself, about [Visualiser.FRAMES_PER_SECOND] times
     * a second while something plays: band levels for a spectrum where the engine can see them, the channels'
     * levels where it can only see those, and null where it can see nothing, or nothing is playing.
     *
     * Measured only while something collects it, so a visualiser costs nothing when none is on screen, and
     * never by anything that changes what is heard. The default is an engine that cannot see the audio at all.
     */
    val analysis: StateFlow<AudioAnalysis?> get() = NoAnalysis.flow

    /**
     * How much of [analysis] is wanted: [AudioAnalysisKind.SPECTRUM] for bars, [AudioAnalysisKind.LEVELS] for
     * a level meter, which costs less to measure, and [AudioAnalysisKind.NONE] for none. Told at start and on
     * every change, from the visualiser the listener chose.
     */
    suspend fun setAnalysis(wanted: AudioAnalysisKind) {}
}

/** The analysis of an engine that cannot see the audio: always nothing. */
private object NoAnalysis {
    val flow: StateFlow<AudioAnalysis?> = MutableStateFlow<AudioAnalysis?>(null).asStateFlow()
}

/** The slowest Noctorium plays: half the recorded speed. */
const val MIN_SPEED = 0.5f

/** The fastest: double. Beyond it speech stops being words. */
const val MAX_SPEED = 2f

/** How long a player waits before saying again where it is: [often] while that is followed, or up to two seconds, and never past the song's end. */
fun positionTickMs(followed: Boolean, often: Long, state: PlaybackState): Long =
    when {
        followed -> often
        // A radio station, which has no end to be near.
        state.durationMs <= 0 -> UNFOLLOWED_TICK_MS
        else -> ((state.durationMs - state.positionMs) / 2).coerceIn(often, UNFOLLOWED_TICK_MS)
    }

private const val UNFOLLOWED_TICK_MS = 2_000L
