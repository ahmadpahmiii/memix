plugins {
    // Compose only for the preview surface the composition root hands to the editor (VideoPreviewSurface).
    id("memix.kmp.compose")
}

// The Core Image kernels of the iOS compositor live as files (engine/video/kernels, which CI's iOS job compiles too) and become a Kotlin object for iosMain; the shared_* ones are
// drawn with on Android too and become one for commonMain.
val generateKernelSources = tasks.register<app.memix.kernels.GenerateKernelSourcesTask>("generateKernelSources") {
    kernelDirectory.set(layout.projectDirectory.dir("kernels"))
    outputDir.set(layout.buildDirectory.dir("generated/kernelSources"))
    sharedOutputDir.set(layout.buildDirectory.dir("generated/sharedKernels"))
}

kotlin {
    sourceSets.iosMain.get().kotlin.srcDir(generateKernelSources.flatMap { it.outputDir })
    sourceSets.commonMain.get().kotlin.srcDir(generateKernelSources.flatMap { it.sharedOutputDir })
    sourceSets.commonMain.dependencies {
        implementation(projects.core.domain)
        // The scene-captions interface the photo editor draws text through (P2-03); this engine implements it.
        implementation(projects.core.ui)
        implementation(project.dependencies.platform(libs.koin.bom))
        implementation(libs.koin.core)
    }
    // Media3 renders on Android; iOS gets AVFoundation in Phase 7 (P7-03 to P7-05).
    sourceSets.androidMain.dependencies {
        // The GIF and WebP decoders the sticker overlay draws from (P4-12a; shared with the photo editor since P4-12b).
        implementation(projects.engine.animation)
        implementation(libs.media3.transformer)
        implementation(libs.media3.effect)
        implementation(libs.media3.common)
        // The export's gallery muxer (P1-12): Mp4Muxer over the gallery item's file descriptor, with orientation data.
        implementation(libs.media3.muxer)
        implementation(libs.media3.container)
        implementation(libs.media3.ui.compose)
        // Steady video (L-58): reads a file with the player's own parser, so a picture has the same time here and on screen.
        implementation(libs.media3.inspector)
        // Auto captions (L-56): a thin client; the recognizer and its languages live in Google's speech app on the phone.
        implementation(libs.mlkit.speech.recognition)
        // The camera inside Memix (L-64).
        implementation(libs.androidx.camera.camera2)
        implementation(libs.androidx.camera.video)
        implementation(libs.androidx.camera.view)
        implementation(libs.kotlinx.coroutines.android)
        implementation(libs.koin.android)
    }
}
