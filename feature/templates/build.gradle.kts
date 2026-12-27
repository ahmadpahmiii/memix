plugins {
    id("memix.kmp.compose")
}

kotlin {
    sourceSets.commonMain.dependencies {
        implementation(projects.core.domain)
        implementation(projects.core.model)
        implementation(projects.core.ui)
        // The system picker's import of a clip into a slot: its copy, its sheet and its failures are P1-02's.
        implementation(projects.feature.mediaImport)
        implementation(libs.kotlinx.collections.immutable)
        // Posters in the grid and under the preview (the loader itself is built in the composition root).
        implementation(libs.coil.compose)
        // Stops the preview when the app goes to the background (LifecycleEventEffect).
        implementation(libs.jetbrains.lifecycle.runtime.compose)
        // Back ends a search first.
        implementation(libs.jetbrains.navigationevent.compose)
    }
}
