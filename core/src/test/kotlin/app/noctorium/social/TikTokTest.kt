package app.noctorium.social

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TikTokTest {
    private fun page(music: String, desc: String = "dance #fyp") = """
        <html><head><script id="__UNIVERSAL_DATA_FOR_REHYDRATION__" type="application/json">
        {"__DEFAULT_SCOPE__":{"webapp.video-detail":{"statusCode":0,"itemInfo":{"itemStruct":{"id":"1","desc":"$desc","music":$music}}}}}
        </script></head></html>
    """.trimIndent()

    @Test
    fun `finds video and short links in whatever was pasted, and nothing else`() {
        assertEquals("https://www.tiktok.com/@scout2015/video/6718335390845095173",
            TikTok.findLink("look https://www.tiktok.com/@scout2015/video/6718335390845095173."))
        assertEquals("https://vm.tiktok.com/ZMabc123/", TikTok.findLink("https://vm.tiktok.com/ZMabc123/"))
        assertEquals("https://vt.tiktok.com/ZSxyz/", TikTok.findLink("https://vt.tiktok.com/ZSxyz/ wow"))
        assertEquals("https://www.tiktok.com/t/ZT8abc/", TikTok.findLink("https://www.tiktok.com/t/ZT8abc/"))
        assertNull(TikTok.findLink("https://www.tiktok.com/@scout2015"))
        assertNull(TikTok.findLink("https://music.youtube.com/watch?v=abc"))
        assertNull(TikTok.findLink("midnight city m83"))
    }

    @Test
    fun `a song TikTok knows is read with who it is by`() {
        val sound = TikTok.read(
            page("""{"id":"77","title":"Midnight City","authorName":"M83","original":false,"playUrl":"https://cdn.example/a.mp3","coverLarge":"https://cdn.example/c.jpg","duration":30}"""),
            "https://www.tiktok.com/@a/video/1",
        )!!
        assertEquals("Midnight City", sound.title)
        assertEquals("M83", sound.author)
        assertFalse(sound.original)
        assertEquals("https://cdn.example/a.mp3", sound.audioUrl)
        assertEquals("77", sound.soundId)
        assertEquals(30, sound.durationSeconds)
        assertEquals("dance #fyp", sound.caption)
    }

    @Test
    fun `an original sound is known as one, by its flag or by its name`() {
        assertTrue(TikTok.read(page("""{"id":"1","title":"original sound","authorName":"tiff","original":true,"playUrl":"https://x/a.mp3"}"""), "u")!!.original)
        assertTrue(TikTok.read(page("""{"id":"1","title":"original sound - tiff","authorName":"tiff"}"""), "u")!!.original)
        assertNull(TikTok.read(page("""{"id":"1","title":"x","playUrl":"http://insecure/a.mp3"}"""), "u")!!.audioUrl)
    }

    @Test
    fun `a page without the video's data is nothing, not a guess`() {
        assertNull(TikTok.read("<html>Please wait…</html>", "u"))
        assertNull(TikTok.read("""<script id="__UNIVERSAL_DATA_FOR_REHYDRATION__">{"__DEFAULT_SCOPE__":{}}</script>""", "u"))
        assertNull(TikTok.read("""<script id="__UNIVERSAL_DATA_FOR_REHYDRATION__">not json</script>""", "u"))
    }
}
