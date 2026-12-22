package app.noctorium.update

/**
 * When the next look for something newer is due: [everyMs] after the last one that got an answer.
 *
 * By the clock on the wall and not a timer, because Android stops timers while the phone sleeps. One that got no
 * answer does not count, so a phone that was offline asks again. Not kept between launches: each launch looks once.
 */
class UpdateClock(
    private val everyMs: Long = EVERY_MS,
    private val now: () -> Long = System::currentTimeMillis,
) {
    @Volatile private var answeredAt: Long? = null

    /** An answer in the future means the clock was moved back, which is no reason to stop asking. */
    fun due(): Boolean {
        val last = answeredAt ?: return true
        val now = now()
        return now - last >= everyMs || last > now
    }

    fun answered() {
        answeredAt = now()
    }

    companion object {
        const val EVERY_MS = 6 * 60 * 60_000L
        /** How often an app left open asks whether one is due. */
        const val LOOK_MS = 15 * 60_000L
    }
}