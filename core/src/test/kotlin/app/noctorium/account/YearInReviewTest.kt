package app.noctorium.account

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class YearInReviewTest {
    // A saved reply from the stats service, cut down to what the pages read.
    private val reply = """
        {"streams":120,"uniqueTracks":80,"artists":30,"msPlayed":25200000,
         "byProvider":[{"provider":"YOUTUBE_MUSIC","streams":60},{"provider":"YOUTUBE_VIDEO","streams":30},{"provider":"SOUNDCLOUD","streams":30}],
         "topTracks":[{"title":"A","artist":"X","streams":9},{"title":"B","artist":"Y","streams":8},{"title":"C","artist":"Z","streams":7},
                      {"title":"D","artist":"X","streams":6},{"title":"E","artist":"X","streams":5},{"title":"F","artist":"X","streams":4}],
         "topArtists":[{"artist":"X","streams":40}],
         "hourly":[{"hour":9,"streams":3},{"hour":21,"streams":40}],
         "weekdays":[{"day":5,"streams":50},{"day":1,"streams":10}],
         "streak":{"current":2,"longest":17},"unknownField":true}
    """.trimIndent()

    @Test
    fun readsThePagesFromTheStats() {
        val review = YearInReview.from(AccountStats.parse(reply)!!, "Your year")!!
        assertEquals(7, review.hours)
        assertEquals(listOf("A", "B", "C", "D", "E"), review.topTracks.map { it.title })
        assertEquals("YouTube Music" to 75, review.topService)
        assertEquals(17, review.longestStreak)
        assertEquals(21, review.busiestHour)
        assertEquals("9 pm", YearInReview.hourName(21))
        assertEquals("Friday", YearInReview.dayName(review.busiestDay!!))
    }

    @Test
    fun tooFewPlaysIsNoYear() {
        assertNull(YearInReview.from(AccountStats(streams = 5), "Your year"))
    }
}
