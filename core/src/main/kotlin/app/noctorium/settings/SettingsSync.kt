package app.noctorium.settings

import app.noctorium.language.t
import app.noctorium.platform.TextFiles
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.file.Path
import kotlin.io.path.deleteIfExists

/** What a player shows of keeping settings the same on every device. */
data class SettingsSyncState(
    /** Just signed in, and not asked before: whether to keep settings with the account. */
    val offer: Boolean = false,
    /** Switched on, and the account has settings already: whose are to be kept. */
    val choose: Boolean = false,
    val busy: Boolean = false,
    val problem: String? = null,
)

/** What the players say about backups and sync, the same in each. */
object SettingsWords {
    val SYNC: String get() = t("Settings on every device")
    val SYNC_SWITCH: String get() = t("Keep my settings the same everywhere")
    val SYNC_ABOUT: String get() = t("Themes, looks, player bars, shortcuts, lyrics, sound and playback, kept with your Noctorium account. Never your sign-ins, folders or this device's name.")
    val SYNC_SIGNED_OUT: String get() = t("Sign in to your Noctorium account to use this.")
    val SYNC_DELETE: String get() = t("Delete them from my account")
    val BACKUP: String get() = t("Backup")
    val BACKUP_ABOUT: String get() = t("How Noctorium looks and plays, in one file. It holds no passwords or sign-ins, and nothing about your music.")
    val BACKUP_SAVE: String get() = t("Save to a file")
    val BACKUP_RESTORE: String get() = t("Restore from a file")
    val BACKUP_UNDO: String get() = t("Undo the last restore")
    val NOT_A_BACKUP: String get() = t("That file is not a Noctorium settings backup.")
    val NOTHING_TO_CHANGE: String get() = t("Your settings are the same as in that backup.")
    val RESTORE_TITLE: String get() = t("Restore these settings?")
    val OFFER_TITLE: String get() = t("Same settings on every device?")
    val OFFER: String get() = t("Noctorium can keep your themes, player bars and playback settings with your account, so your other devices look and play the same. You can change this in Settings, under Backup and sync.")
    val OFFER_YES: String get() = t("Turn on")
    val CHOOSE_TITLE: String get() = t("Which settings do you want to keep?")
    val CHOOSE: String get() = t("Your account already has settings from another device.")
    val CHOOSE_ACCOUNT: String get() = t("From my account")
    val CHOOSE_THIS: String get() = t("From this device")

    /** What restoring changes: the first few by name, and how many more. */
    fun whatChanges(names: List<String>): String {
        val shown = names.take(12)
        val more = names.size - shown.size
        return t("This will change: {0}{1}. You can undo it afterwards.", shown.joinToString(", "), (if (more > 0) t(", and {0} more", more) else ""))
    }
}

/** The settings an account keeps: null inside for none yet. */
data class KeptSettings(val settings: NamedSettings?)

/** The account server's part, for [SettingsSync]; null and false when it could not be reached or said no. */
interface SettingsStore {
    suspend fun kept(): KeptSettings?
    suspend fun change(settings: NamedSettings, replace: Boolean): Boolean
}

/**
 * Keeps [TravellingSettings] the same on every device of an account.
 *
 * What this device and the account last agreed on is held in a file. Whatever differs from it here was changed here, and
 * is sent; everything else is taken from the account. So two devices changing different settings keep both changes, and
 * the same setting changed on both is the later one's to say.
 */
class SettingsSync(private val file: Path? = AppDirectories.resolve("settings-sync.json")) {
    @Serializable
    private data class Agreed(val account: Long, val settings: NamedSettings)

    private val json = Json { ignoreUnknownKeys = true }
    private val oneAtATime = Mutex()

    private fun agreed(account: Long): NamedSettings? = file?.let(TextFiles::read)
        ?.let { runCatching { json.decodeFromString(Agreed.serializer(), it) }.getOrNull() }
        ?.takeIf { it.account == account }?.settings

    private fun agree(account: Long, settings: NamedSettings) {
        file?.let { path -> runCatching { TextFiles.write(path, json.encodeToString(Agreed.serializer(), Agreed(account, settings))) } }
    }

    /** Whether this device has ever agreed with [account] on settings: if not, somebody has to say whose to keep. */
    fun knows(account: Long): Boolean = agreed(account) != null

    fun forget() {
        runCatching { file?.deleteIfExists() }
    }

    /** Puts this device's settings on the account in place of what it has. */
    suspend fun sendAll(account: Long, store: SettingsStore, settings: NoctoriumPreferences): Boolean = oneAtATime.withLock {
        val mine = TravellingSettings.of(settings)
        store.change(mine, replace = true).also { if (it) agree(account, mine) }
    }

    /**
     * Makes this device and the account agree. [update] changes the settings here in one step, given them as they are at
     * that moment, and returns what they became.
     */
    suspend fun sync(account: Long, store: SettingsStore, update: ((NoctoriumPreferences) -> NoctoriumPreferences) -> NoctoriumPreferences): Boolean = oneAtATime.withLock {
        val kept = store.kept() ?: return false
        val theirs = kept.settings
        if (theirs == null) {
            val mine = TravellingSettings.of(update { it })
            return store.change(mine, replace = true).also { if (it) agree(account, mine) }
        }
        val before = agreed(account)
        var mine: NamedSettings = emptyMap()
        val now = update { here ->
            // A setting this Noctorium is the first to have was in no agreement: the account's word goes, if it has one.
            mine = if (before == null) emptyMap() else TravellingSettings.of(here).filter { (name, value) -> if (name in before) before[name] != value else name !in theirs }
            TravellingSettings.onto(here, theirs - mine.keys)
        }
        if (mine.isNotEmpty() && !store.change(mine, replace = false)) return false
        agree(account, TravellingSettings.of(now))
        true
    }
}
