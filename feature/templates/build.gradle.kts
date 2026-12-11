plugins {
    id("memix.kmp.compose")
}

kotlin {
    sourceSets.commonMain.dependencies {
        implementation(projects.core.domain)
        implementation(projects.core.model)
        implementation(projects.core.ui)
        implementation(libs.kotlinx.collections.immutable)
        // Posters in the grid and under the preview (the loader itself is built in the composition root).
        implementation(libs.coil.compose)
        // Stops the preview when the app goes to the background (LifecycleEventEffect).
        implementation(libs.jetbrains.lifecycle.runtime.compose)
    }
}
