/*
 * The web player's server: the page, its WebSocket (/api/live) and the audio it plays, on one AppState.
 *
 * The terminal player serves it as `noctorium web`; the desktop app serves it, on this computer only, to the
 * front-ends it opens (Electron, Tauri, GTK, WinUI, Rust). Its tests stay in Noctorium-cli, beside the stand-ins
 * they are built on.
 *
 * The page itself is built from noctorium-web-player with npm and carried in the jar under web/: from a checkout
 * named by NOCTORIUM_WEB, one beside the root project, or the root project's web/ submodule. Without one the
 * server says so instead of serving an empty page.
 */
plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
}

kotlin {
    jvmToolchain(21)
}

val ktorVersion = "3.1.3"

dependencies {
    api(project(":jvm"))
    api("io.ktor:ktor-server-core:$ktorVersion")
    implementation("io.ktor:ktor-server-cio:$ktorVersion")
    implementation("io.ktor:ktor-server-websockets:$ktorVersion")
    // The page's QR code, for a phone to open it.
    implementation("com.google.zxing:core:3.5.3")
}

val webCheckout: File? = listOfNotNull(
    System.getenv("NOCTORIUM_WEB")?.takeIf { it.isNotBlank() }?.let(::file),
    rootDir.resolve("../noctorium-web-player"),
    rootDir.resolve("web"),
).firstOrNull { File(it, "package.json").isFile }

val isWindows = System.getProperty("os.name").startsWith("Windows", ignoreCase = true)
val npm = if (isWindows) "npm.cmd" else "npm"

val buildWebPlayer by tasks.registering(Exec::class) {
    description = "Builds the browser player with npm, if its source is here."
    val source = webCheckout
    val skip = findProperty("skipWeb") != null
    onlyIf { source != null && !skip }
    if (source != null) {
        workingDir = source
        inputs.dir(File(source, "src"))
        inputs.files(File(source, "package.json"), File(source, "index.html"), File(source, "remote.html"))
        inputs.files(fileTree(source) { include("vite.config.*", "tsconfig*.json", "package-lock.json") })
        inputs.files(fileTree(source) { include("public/**") })
        outputs.dir(File(source, "dist"))
        // ci when node_modules is missing or older than the lockfile, so a page that gained a dependency builds.
        val lock = File(source, "package-lock.json")
        val installed = File(source, "node_modules/.package-lock.json")
        val stale = !File(source, "node_modules").isDirectory || (lock.isFile && (!installed.isFile || lock.lastModified() > installed.lastModified()))
        val install = if (stale) "$npm ci && " else ""
        if (isWindows) commandLine("cmd", "/c", "${install}$npm run build") else commandLine("sh", "-c", "${install}$npm run build")
    }
}

val webResources = layout.buildDirectory.dir("generated/web")

val copyWebPlayer by tasks.registering(Sync::class) {
    dependsOn(buildWebPlayer)
    val source = webCheckout
    if (source != null) from(File(source, "dist"))
    into(webResources.map { it.dir("web") })
}

sourceSets.main {
    resources.srcDir(webResources)
}

tasks.processResources { dependsOn(copyWebPlayer) }
