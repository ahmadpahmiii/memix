// The profiling tool module (P6-02a): records the Baseline Profile and holds the macrobenchmarks. It is a test-type module that
// targets :androidApp, runs only from the commands in docs/TECHNICAL_DESIGN.md -> Performance tooling, on a phone or emulator,
// and has no assertions: it prints numbers and writes a profile. Nothing here runs during assemble, lint or bundleRelease.
plugins {
    id("com.android.test")
    alias(libs.plugins.androidx.baselineprofile)
}

android {
    namespace = "app.memix.baselineprofile"
    compileSdk = libs.versions.android.compileSdk.get().toInt()
    targetProjectPath = ":androidApp"

    defaultConfig {
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

baselineProfile {
    // A phone or emulator that is already connected (the owner's Mac); no Gradle-managed device, which would download an image.
    useConnectedDevices = true
}

dependencies {
    implementation(libs.androidx.test.ext.junit)
    implementation(libs.androidx.uiautomator)
    implementation(libs.androidx.benchmark.macro.junit4)
}

androidComponents {
    // Macrobenchmark runs the app's variants only (the plugin points each producer variant at the matching app variant).
    beforeVariants(selector().all()) { it.enable = it.buildType == "release" || it.buildType == "benchmarkRelease" || it.buildType == "nonMinifiedRelease" }
}
