package app.noctorium.settings

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The first-time setup is offered once: on a first start, and from then on until it is finished or skipped -- never
 * again after that, and never to somebody who used Noctorium before there was a setup, after the update that brought it.
 */
class FirstTimeSetupTest {

    private fun <T> inFolder(block: (java.nio.file.Path) -> T): T {
        val directory = Files.createTempDirectory("noctorium-setup")
        return try { block(directory.resolve("settings.json")) } finally { directory.toFile().deleteRecursively() }
    }

    @Test
    fun `a first start, with no settings at all, offers the setup`() = inFolder { path ->
        assertFalse(SettingsRepository(path).load().setupDone)
    }

    @Test
    fun `settings from before there was a setup read as done, so an update does not show it`() = inFolder { path ->
        Files.writeString(path, """{ "profileName": "Long-time listener" }""")
        assertTrue(SettingsRepository(path).load().setupDone)
    }

    @Test
    fun `closing Noctorium in the middle of it offers it again, and finishing it does not`() = inFolder { path ->
        val repository = SettingsRepository(path)
        // Something else saved before the setup was done: the profile name, say.
        repository.save(repository.load().copy(profileName = "Somebody"))
        assertFalse(repository.load().setupDone, "a restart before finishing still offers it")
        repository.save(repository.load().copy(setupDone = true))
        assertTrue(repository.load().setupDone)
        // And after that, every restart and every other change keeps it done.
        repository.save(repository.load().copy(profileName = "Somebody else"))
        assertTrue(repository.load().setupDone)
    }

    @Test
    fun `the quick way is a look, a taste and listening, and the whole way is every step`() {
        assertEquals(listOf(SetupStep.WELCOME, SetupStep.LOOK, SetupStep.TASTE, SetupStep.DONE), generateSequence(SetupStep.WELCOME) { it.next(quick = true) }.toList())
        assertEquals(SetupStep.entries, generateSequence(SetupStep.WELCOME) { it.next(quick = false) }.toList())
        assertEquals(SetupStep.TASTE, SetupStep.DONE.previous(quick = true))
        assertEquals("Step 3 of 4", SetupStep.progress(SetupStep.TASTE, quick = true))
        // A step off the quick way, as after switching ways halfway, counts on the whole way.
        assertEquals("Step 6 of 8", SetupStep.progress(SetupStep.SOUND, quick = true))
    }

    @Test
    fun `where the setup was left is kept`() = inFolder { path ->
        val repository = SettingsRepository(path)
        repository.save(repository.load().copy(setupStep = SetupStep.TASTE, setupQuick = false, taste = Taste().toggleArtist("Saltmarsh")))
        val back = repository.load()
        assertEquals(SetupStep.TASTE, back.setupStep)
        assertFalse(back.setupQuick)
        assertEquals(listOf("Saltmarsh"), back.taste.artists)
    }

    @Test
    fun `an artist tapped twice is taken out, whatever its case`() {
        val taste = Taste().toggleArtist("Saltmarsh").toggleArtist("  ").toggleArtist("saltmarsh")
        assertTrue(taste.isEmpty)
        assertEquals(setOf(app.noctorium.radio.Mood.FOCUS), Taste().toggleMood(app.noctorium.radio.Mood.FOCUS).moods)
    }

    @Test
    fun `each sound preset is recognised once applied, and set by hand it is none`() {
        val start = NoctoriumPreferences()
        SoundPreset.entries.forEach { preset -> assertEquals(preset, SoundPreset.of(preset.applied(start))) }
        assertEquals(DataSaver.ALWAYS, SoundPreset.SAVE_DATA.applied(start).phone.dataSaver)
        assertEquals(null, SoundPreset.of(SoundPreset.BEST.applied(start).copy(crossfadeSeconds = 7)))
    }

    @Test
    fun `a settings file that cannot be read is not taken for a first start`() = inFolder { path ->
        Files.writeString(path, "not json at all")
        assertTrue(SettingsRepository(path).load().setupDone)
    }
}
