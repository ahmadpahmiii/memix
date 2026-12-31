import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

plugins {
    id("memix.kmp.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

kotlin {
    targets.withType<KotlinNativeTarget>().configureEach {
        binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
            binaryOption("bundleId", "app.memix.ComposeApp")
            // Swift implements the interfaces in :platform:services' IosNativeBridges.kt (Firebase, Google Mobile Ads, UMP), so Swift must see them (P7-08a2).
            export(projects.platform.services)
        }
    }
    sourceSets.commonMain.dependencies {
        implementation(projects.core.domain)
        implementation(projects.core.designsystem)
        implementation(projects.core.ui)
        implementation(projects.core.data)
        implementation(projects.engine.video)
        implementation(projects.engine.photo)
        implementation(projects.engine.segmentation)
        implementation(projects.platform.services)
        implementation(projects.feature.onboarding)
        implementation(projects.feature.home)
        implementation(projects.feature.templates)
        implementation(projects.feature.hub)
        implementation(projects.feature.sounds)
        implementation(projects.feature.drafts)
        implementation(projects.feature.videoEditor)
        implementation(projects.feature.photoEditor)
        implementation(projects.feature.stickerPack)
        implementation(projects.feature.stickers)
        implementation(projects.feature.mediaImport)
        implementation(projects.feature.export)
        implementation(projects.feature.account)
        implementation(projects.feature.credits)
        implementation(projects.feature.camera)
        implementation(libs.jetbrains.navigation.compose)
        implementation(libs.jetbrains.lifecycle.runtime.compose)
        implementation(libs.kotlinx.collections.immutable)
        // The debug save diff (EditorSaveDiffLog) compares projects as JSON trees.
        implementation(libs.kotlinx.serialization.json)
        implementation(project.dependencies.platform(libs.koin.bom))
        implementation(libs.koin.core)
        implementation(libs.koin.compose.viewmodel)
        // Template posters (P4-05a): Coil's image loader is built here and fetches through Ktor (the engines come with :core:data).
        implementation(libs.coil.compose)
        implementation(libs.coil.network.ktor3)
    }
    // The composition root opens :core:data's database with each platform's driver (DatabaseDriverModule).
    sourceSets.androidMain.dependencies {
        implementation(libs.koin.android)
        implementation(libs.sqldelight.android.driver)
    }
    sourceSets.iosMain.dependencies {
        api(projects.platform.services)
        implementation(libs.sqldelight.native.driver)
    }
}
