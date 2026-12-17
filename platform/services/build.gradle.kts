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
