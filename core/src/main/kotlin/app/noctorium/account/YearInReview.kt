package app.noctorium.account

import app.noctorium.language.t

/**
 * The year in review: a few pages from the account's stats -- what the stats service worked out from every device,
 * nothing counted here. Over the last twelve months; a year with too few plays is shown as the last month instead.
 */
data class YearInReview(
    /** "Your year" or "Your month": what the pages are over. */
    val span: String,
    val hours: Int,
    val streams: Int,
    val songs: Int,
    val topTracks: List<AccountStats.TopTrack>,
    val topArtists: List<AccountStats.TopArtist>,
    /** The service played most, by name, and its share of the plays out of a hundred. */
    val topService: Pair<String, Int>?,
    /** The most days in a row with something played, over the whole history. */
    val longestStreak: Int,
    /** 0 to 23. */
    val busiestHour: Int?,
    /** 1 for Monday to 7 for Sunday. */
    val busiestDay: Int?,
) {
    companion object {
        /** Fewer plays than this is not a year to look back on. */
        const val MIN_STREAMS = 20

        /** The pages for [stats] over [span], or null when there are too few plays. */
        fun from(stats: AccountStats, span: String): YearInReview? {
            if (stats.streams < MIN_STREAMS) return null
            val services = stats.services
            return YearInReview(
                span = span,
                hours = (stats.msPlayed / 3_600_000).toInt(),
                streams = stats.streams,
                songs = stats.uniqueTracks,
                topTracks = stats.topTracks.take(5),
                topArtists = stats.topArtists.take(5),
                topService = services.firstOrNull()?.let { (name, plays) -> name to plays * 100 / services.sumOf { it.second }.coerceAtLeast(1) },
                longestStreak = stats.streak.longest,
                busiestHour = stats.hourly.filter { it.streams > 0 }.maxByOrNull { it.streams }?.hour,
                busiestDay = stats.weekdays.filter { it.streams > 0 }.maxByOrNull { it.streams }?.day,
            )
        }

        /** "9 pm" for 21. */
        fun hourName(hour: Int): String = when (hour) {
            0 -> t("midnight")
            12 -> t("noon")
            // Both clocks, for a language to keep the one it uses.
            else -> if (hour < 12) t("{0} am", (hour + 11) % 12 + 1, hour) else t("{0} pm", (hour + 11) % 12 + 1, hour)
        }

        fun dayName(day: Int): String = listOf(t("Monday"), t("Tuesday"), t("Wednesday"), t("Thursday"), t("Friday"), t("Saturday"), t("Sunday")).getOrElse(day - 1) { "" }
    }
}
