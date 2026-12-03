package app.noctorium.playback

/** When one song fades into the next. The fading itself is each player's: see [PlaybackEngine.crossfades]. */
object Crossfade {
    const val MAX_SECONDS = 12

    /** What Settings offers, Off first. */
    val CHOICES: List<Int> = listOf(0, 1, 2, 3, 4, 5, 6, 8, 10, 12)

    /**
     * Whether the next song should start now, [seconds] before this one ends, so the two overlap.
     *
     * Not for a song too short to fade out of and back into ([seconds] three times over), not for a stream with
     * no end, and never inside an album or on repeat-one, where the next song is the record's or this one again.
     */
    fun startNextNow(
        state: PlaybackState,
        seconds: Int,
        hasNext: Boolean,
        inAlbum: Boolean,
        repeatOne: Boolean,
    ): Boolean {
        val fadeMs = seconds.coerceIn(0, MAX_SECONDS) * 1_000L
        return fadeMs > 0 && hasNext && !inAlbum && !repeatOne &&
            state.status == PlaybackStatus.PLAYING && state.track != null &&
            state.durationMs >= fadeMs * 3 && state.positionMs >= state.durationMs - fadeMs
    }
}
