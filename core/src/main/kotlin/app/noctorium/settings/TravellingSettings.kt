package app.noctorium.settings

import app.noctorium.update.AppVersion
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.time.Instant

/** Settings by name, as they go to a file or to the account: `theme`, `phone.haptics`. */
typealias NamedSettings = Map<String, JsonElement>

/**
 * The settings that go along to another device, in a backup or with the Noctorium account: how Noctorium looks and
 * plays. Named one by one, so one added later stays at home until somebody decides otherwise; TravellingSettingsTest
 * holds the ones that stay and fails while a setting is in neither list.
 *
 * What never goes: sign-ins and cookies, the services' account names, folders and files, this device's name, key, ports
 * and window places, and what has been asked or shown here already.
 */
object TravellingSettings {
    internal val EVERYWHERE = setOf(
        "progressBarStyle", "playerBarStyle", "playerBarPosition", "taskbarClock", "accent", "customAccent", "font", "lyrics",
        "equalizer", "hiddenHomeParts", "theme", "customTheme", "surfaceStyle", "materialExpressive", "backgroundSurface",
        "cornerStyle", "textSize", "language", "cardSize", "badgePolicy", "hoverControls", "timeDisplay", "ambientBackdrop", "animations",
        "skipNonMusic", "loadNextAhead", "sameLoudness", "startPage", "settingsButton", "lyricsProvider", "lyricsCloseMatchWarning",
        "sleepTimerMinutes", "youtubeHistory", "spotifyPlayback", "playbackSpeed", "crossfadeSeconds", "volumeBoostPercent",
        "lastVolumeBoostPercent", "volumeLook", "visualiser", "visualiserPlace", "queueColumns", "statusBar", "iconSet",
        "serviceBadgeStyle", "appIconStyle", "autoplay", "autoplayFrom", "autoplayAvoidRecent", "radioFamiliarPercent",
        "keepQueue", "keepHistory", "homePlay", "homeLayout", "dayAndNight", "savedThemes", "pageMotion", "motionWithBeat",
        "density", "queueCovers", "seasons", "seasonApplied", "themeBeforeSeason", "miniPlayerSkin", "sidebar", "uiSounds",
        "likeIcon", "buttonShape", "playerButtonOrder", "customPlayerBar", "customNowPlaying", "savedLooks", "taste",
        "discoverWeekly", "hybridSearch", "playLinksFromSearch", "searchMode", "sleepFadeSeconds", "bandcampGenres", "discord",
        "lyricsInLatin", "followedArtists", "announceReleases",
    )
    internal val PHONE = setOf(
        "artworkShape", "navigationLabels", "keepScreenOn", "downloadOnWifiOnly", "dataSaver", "haptics", "swipeToChangeTrack",
        "hiddenPlayerButtons", "shownPlayerButtons", "hiddenDestinations", "playerBarStyle", "nowPlayingLayout", "trackMenuStyle",
        "seekStepSeconds", "skipSilence",
    )
    internal val DESKTOP = setOf(
        "closeToTray", "nowPlaying", "hiddenPlayerButtons", "shownPlayerButtons", "hiddenDestinations", "sidebarPlaylists",
        "announceTracks", "systemTitleBar", "shortcuts",
    )

    private val names = EVERYWHERE + PHONE.map { "phone.$it" } + DESKTOP.map { "desktop.$it" }

    /** Everything written out, so a setting put back to its first value travels too. */
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true; coerceInputValues = true }

    fun of(preferences: NoctoriumPreferences): NamedSettings {
        val all = json.encodeToJsonElement(NoctoriumPreferences.serializer(), preferences) as JsonObject
        return names.associateWith { name -> find(all, name) }.mapNotNull { (name, value) -> value?.let { name to it } }.toMap()
    }

    /** [preferences] with [values] in place, and everything else as it was. One that cannot be read here is left out alone. */
    fun onto(preferences: NoctoriumPreferences, values: NamedSettings): NoctoriumPreferences {
        val known = values.filterKeys(names::contains)
        return attempt(preferences, known) ?: known.entries.fold(preferences) { so, (name, value) -> attempt(so, mapOf(name to value)) ?: so }
    }

    private fun attempt(preferences: NoctoriumPreferences, values: NamedSettings): NoctoriumPreferences? = runCatching {
        val all = json.encodeToJsonElement(NoctoriumPreferences.serializer(), preferences) as JsonObject
        val changed = all.toMutableMap()
        values.forEach { (name, value) ->
            val group = name.substringBefore('.', "")
            if (group.isEmpty()) changed[name] = value
            else changed[group] = JsonObject((changed[group] as JsonObject) + (name.substringAfter('.') to value))
        }
        json.decodeFromJsonElement(NoctoriumPreferences.serializer(), JsonObject(changed))
    }.getOrNull()

    private fun find(all: JsonObject, name: String): JsonElement? {
        val group = name.substringBefore('.', "")
        return if (group.isEmpty()) all[name] else (all[group] as? JsonObject)?.get(name.substringAfter('.'))
    }

    // --- A backup file

    fun backup(preferences: NoctoriumPreferences): String = Json { prettyPrint = true }.encodeToString(
        JsonObject.serializer(),
        buildJsonObject {
            put("noctorium", "settings")
            put("app", AppVersion.name)
            put("saved", Instant.now().toString())
            put("settings", JsonObject(of(preferences)))
        },
    )

    /** The settings in a backup, or null for a file that is not one. */
    fun read(backup: String): NamedSettings? = runCatching {
        if (backup.length > MOST_CHARACTERS) return null
        val file = json.parseToJsonElement(backup) as JsonObject
        if (file["noctorium"]?.jsonPrimitive?.contentOrNull != "settings") return null
        (file["settings"] as JsonObject).filterKeys(names::contains)
    }.getOrNull()

    /** What putting [values] onto [preferences] would change, named as a person would: "Player bar style". */
    fun changes(preferences: NoctoriumPreferences, values: NamedSettings): List<String> {
        val before = of(preferences)
        val after = of(onto(preferences, values))
        return after.filter { (name, value) -> before[name] != value }.keys.map(::inWords).distinct()
    }

    internal fun inWords(name: String): String =
        name.substringAfter('.').replace(Regex("(?<=[a-z0-9])[A-Z]")) { " " + it.value.lowercase() }.replaceFirstChar(Char::uppercase)

    private const val MOST_CHARACTERS = 1_000_000
}
