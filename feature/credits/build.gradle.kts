plugins {
    id("memix.kmp.compose")
}

kotlin {
    sourceSets.commonMain.dependencies {
        implementation(projects.core.domain)
        implementation(projects.core.model)
        implementation(projects.core.ui)
        implementation(libs.kotlinx.collections.immutable)
        // Back clears the search before it leaves the screen.
        implementation(libs.jetbrains.navigationevent.compose)
    }
}
