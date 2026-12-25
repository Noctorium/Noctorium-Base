package app.noctorium.settings

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TravellingSettingsTest {
    /** The settings that stay on the device they were made on, and why. */
    private val stays = setOf(
        // Who somebody is, and their sign-ins.
        "profileName", "youtubeCookies", "soundCloudCookies", "youtubePageId", "youtubeChannelName", "youtubeAuthUser", "youtubeChannelPhoto",
        "youtubeUserAgent", "soundCloudUsername", "spotifyClientId", "spotifyAccountName", "spotifyCanPlay", "spotifyDevice", "deezerProfileId",
        "deezerProfileName", "tidalUserId", "tidalAccountName", "tidalCountry", "appleMusicSignedIn", "appleMusicStorefront", "bandcampUsername",
        "lastFmUsername", "listenBrainzUsername", "libreFmUsername", "youtubeBrowser", "soundCloudBrowser",
        // Files and folders of this device.
        "exportFolder", "shadowPicture", "pageBackdrop", "playlistCloud",
        // This device's own: its players, its disk, its network, its updates.
        "noctoriumEngine", "noctoriumPlayer", "songCache", "songCacheMb", "connect", "updates", "streamWidgets", "remoteControl",
        // Playlists, which have a sync of their own.
        "spotifyPublicPlaylists", "playlistPlayedAt", "pinnedPlaylists",
        // What was asked, shown or undone here.
        "setupDone", "setupStep", "setupQuick", "lookBefore", "themeBefore", "discoverWeek", "settingsSync", "settingsSyncAsked",
        // From before, read once and moved.
        "backgroundDepth", "discordPresenceEnabled",
        // The groups, whose own settings are listed apart.
        "phone", "desktop",
    )
    private val phoneStays = setOf("playbackSpeed", "sleepTimerMinutes", "askedAboutBackground", "keepAlive")
    private val desktopStays = setOf("trayHintShown", "miniPlayerX", "miniPlayerY")

    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    private fun names(of: kotlinx.serialization.descriptors.SerialDescriptor) = (0 until of.elementsCount).map(of::getElementName).toSet()

    private val folder = Files.createTempDirectory("noctorium-settings-sync")

    @AfterTest
    fun clean() {
        folder.toFile().deleteRecursively()
    }

    @Test
    fun `every setting is known to travel or to stay`() {
        listOf(
            Triple(names(NoctoriumPreferences.serializer().descriptor), TravellingSettings.EVERYWHERE, stays),
            Triple(names(PhonePreferences.serializer().descriptor), TravellingSettings.PHONE, phoneStays),
            Triple(names(DesktopPreferences.serializer().descriptor), TravellingSettings.DESKTOP, desktopStays),
        ).forEach { (all, travels, stay) ->
            assertEquals(emptySet(), travels intersect stay)
            assertEquals(all, travels + stay, "Add a new setting to TravellingSettings, or to the ones that stay here.")
        }
    }

    @Test
    fun `nothing that is somebody's or this device's is in a backup`() {
        val mine = NoctoriumPreferences(
            profileName = "SECRET", exportFolder = "SECRET", shadowPicture = "SECRET", youtubePageId = "SECRET", soundCloudUsername = "SECRET", spotifyAccountName = "SECRET",
            pageBackdrop = PageBackdrop(picture = "SECRET"), connect = ConnectPreferences(deviceId = "SECRET", deviceName = "SECRET"), lastFmUsername = "SECRET",
        )
        assertFalse("SECRET" in TravellingSettings.backup(mine))
    }

    @Test
    fun `a backup put onto another device changes how it looks and plays, and nothing else`() {
        val mine = NoctoriumPreferences(theme = ThemePreset.NORD, crossfadeSeconds = 5, phone = PhonePreferences(haptics = false), desktop = DesktopPreferences(closeToTray = true, miniPlayerX = 9))
        val other = NoctoriumPreferences(profileName = "Bo", exportFolder = "D:/Music", desktop = DesktopPreferences(miniPlayerX = 40), phone = PhonePreferences(keepAlive = true))
        val read = assertNotNull(TravellingSettings.read(TravellingSettings.backup(mine)))
        assertEquals(setOf("Theme", "Crossfade seconds", "Haptics", "Close to tray"), TravellingSettings.changes(other, read).toSet())
        val after = TravellingSettings.onto(other, read)
        assertEquals(other.copy(theme = ThemePreset.NORD, crossfadeSeconds = 5, phone = other.phone.copy(haptics = false), desktop = other.desktop.copy(closeToTray = true)), after)
        assertEquals(emptyList(), TravellingSettings.changes(after, read))
    }

    @Test
    fun `a file that is something else is not a backup, and a setting that cannot be read is left out alone`() {
        listOf("", "nope", "{}", "[1]", """{"noctorium":"themes","settings":{}}""").forEach { assertNull(TravellingSettings.read(it), it) }
        val here = NoctoriumPreferences(crossfadeSeconds = 3)
        val after = TravellingSettings.onto(here, mapOf("crossfadeSeconds" to JsonArray(emptyList()), "statusBar" to JsonPrimitive(false), "profileName" to JsonPrimitive("Eve")))
        assertEquals(here.copy(statusBar = false), after)
    }

    // --- Two devices and an account

    private class Account : SettingsStore {
        var settings: NamedSettings? = null
        var reachable = true
        override suspend fun kept() = if (reachable) KeptSettings(settings) else null
        override suspend fun change(settings: NamedSettings, replace: Boolean): Boolean {
            if (reachable) this.settings = if (replace) settings else this.settings.orEmpty() + settings
            return reachable
        }
    }

    private inner class Device(name: String, var settings: NoctoriumPreferences = NoctoriumPreferences()) {
        val sync = SettingsSync(folder.resolve("$name.json"))
        fun agreeWith(account: Account, id: Long = 1) = runBlocking { sync.sync(id, account) { change -> change(settings).also { settings = it } } }
    }

    @Test
    fun `different changes on two devices are both kept, and the same one is the later's`() {
        val account = Account()
        val pc = Device("pc", NoctoriumPreferences(theme = ThemePreset.NORD))
        val phone = Device("phone", NoctoriumPreferences(profileName = "Phone", crossfadeSeconds = 9))
        assertFalse(phone.sync.knows(1))
        assertTrue(pc.agreeWith(account))
        assertTrue(phone.agreeWith(account))
        assertEquals(ThemePreset.NORD, phone.settings.theme)
        assertEquals(0, phone.settings.crossfadeSeconds, "the account's, on a device's first time")
        assertEquals("Phone", phone.settings.profileName)

        // Both away from the network, each changing something.
        pc.settings = pc.settings.copy(crossfadeSeconds = 4, statusBar = false)
        phone.settings = phone.settings.copy(theme = ThemePreset.NOCTORIUM_DAY, crossfadeSeconds = 7)
        account.reachable = false
        assertFalse(pc.agreeWith(account))
        account.reachable = true
        assertTrue(pc.agreeWith(account))
        assertTrue(phone.agreeWith(account))
        assertTrue(pc.agreeWith(account))
        listOf(pc, phone).forEach { device ->
            assertEquals(listOf<Any>(ThemePreset.NOCTORIUM_DAY, 7, false), listOf(device.settings.theme, device.settings.crossfadeSeconds, device.settings.statusBar))
        }
    }

    @Test
    fun `a setting only a newer Noctorium knows is neither lost nor changed by an older one`() {
        val account = Account()
        val pc = Device("pc")
        pc.agreeWith(account)
        // A theme and a whole setting from a later version.
        account.settings = account.settings!! + mapOf("theme" to JsonPrimitive("FROM_THE_FUTURE"), "hoverboard" to JsonPrimitive(true))
        assertTrue(pc.agreeWith(account))
        pc.settings = pc.settings.copy(statusBar = false)
        assertTrue(pc.agreeWith(account))
        assertEquals(JsonPrimitive("FROM_THE_FUTURE"), account.settings!!["theme"])
        assertEquals(JsonPrimitive(true), account.settings!!["hoverboard"])
        assertEquals(JsonPrimitive(false), account.settings!!["statusBar"])
    }

    @Test
    fun `another account is another agreement`() {
        val mine = Account()
        val theirs = Account()
        val pc = Device("pc", NoctoriumPreferences(theme = ThemePreset.NORD))
        pc.agreeWith(mine)
        assertTrue(pc.sync.knows(1))
        assertFalse(pc.sync.knows(2))
        Device("other", NoctoriumPreferences(theme = ThemePreset.NOCTORIUM_DAY)).agreeWith(theirs)
        pc.agreeWith(theirs, id = 2)
        assertEquals(ThemePreset.NOCTORIUM_DAY, pc.settings.theme)
        assertEquals(JsonPrimitive("NORD"), mine.settings!!["theme"])
        runBlocking { pc.sync.sendAll(2, theirs, pc.settings.copy(statusBar = false)) }
        assertEquals(JsonPrimitive(false), theirs.settings!!["statusBar"])
        pc.sync.forget()
        assertFalse(pc.sync.knows(2))
    }
}
