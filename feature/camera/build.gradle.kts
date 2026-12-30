plugins {
    id("memix.kmp.compose")
}

kotlin {
    sourceSets.commonMain.dependencies {
        implementation(projects.core.domain)
        implementation(projects.core.ui)
        implementation(libs.jetbrains.lifecycle.runtime.compose)
        // Back stops a clip, or asks before one is thrown away.
        implementation(libs.jetbrains.navigationevent.compose)
    }
}
