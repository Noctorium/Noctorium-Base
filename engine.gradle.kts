/*
 * The Noctorium engine, fetched from its releases at the version and checksums named here: fetchEngineJar for a
 * computer, fetchEngineAar for Android. NOCTORIUM_ENGINE names a folder to take the two from instead, for working on
 * the engine and an app at once.
 */
val engineVersion = "0.2.0"
val engineFiles = mapOf(
    "fetchEngineJar" to ("noctorium-engine.jar" to "617dd8d6e2823b6bb92707bd97a2c6c932e02e140df7dd18ed68b4633cdffeac"),
    "fetchEngineAar" to ("noctorium-engine.aar" to "d65afe54a28e5e856de1a3f0ea2562a80c0ca3d10abfd6a8c205ea565ccc047b"),
)

engineFiles.forEach { (task, file) ->
    val (name, sum) = file
    tasks.register(task) {
        val address = "https://github.com/Noctorium/Noctorium-Engine/releases/download/v$engineVersion/$name"
        val own = providers.environmentVariable("NOCTORIUM_ENGINE").orNull?.let { File(it, name) }
        val to = layout.buildDirectory.file("engine/$name").get().asFile
        inputs.property("sum", sum)
        own?.let { inputs.file(it) }
        outputs.file(to)
        doLast {
            to.parentFile.mkdirs()
            if (own != null) {
                own.copyTo(to, overwrite = true)
                return@doLast
            }
            var bytes: ByteArray? = null
            for (attempt in 1..3) {
                val got = runCatching { java.net.URI(address).toURL().openStream().use { it.readBytes() } }
                bytes = got.getOrNull()
                if (bytes != null) break
                if (attempt == 3) throw GradleException("Could not fetch $address", got.exceptionOrNull())
                Thread.sleep(attempt * 5_000L)
            }
            val found = java.security.MessageDigest.getInstance("SHA-256").digest(bytes!!).joinToString("") { "%02x".format(it) }
            if (found != sum) throw GradleException("$address is not the file it should be: $found")
            to.writeBytes(bytes)
        }
    }
}
