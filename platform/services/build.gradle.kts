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

compose.resources {
    customDirectory(sourceSetName = "iosMain", directoryProvider = generateIosBundledNotices.flatMap { layout.buildDirectory.dir("generated/iosCredits") })
}
