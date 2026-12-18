plugins {
    // Compose for the two system screens the app opens and gets results from (the photo picker and the storage
    // manager), and Compose resources for the bundled starter sounds (P1-08).
    id("memix.kmp.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

kotlin {
    sourceSets.commonMain.dependencies {
        implementation(projects.core.domain)
        implementation(libs.kotlinx.serialization.json)
        implementation(project.dependencies.platform(libs.koin.bom))
        implementation(libs.koin.core)
        // The iOS swipe-back lock registers a back handler (SwipeBackLock).
        implementation(libs.jetbrains.navigationevent.compose)
    }
    sourceSets.androidMain.dependencies {
        implementation(libs.koin.android)
        implementation(libs.androidx.activity.compose)
        implementation(project.dependencies.platform(libs.firebase.bom))
        implementation(libs.firebase.analytics)
        implementation(libs.firebase.crashlytics)
        implementation(libs.firebase.config)
        // AdMob and the consent forms (P5-01). Nothing in them runs until the consent gate asks.
        implementation(libs.play.services.ads)
        implementation(libs.user.messaging.platform)
    }
}

// The Fonts list for the iOS Credits screen (P7-08a1): the same manifest, license texts and generator as Android's `generateBundledNotices*`
// (androidApp), written into a Compose resources folder that only the iOS source set bundles, as `files/credits/bundled_notices.json`.
// The check that every font and model file has a manifest entry runs here too.
val generateIosBundledNotices = tasks.register<app.memix.licenses.GenerateBundledNoticesTask>("generateIosBundledNotices") {
    manifest.set(rootProject.layout.projectDirectory.file("androidApp/license-config/bundled-notices.json"))
    licenseTexts.set(rootProject.layout.projectDirectory.dir("core/designsystem/licenses"))
    fontFiles.set(rootProject.layout.projectDirectory.dir("core/designsystem/src/commonMain/composeResources/font"))
    modelFiles.from(
        rootProject.fileTree(rootProject.layout.projectDirectory) {
            listOf("assets", "resources", "composeResources").forEach { dir -> listOf("tflite", "task", "bin").forEach { ext -> include("**/src/*/$dir/**/*.$ext") } }
            exclude("**/build/**", "**/.git/**", "**/.gradle/**")
        },
    )
    outputDir.set(layout.buildDirectory.dir("generated/iosCredits/files"))
}

// The Open-source software list for iOS from the same file the Android build writes (AboutLibraries, release classpath, so one source of truth and
// the same license allow-list that fails the build on a GPL or LGPL library), minus the groups that only exist in the Android app. Over-including a
// shared library is harmless; the Swift packages (Firebase, Google Mobile Ads, UMP) are added by P7-08a2 as `assets` in bundled-notices.json.
val androidOnlyLibraryGroups = listOf(
    "androidx.media3", "androidx.appcompat", "androidx.fragment", "androidx.emoji2", "androidx.privacysandbox", "androidx.customview", "androidx.profileinstaller",
    "androidx.startup", "androidx.work", "androidx.activity", "com.google.mlkit", "com.google.mediapipe", "com.google.android.", "com.google.firebase",
    "com.google.guava", "com.squareup.okhttp3", "io.ktor:ktor-client-okhttp",
)
val generateIosAboutLibraries = tasks.register("generateIosAboutLibraries") {
    val androidList = rootProject.layout.projectDirectory.file("androidApp/build/generated/aboutLibraries/release/res/raw/aboutlibraries.json")
    val output = layout.buildDirectory.file("generated/iosCredits/files/credits/aboutlibraries.json")
    // A local copy: the task's action must not reach back into the script object (configuration cache).
    val excludedGroups = androidOnlyLibraryGroups.toList()
    dependsOn(":androidApp:prepareLibraryDefinitionsRelease")
    inputs.files(androidList)
    inputs.property("excludedGroups", excludedGroups)
    outputs.file(output)
    doLast {
        @Suppress("UNCHECKED_CAST")
        val all = groovy.json.JsonSlurper().parse(androidList.asFile) as MutableMap<String, Any?>
        val libraries = (all["libraries"] as List<Map<String, Any?>>).filter { library ->
            val id = library["uniqueId"] as String
            excludedGroups.none { id.startsWith(it) }
        }
        all["libraries"] = libraries
        output.get().asFile.apply { parentFile.mkdirs() }.writeText(groovy.json.JsonOutput.toJson(all))
    }
}

compose.resources {
    customDirectory(sourceSetName = "iosMain", directoryProvider = generateIosBundledNotices.flatMap { generateIosAboutLibraries.map { layout.buildDirectory.dir("generated/iosCredits").get() } })
}
