/*
 * Noctorium's own player, the listener's other choice beside mpv and Media3 (see ChosenPlaybackEngine), kept built in
 * player/ next to this script: playerJar for a computer, playerAar for Android. Nothing is downloaded.
 *
 * NOCTORIUM_PLAYER_SOURCE names a noctorium-player checkout to build them from instead (needs Rust and CMake, and the
 * Android NDK for the aar). What it builds is also saved over player/, so committing that folder carries the update.
 */
listOf(
    Triple("playerJar", "noctorium-player.jar", "jvm" to "jar"),
    Triple("playerAar", "noctorium-player.aar", "android" to "assembleRelease"),
).forEach { (task, name, build) ->
    // Locals, not script-level values: the configuration cache cannot keep the script itself.
    val playerFolder = buildscript.sourceFile!!.parentFile.resolve("player")
    val playerSource = providers.environmentVariable("NOCTORIUM_PLAYER_SOURCE").orNull?.let(::File)
    val gradlew = if (System.getProperty("os.name").startsWith("Windows")) "gradlew.bat" else "./gradlew"
    val (folder, goal) = build
    val to = layout.buildDirectory.file("player/$name").get().asFile
    tasks.register(task) {
        if (playerSource == null) inputs.file(playerFolder.resolve(name)) else outputs.upToDateWhen { false }
        outputs.file(to)
        doLast {
            to.parentFile.mkdirs()
            if (playerSource != null) {
                val project = playerSource.resolve(folder)
                val run = ProcessBuilder(listOf(project.resolve(gradlew).path, goal, "--console=plain", "-q"))
                    .directory(project).inheritIO().start().waitFor()
                if (run != 0) throw GradleException("Building the player in $project failed ($run)")
                val built = if (folder == "jvm") project.resolve("build/libs/$name")
                else project.resolve("build/outputs/aar").listFiles { f -> f.name.endsWith("release.aar") }!!.single()
                built.copyTo(playerFolder.resolve(name), overwrite = true)
            }
            playerFolder.resolve(name).copyTo(to, overwrite = true)
        }
    }
}
