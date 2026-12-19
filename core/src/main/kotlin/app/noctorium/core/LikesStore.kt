package app.noctorium.core

import app.noctorium.platform.TextFiles
import app.noctorium.settings.SettingsRepository
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path

/**
 * The hearts between launches, beside the settings: the liked keys ("yt:…", "sc:…") as they were last known.
 *
 * Read at launch so a liked song shows its heart at once, before -- or without -- the services answering; the
 * fetch at launch then brings the set up to date and it is written again. Written through a temporary file moved
 * into place, as the queue is.
 */
class LikesStore(private val storePath: Path? = defaultStorePath()) {
    private val keys = ListSerializer(String.serializer())

    @Synchronized
    fun load(): Set<String> = runCatching {
        val path = storePath ?: return@runCatching emptySet()
        if (!Files.isRegularFile(path)) return@runCatching emptySet()
        Json.decodeFromString(keys, TextFiles.read(path).orEmpty()).toSet()
    }.getOrDefault(emptySet())

    @Synchronized
    fun save(liked: Set<String>) {
        val path = storePath ?: return
        runCatching {
            Files.createDirectories(path.parent)
            val temporary = path.resolveSibling("${path.fileName}.tmp")
            TextFiles.write(temporary, Json.encodeToString(keys, liked.toList()))
            TextFiles.moveIntoPlace(temporary, path)
        }
    }

    companion object {
        fun defaultStorePath(): Path? = SettingsRepository.defaultSettingsPath()?.resolveSibling("likes.json")
    }
}
