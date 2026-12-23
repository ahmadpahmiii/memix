plugins {
    id("memix.kmp.library")
}

// The decoders of animated stickers (GIF, WebP), shared by the video engine's sticker overlay (P4-12a) and the photo editor's canvas and GIF export
// (P4-12b). Engines may not depend on each other, so the one copy of the decoders lives here. Android only; iOS joins with P7-03 and P7-09.
kotlin {
    sourceSets.commonMain.dependencies {
        implementation(projects.core.domain)
        api(projects.core.model)
    }
    sourceSets.androidMain.dependencies {
        implementation(libs.kotlinx.coroutines.android)
    }
}
