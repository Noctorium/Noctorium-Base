/**
 * Everything that does not care what it is running on.
 *
 * A plain Kotlin library, not a Kotlin Multiplatform one, because the two things that consume it are both
 * JVM: Android runs the same bytecode the desktop does. `expect`/`actual` would be a source layout and a
 * build graph bought for no benefit.
 *
 * What it costs instead is a rule: nothing in here may touch an API a phone does not have. That rules out
 * `java.awt`, `javax.imageio`, `java.net.http` (absent from Android entirely, whatever the API level) and
 * `com.sun.net.httpserver`. It does not rule out `java.nio.file`, which Android has had since API 26 — the
 * minimum this project sets. Where the platforms genuinely differ, `core` declares an interface and the
 * platform modules answer it.
 */
plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        // The phone has to be able to load these classes. Android's toolchain reads JVM 21 bytecode but
        // desugars against a smaller library, so keeping the target at 11 avoids surprises in `core` that
        // would only appear once the APK was on a device.
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

apply(from = "../engine.gradle.kts")

dependencies {
    // Only to be compiled against: jvm brings the jar, and the phone the Android library with the same classes.
    compileOnly(files(tasks.named("fetchEngineJar")))
    api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
    api("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    /**
     * The one HTTP client both platforms have.
     *
     * The desktop used `java.net.http.HttpClient`, which Android does not ship at all. OkHttp runs on both
     * and, importantly, does not quietly drop the `Origin` header — the restriction in `HttpURLConnection`
     * that made every signed YouTube request answer 401 and took a long time to find.
     */
    api("com.squareup.okhttp3:okhttp:4.12.0")

    testImplementation(kotlin("test"))
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
}

tasks.test {
    useJUnitPlatform()
    // Every test gets a folder of its own under build/, never the listener's. Tests that played
    // something wrote it into the real playback log -- over a hundred invented failures in a week -- and
    // the folder lookup also migrates an older application folder, which no test run should be doing.
    systemProperty("noctorium.home", layout.buildDirectory.dir("test-home").get().asFile.absolutePath)
}

/**
 * Connect's stand-in computer, for testing the phone over USB without the desktop application: see
 * ConnectHarness in the tests. Signs in to a Noctorium service on this machine and nowhere else.
 *
 *     ./gradlew :core:connectHarness --args="--listen 127.0.0.1:47700 --commands build/harness/commands.txt"
 */
tasks.register<JavaExec>("connectHarness") {
    description = "Runs a headless Connect device, driven by commands, for testing a phone through adb."
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("app.noctorium.connect.ConnectHarnessKt")
    standardInput = System.`in`
    // Nothing of a real Noctorium's: its own folder, as the tests have.
    systemProperty("noctorium.home", layout.buildDirectory.dir("harness-home").get().asFile.absolutePath)
}

/**
 * Every stream widget, served with made-up songs and photographed in headless Chrome: see StreamWidgetLooks in the
 * tests. --out takes every look with every song, for looking at; --previews makes the pictures Settings shows.
 *
 *     ./gradlew :core:widgetLooks --args="--out build/widget-looks"
 *     ./gradlew :core:widgetLooks --args="--previews ../jvm/src/main/resources/app/noctorium/widgets/previews"
 */
tasks.register<JavaExec>("widgetLooks") {
    description = "Photographs every stream widget, playing made-up songs, in headless Chrome."
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("app.noctorium.widgets.StreamWidgetLooksKt")
    workingDir = projectDir
    systemProperty("noctorium.home", layout.buildDirectory.dir("looks-home").get().asFile.absolutePath)
}
