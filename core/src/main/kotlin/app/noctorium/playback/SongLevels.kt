package app.noctorium.playback

import app.noctorium.domain.Track
import app.noctorium.settings.AppDirectories
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap

/**
 * How loud each song is, measured once, so "Same loudness" can bring every song to [TARGET_LUFS]: a quiet old
 * record up, a loud new master down. Kept in one small file, by the song's service and id like the song cache.
 */
class SongLevels(private val file: () -> Path?) {
    /** A song's integrated loudness in LUFS and its loudest sample in dBFS. */
    data class Level(val lufs: Double, val peakDb: Double)

    private val levels: MutableMap<String, Level> by lazy { load() }

    fun level(track: Track): Level? = levels[SongCache.stem(track)]

    fun remember(track: Track, level: Level) {
        if (!level.lufs.isFinite() || level.lufs <= Loudness.SILENCE) return
        levels[SongCache.stem(track)] = level
        // One write at a time, or two songs measured together could leave the file half of each.
        synchronized(this) {
            runCatching {
                val path = file() ?: return
                Files.createDirectories(path.parent)
                val written = levels.mapValues { (_, it) -> listOf(it.lufs, it.peakDb) }
                Files.writeString(path, Json.encodeToString(FORMAT, written))
            }
        }
    }

    private fun load(): MutableMap<String, Level> {
        val found = runCatching {
            val path = file()?.takeIf(Files::isRegularFile) ?: return ConcurrentHashMap()
            Json.decodeFromString(FORMAT, Files.readString(path))
        }.getOrDefault(emptyMap())
        return found.filterValues { it.size == 2 }.mapValuesTo(ConcurrentHashMap()) { (_, it) -> Level(it[0], it[1]) }
    }

    companion object {
        /** What the streaming services play music at. */
        const val TARGET_LUFS = -14.0
        private const val MOST_DOWN_DB = -12.0
        private const val MOST_UP_DB = 6.0
        /** Room left above the loudest sample when a song is brought up, so nothing clips. */
        private const val HEADROOM_DB = -1.0
        private val FORMAT = MapSerializer(String.serializer(), ListSerializer(Double.serializer()))

        fun inAppFolder(): SongLevels = SongLevels { AppDirectories.resolve("song-levels.json") }

        /** The gain that brings [level] to [TARGET_LUFS], in dB; 0 for a song not measured yet. */
        fun gainDb(level: Level?): Double {
            level ?: return 0.0
            val wanted = (TARGET_LUFS - level.lufs).coerceIn(MOST_DOWN_DB, MOST_UP_DB)
            return if (wanted > 0) wanted.coerceAtMost((HEADROOM_DB - level.peakDb).coerceAtLeast(0.0)) else wanted
        }

        /** The level FFmpeg's ebur128 filter reports at its end, from mpv's log; null when it is not there. */
        fun fromEbur128(log: List<String>): Level? {
            val summary = log.indexOfLast { "Integrated loudness:" in it }.takeIf { it >= 0 } ?: return null
            fun valueAfter(label: String) = log.drop(summary).firstOrNull { "$label:" in it }
                ?.substringAfter("$label:")?.trim()?.split(' ')?.firstOrNull()?.toDoubleOrNull()
            val lufs = valueAfter("I") ?: return null
            return Level(lufs, valueAfter("Peak") ?: 0.0)
        }
    }
}
