plugins {
    id("memix.kmp.compose")
}

kotlin {
    sourceSets.commonMain.dependencies {
        implementation(projects.core.domain)
        implementation(projects.core.model)
        implementation(projects.core.ui)
        implementation(libs.kotlinx.collections.immutable)
        // The pictures of the memes (the loader itself is built in the composition root).
        implementation(libs.coil.compose)
    }
}
