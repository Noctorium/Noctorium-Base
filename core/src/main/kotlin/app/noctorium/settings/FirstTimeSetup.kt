package app.noctorium.settings

import app.noctorium.language.t
import app.noctorium.core.SearchMode
import app.noctorium.radio.Mood
import kotlinx.serialization.Serializable

/**
 * The first-time setup: what a first start of Noctorium asks, a step at a time, and every Noctorium — the computer,
 * the phone, Noctorium Rust, the web player, the terminal — asks the same in the same words. Each step can be
 * skipped, and so can the whole of it; whatever is not chosen stays as Noctorium comes, and all of it is in Settings
 * afterwards. Shown once: see [NoctoriumPreferences.setupDone].
 *
 * Two ways through: the quick one ([QUICK]: a look, your taste, and listening) and the whole one, which is every step.
 */
enum class SetupStep(title: String, about: String) {
    WELCOME(
        "Welcome to Noctorium",
        "YouTube Music, SoundCloud, Spotify, Bandcamp and more, in one player. Tell it what you like and it starts " +
            "playing — or skip all of this, and choose later in Settings.",
    ),
    RESTORE(
        "Used Noctorium before?",
        "Sign in to your Noctorium account and your likes, playlists and looks come back from your other devices.",
    ),
    LOOK("Pick a look", "A theme to start with. There are many more in Settings, and an accent of your own."),
    TASTE(
        "What do you like?",
        "Tap a few moods and search for artists you love. Your first mix and Home are made from them.",
    ),
    BRING(
        "Bring your music",
        "Your playlists from elsewhere: a Spotify data download, a playlist link, or your YouTube Music and SoundCloud accounts.",
    ),
    SOUND("Sound and data", "How good songs sound, against how much data they use. Change it any time in Settings."),
    SEARCH(
        "Where to search",
        "Which services a search asks. A bang at the start or end — !ytm, !sc, !sp — sends one search to one service.",
    ),
    DONE("You're all set", "Your first mix is ready. Search for anything, or paste a link from YouTube, SoundCloud, Spotify or TikTok."),
    ;

    private val titleInEnglish = title
    val title: String get() = t(titleInEnglish)
    private val aboutInEnglish = about
    val about: String get() = t(aboutInEnglish)

    /** The step after this one on the whole way; null after the last. */
    val next: SetupStep? get() = next(quick = false)

    /** The step before this one on the whole way; null before the first. */
    val previous: SetupStep? get() = previous(quick = false)

    /** The step after this one on the [quick] way or the whole one; null after the last. */
    fun next(quick: Boolean): SetupStep? = path(quick).let { steps -> steps.getOrNull(steps.indexOf(this) + 1) }

    fun previous(quick: Boolean): SetupStep? = path(quick).let { steps -> steps.getOrNull(steps.indexOf(this) - 1) }

    companion object {
        /** The quick way through: three choices and listening. */
        val QUICK: List<SetupStep> = listOf(WELCOME, LOOK, TASTE, DONE)

        /** Every step on the [quick] way, or on the whole one. */
        fun path(quick: Boolean): List<SetupStep> = if (quick) QUICK else entries

        /** The themes the setup offers: a few of each kind, light and dark. The rest are in Settings. */
        val themes: List<ThemePreset> = listOf(
            ThemePreset.NOCTORIUM_NIGHT,
            ThemePreset.NOCTORIUM_DUSK,
            ThemePreset.NOCTORIUM_DAY,
            ThemePreset.CATPPUCCIN_MOCHA,
            ThemePreset.TOKYO_NIGHT,
            ThemePreset.ROSE_PINE,
            ThemePreset.NORD,
            ThemePreset.DRACULA,
        )

        /** Where searches go: every service at once, or one of the two that need nothing set up. */
        val searchModes: List<SearchMode> = listOf(SearchMode.HYBRID, SearchMode.YOUTUBE_MUSIC, SearchMode.SOUNDCLOUD)

        /** "Step 2 of 4". A step off the [quick] way (one resumed after switching) counts as on the whole way. */
        fun progress(step: SetupStep, quick: Boolean = false): String {
            val steps = path(quick).takeIf { step in it } ?: entries
            return t("Step {0} of {1}", steps.indexOf(step) + 1, steps.size)
        }

        /** Artists enough for the first mix and Home to have something to go on; fewer is fine, none is fine. */
        const val ARTISTS_WANTED = 3
    }
}

/**
 * What the listener said they like in the setup, or later in Settings: artists by name and moods. Home's rows for a
 * new listener, the first mix and weekly discovery are made from it while there is little history to go on.
 */
@Serializable
data class Taste(
    val artists: List<String> = emptyList(),
    val moods: Set<Mood> = emptySet(),
) {
    val isEmpty: Boolean get() = artists.isEmpty() && moods.isEmpty()

    /** With [name] added, or taken out when it is there already. Names match whatever their case. */
    fun toggleArtist(name: String): Taste {
        val clean = name.trim().take(MAX_NAME)
        if (clean.isBlank()) return this
        val there = artists.any { it.equals(clean, ignoreCase = true) }
        return copy(artists = if (there) artists.filterNot { it.equals(clean, ignoreCase = true) } else (artists + clean).take(MAX_ARTISTS))
    }

    fun toggleMood(mood: Mood): Taste = copy(moods = if (mood in moods) moods - mood else moods + mood)

    companion object {
        const val MAX_ARTISTS = 30
        private const val MAX_NAME = 80
    }
}

/**
 * The setup's three plain answers to "how good, against how much data": each sets the data saver, the song cache
 * and crossfade together. What is set by hand in Settings afterwards is kept as set; [of] then answers null.
 */
enum class SoundPreset(title: String, about: String, val dataSaver: DataSaver, val songCache: Boolean, val crossfadeSeconds: Int) {
    BEST("Best sound", "The best audio every service offers, everywhere.", DataSaver.OFF, true, 0),
    BALANCED("Balanced", "The best on Wi-Fi, smaller on mobile data, and songs that blend into each other.", DataSaver.ON_MOBILE_DATA, true, 4),
    SAVE_DATA("Save data", "Smaller audio everywhere. Songs you play again come from this device, not the internet.", DataSaver.ALWAYS, true, 0),
    ;

    private val titleInEnglish = title
    val title: String get() = t(titleInEnglish)
    private val aboutInEnglish = about
    val about: String get() = t(aboutInEnglish)

    fun applied(preferences: NoctoriumPreferences): NoctoriumPreferences = preferences.copy(
        songCache = songCache,
        crossfadeSeconds = crossfadeSeconds,
        phone = preferences.phone.copy(dataSaver = dataSaver),
    )

    companion object {
        /** The preset [preferences] are set to, or null when they were set some other way. */
        fun of(preferences: NoctoriumPreferences): SoundPreset? = entries.firstOrNull { it.applied(preferences) == preferences }
    }
}
