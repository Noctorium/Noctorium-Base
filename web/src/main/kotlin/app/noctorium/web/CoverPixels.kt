package app.noctorium.web
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO

/**
 * Covers as small squares of pixels, for the cover's colour. The terminal player's Art draws them; this only reads them.
 *
 * A cover is fetched once, decoded with ImageIO and shrunk to at most 96 by 96. Asking for a JPEG matters,
 * because YouTube Music's image server answers in WebP otherwise and ImageIO cannot read that.
 */
class CoverPixels(private val changed: () -> Unit) {
    private val client = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val images = ConcurrentHashMap<String, Pixels>()
    private val loading = ConcurrentHashMap.newKeySet<String>()
    private val failed = ConcurrentHashMap.newKeySet<String>()

    /** A small square picture, row by row. */
    class Pixels(val side: Int, val rgb: IntArray)

    /** The cover at [url], if it has arrived; asks for it if not, and calls back when it does. */
    fun get(url: String?): Pixels? {
        val address = url?.takeIf(String::isNotBlank) ?: return null
        images[address]?.let { return it }
        if (address in failed || !loading.add(address)) return null
        scope.launch {
            val pixels = runCatching { fetch(address) }.getOrNull()
            if (pixels != null) {
                if (images.size > 48) images.clear()
                images[address] = pixels
                changed()
            } else {
                failed += address
            }
            loading -= address
        }
        return null
    }

    private fun fetch(url: String): Pixels? {
        val request = Request.Builder().url(asJpeg(url)).header("Accept", "image/jpeg,image/png;q=0.9,*/*;q=0.1").build()
        val bytes = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            response.body?.bytes()
        } ?: return null
        val image = ImageIO.read(ByteArrayInputStream(bytes)) ?: return null
        return shrink(image, 96)
    }

    /** Covers are square and thumbnails often are not: the middle square, averaged down to [side]. */
    private fun shrink(image: BufferedImage, side: Int): Pixels {
        val crop = minOf(image.width, image.height)
        val left = (image.width - crop) / 2
        val top = (image.height - crop) / 2
        val out = IntArray(side * side)
        for (y in 0 until side) for (x in 0 until side) {
            val x0 = left + x * crop / side
            val x1 = maxOf(x0 + 1, left + (x + 1) * crop / side)
            val y0 = top + y * crop / side
            val y1 = maxOf(y0 + 1, top + (y + 1) * crop / side)
            var r = 0; var g = 0; var b = 0; var n = 0
            var yy = y0
            while (yy < y1) {
                var xx = x0
                while (xx < x1) {
                    val c = image.getRGB(xx, yy)
                    r += c shr 16 and 0xFF; g += c shr 8 and 0xFF; b += c and 0xFF; n++
                    xx += maxOf(1, (x1 - x0) / 3)
                }
                yy += maxOf(1, (y1 - y0) / 3)
            }
            out[y * side + x] = ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
        }
        return Pixels(side, out)
    }

    companion object {
    /** YouTube's image server, asked for a JPEG of a size worth shrinking. Other covers are left as they are. */
    internal fun asJpeg(url: String): String {
        if ("googleusercontent.com" !in url && "ggpht.com" !in url) return url
        val sizeAt = url.lastIndexOf('=')
        if (sizeAt < 0) return "$url=w226-h226-l90-rj"
        val options = url.substring(sizeAt + 1).split('-').filterNot { it == "rw" || it == "rj" || it == "rp" }
        return url.substring(0, sizeAt + 1) + (options + "rj").joinToString("-")
    }
    }
}

/** Whole covers, for /api/cover: the last few, as JPEG where the server can be asked for one. */
class CoverBytes {
    private val client = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()
    private val cache = object : LinkedHashMap<String, Pair<String, ByteArray>>(8, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<String, ByteArray>>) = size > 8
    }

    /** Its content type and bytes, or null when it could not be had. Called off the main thread (Ktor's). */
    fun image(url: String): Pair<String, ByteArray>? {
        synchronized(cache) { cache[url] }?.let { return it }
        val request = Request.Builder().url(CoverPixels.asJpeg(url)).header("Accept", "image/jpeg,image/png;q=0.9").build()
        val fetched = runCatching {
            client.newCall(request).execute().use { response ->
                val type = response.header("Content-Type")?.substringBefore(';')?.trim().orEmpty()
                if (!response.isSuccessful || !type.startsWith("image/")) null else type to response.body!!.bytes()
            }
        }.getOrNull() ?: return null
        synchronized(cache) { cache[url] = fetched }
        return fetched
    }
}