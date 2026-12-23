// Loads build-logic's classpath (AGP, Kotlin, Compose) once at the root, so modules apply those plugins by id.
plugins {
    id("memix.kmp.library") apply false
    alias(libs.plugins.sqldelight) apply false
    alias(libs.plugins.google.services) apply false
    alias(libs.plugins.firebase.crashlytics) apply false
    alias(libs.plugins.aboutlibraries) apply false
    alias(libs.plugins.androidx.baselineprofile) apply false
}

// Fails on a missing, untranslated or broken-format string in id, es, pt or hi (P5-06a, docs/TECHNICAL_DESIGN.md -> Translation check).
// The app's preBuild, every lint task (lint, lintDebug, lintFix...) and `check` depend on it, so CI and a local build both stop on it.
val checkTranslations = tasks.register<app.memix.l10n.CheckTranslationsTask>("checkTranslations") {
    group = "verification"
    description = "Fails when a string is missing, left in English or has mismatched format arguments in id, es, pt or hi."
    resourceFiles.from(
        fileTree(layout.projectDirectory) {
            include("**/src/*/composeResources/values*/*.xml", "**/src/*/res/values*/strings.xml")
            exclude("**/build/**", "**/.git/**", "**/.gradle/**", "**/node_modules/**", "androidApp/**")
        },
    )
    infoPlistFiles.from(fileTree(layout.projectDirectory.dir("iosApp")) { include("**/*.lproj/InfoPlist.strings") })
    rootDirectory.set(layout.projectDirectory)
    allowList.set(layout.projectDirectory.file("l10n/allow-same-as-english.txt"))
    stamp.set(layout.buildDirectory.file("l10n/checkTranslations.ok"))
}
allprojects {
    tasks.configureEach {
        if (name.startsWith("lint") || name == "preBuild") dependsOn(rootProject.tasks.named("checkTranslations"))
    }
}
tasks.register("check") { dependsOn(checkTranslations) }
