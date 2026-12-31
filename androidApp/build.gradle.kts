import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    alias(libs.plugins.google.services)
    alias(libs.plugins.firebase.crashlytics)
    alias(libs.plugins.aboutlibraries)
    alias(libs.plugins.androidx.baselineprofile)
}

/**
 * The release version code (P1-15): whole minutes since 1 Jan 2026 UTC. Every build the owner makes is higher than the
 * one before, whatever happens to git (a squash merge would lower a commit count), and it stays far below Play's limit of
 * 2,100,000,000. A ValueSource so the configuration cache asks the clock again for each release build instead of
 * freezing the first number it saw; builds that don't touch the release variant never read it.
 */
abstract class ReleaseVersionCodeSource : ValueSource<Int, ValueSourceParameters.None> {
    override fun obtain(): Int {
        val firstMinute = Instant.parse("2026-01-01T00:00:00Z")
        return Duration.between(firstMinute, Instant.now()).toMinutes().toInt()
    }
}

val releaseVersionCode = providers.of(ReleaseVersionCodeSource::class) {}

android {
    namespace = "app.memix.android"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "app.memix"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        // Debug and benchmark builds are never uploaded, so they keep 1 (and Gradle's configuration cache); the release
        // variant gets its number from releaseVersionCode below. versionName is bumped by hand at each phase end.
        versionCode = 1
        versionName = "0.1.0"
    }
    buildTypes {
        // The build the owner signs in Android Studio and uploads to Play (P1-15). R8 shrinks and renames the code and drops
        // unused resources; the rules are in proguard-rules.pro. No signingConfig here: the keystore stays on the owner's
        // Mac (docs/CREDENTIALS.md), so this variant builds unsigned in CI.
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // For measuring speed on a phone (P1-04): the release code, R8 included (it copies the release block above, so
        // it must stay below it), signed with the debug key so it installs from a laptop over a debug install (keeping
        // its data), profileable from the shell (src/benchmark), and with the hand-check hooks on
        // (res/values/hand_checks.xml). Never uploaded to Play.
        create("benchmark") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
    }
    // The Baseline Profile plugin adds two build types next to ours (P6-02a): nonMinifiedRelease (release code without R8, which
    // the generator records) and benchmarkRelease (release code with R8 and the profile, which the macrobenchmarks measure).
    // Both need the hand-check hooks the journeys open scenes with, so they read the same src/benchmark res and manifest as `benchmark`
    // (the fixture template assets of src/debug/assets are not shared; the editor journeys use the debug media pushed to files/).
    sourceSets.configureEach {
        if (name == "nonMinifiedRelease" || name == "benchmarkRelease") {
            res.directories.add("src/benchmark/res")
            manifest.srcFile("src/benchmark/AndroidManifest.xml")
        }
    }
    // The three fixture templates' pictures and clips (P4-05b) ship in debug and benchmark builds only, never in release.
    sourceSets.getByName("benchmark").assets.srcDir("src/debug/assets")
    // Play would send a phone only the languages in its system settings, but Android 13+ lets people pick another
    // language for one app (res/xml/locales_config.xml). Keeping every language in the base split keeps the export
    // notification's strings (res/values-xx in :platform:services) in that language too.
    bundle {
        language {
            enableSplit = false
        }
    }
    lint {
        checkDependencies = true // the KMP library modules have no lint task of their own
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// The Baseline Profile consumer side (P6-02a, docs/TECHNICAL_DESIGN.md -> Performance tooling). The profile is recorded by :baselineprofile on a
// phone or emulator and saved into src/main/generated/baselineProfiles/, which the release build packs as assets/dexopt/baseline.prof.
// Generation never runs inside assemble, lint or bundle (it needs a device), so CI is unaffected.
baselineProfile {
    automaticGenerationDuringBuild = false
    saveInSrc = true
    mergeIntoMain = true
    // The startup profile (the generateStartup journey) lays the dex out for faster cold starts. Off unless set (the plugin leaves AGP's
    // experimental R8 startup-optimization switch alone); verified in the plugin 1.5.0 bytecode.
    dexLayoutOptimization = true
}

// Build-time values from local.properties (not committed), or empty. Read as a file provider so the configuration cache
// notices when the file changes. memix.media.baseUrl is the fallback for Remote Config's media_base_url (P3-13);
// memix.supabase.url and memix.supabase.publishableKey say where the catalog lives (P3-01, docs/CREDENTIALS.md).
fun localProperty(name: String): Provider<String> =
    providers.fileContents(rootProject.layout.projectDirectory.file("local.properties"))
        .asText
        .map { text -> Properties().apply { load(text.reader()) }.getProperty(name).orEmpty().trim() }
        .orElse("")

// The catalog settings are checked at build time (P3-01), because a build that lacks them runs but shows only the saved
// catalog, and a build that holds a secret key would ship it.
//   - Every variant: memix.supabase.publishableKey must be a publishable key ("sb_publishable_...") or a JWT whose role is
//     "anon". A "sb_secret_..." key or a "service_role" JWT fails the build.
//   - The release variant also needs memix.supabase.url and the key to be set, unless -Pmemix.catalogConfig=none is passed
//     (CI's setting: it only checks R8 and uploads nothing). The owner's Play bundle is built without the flag.
val supabaseUrlSetting = localProperty("memix.supabase.url")
val supabaseKeySetting = localProperty("memix.supabase.publishableKey")
val catalogConfigNone = providers.gradleProperty("memix.catalogConfig").map { choice ->
    if (choice != "none") throw GradleException("memix.catalogConfig must be none, not '$choice'.")
    true
}.orElse(false)

val checkSupabaseKeyIsPublic = tasks.register("checkSupabaseKeyIsPublic") {
    val key = supabaseKeySetting
    doLast {
        val value = key.get()
        // A JWT key carries its role in the payload (the middle part, base64url JSON).
        val jwtRole = value.split('.').getOrNull(1)
            ?.let { payload -> runCatching { String(Base64.getUrlDecoder().decode(payload)) }.getOrNull() }
            ?.let { json -> Regex("\"role\"\\s*:\\s*\"([^\"]*)\"").find(json)?.groupValues?.get(1) }
        val isPublishable = value.startsWith("sb_publishable_") || (value.startsWith("eyJ") && jwtRole == "anon")
        if (value.isNotEmpty() && !isPublishable) {
            throw GradleException(
                "memix.supabase.publishableKey in local.properties is not a publishable key (sb_publishable_... or an anon JWT). " +
                    "A secret or service_role key must never go into the app. See docs/CREDENTIALS.md.",
            )
        }
    }
}

// Signing in with Google (L-76): only the public id of the web client may go into the app, never its secret (docs/runbooks/sign-in.md).
val checkGoogleClientIdIsPublic = tasks.register("checkGoogleClientIdIsPublic") {
    val clientId = localProperty("memix.google.webClientId")
    doLast {
        if (clientId.get().isNotEmpty() && !clientId.get().endsWith(".apps.googleusercontent.com")) {
            throw GradleException("memix.google.webClientId in local.properties is not a client ID (it ends in .apps.googleusercontent.com). The client secret must never go into the app.")
        }
    }
}
val checkCatalogConfigIsSet = tasks.register("checkCatalogConfigIsSet") {
    val url = supabaseUrlSetting
    val key = supabaseKeySetting
    val skip = catalogConfigNone
    doLast {
        if (!skip.get() && (url.get().isEmpty() || key.get().isEmpty())) {
            throw GradleException(
                "The release build has no catalog settings: set memix.supabase.url and memix.supabase.publishableKey in " +
                    "local.properties, or pass -Pmemix.catalogConfig=none for a build that is never uploaded (CI).",
            )
        }
    }
}

// AdMob ids (P5-01, docs/CREDENTIALS.md). Debug and benchmark builds always use Google's public test ids, so a phone you test on
// never sends traffic to the real ad units. The release variant reads memix.admob.appId and the unit ids (rewarded from P5-02,
// interstitial from P5-03) from local.properties.
//   - Every variant: a set id must have AdMob's shape, because the SDK stops the app at launch on a malformed app id.
//   - The release variant also needs memix.admob.appId, memix.admob.rewardedId and memix.admob.interstitialId, and none may be Google's test id, unless -Pmemix.adsConfig=none is
//     passed (CI's setting: it only checks R8 and uploads nothing; the flag also forces the test ids into the bundle, even when
//     local.properties holds real ones). The owner's Play bundle
//     is built without the flag.
val testAdMobAppId = "ca-app-pub-3940256099942544~3347511713"
val testRewardedUnitId = "ca-app-pub-3940256099942544/5224354917"
val testInterstitialUnitId = "ca-app-pub-3940256099942544/1033173712"
val admobAppIdSetting = localProperty("memix.admob.appId")
val admobRewardedIdSetting = localProperty("memix.admob.rewardedId")
val admobInterstitialIdSetting = localProperty("memix.admob.interstitialId")
val adsConfigNone = providers.gradleProperty("memix.adsConfig").map { choice ->
    if (choice != "none") throw GradleException("memix.adsConfig must be none, not '$choice'.")
    true
}.orElse(false)

val checkAdMobIdsAreWellFormed = tasks.register("checkAdMobIdsAreWellFormed") {
    val appId = admobAppIdSetting
    val unitIds = listOf("memix.admob.rewardedId" to admobRewardedIdSetting, "memix.admob.interstitialId" to admobInterstitialIdSetting)
    doLast {
        if (appId.get().isNotEmpty() && !Regex("ca-app-pub-\\d{16}~\\d{10}").matches(appId.get())) {
            throw GradleException("memix.admob.appId in local.properties is not an AdMob app id (ca-app-pub-<16 digits>~<10 digits>). See docs/CREDENTIALS.md.")
        }
        unitIds.forEach { (name, id) ->
            if (id.get().isNotEmpty() && !Regex("ca-app-pub-\\d{16}/\\d{10}").matches(id.get())) {
                throw GradleException("$name in local.properties is not an AdMob ad unit id (ca-app-pub-<16 digits>/<10 digits>). See docs/CREDENTIALS.md.")
            }
        }
    }
}
val checkAdMobConfigIsSet = tasks.register("checkAdMobConfigIsSet") {
    val appId = admobAppIdSetting
    // The ad units a release build cannot ship without, and Google's test unit each must not be (P5-03 the interstitial, P5-02 the rewarded one).
    val requiredUnits = mapOf(
        "memix.admob.rewardedId" to (admobRewardedIdSetting to testRewardedUnitId),
        "memix.admob.interstitialId" to (admobInterstitialIdSetting to testInterstitialUnitId),
    )
    val skip = adsConfigNone
    val testId = testAdMobAppId
    doLast {
        if (skip.get()) return@doLast
        if (appId.get().isEmpty()) {
            throw GradleException(
                "The release build has no AdMob app id: set memix.admob.appId in local.properties, or pass -Pmemix.adsConfig=none " +
                    "for a build that is never uploaded (CI).",
            )
        }
        if (appId.get() == testId) {
            throw GradleException("memix.admob.appId is Google's public test app id. A release build needs the real one (docs/CREDENTIALS.md).")
        }
        requiredUnits.forEach { (name, setting) ->
            val (unitId, testUnitId) = setting
            if (unitId.get().isEmpty()) {
                throw GradleException("The release build has no ad unit id: set $name in local.properties, or pass -Pmemix.adsConfig=none for a build that is never uploaded (CI).")
            }
            if (unitId.get() == testUnitId) {
                throw GradleException("$name is Google's public test ad unit. A release build needs the real one (docs/CREDENTIALS.md).")
            }
        }
    }
}
tasks.configureEach {
    if (name == "preBuild") dependsOn(checkSupabaseKeyIsPublic, checkGoogleClientIdIsPublic, checkAdMobIdsAreWellFormed)
    if (name == "preReleaseBuild") dependsOn(checkCatalogConfigIsSet, checkAdMobConfigIsSet)
}

// The setting for the release variant, Google's test id otherwise (and for a release build that is never uploaded).
// With -Pmemix.adsConfig=none the flag forces Google's test id even when local.properties holds a real one, so a bundle built
// for CI's R8 check can never serve real ads.
fun adMobId(real: Boolean, setting: Provider<String>, testId: String): Provider<String> =
    setting.zip(adsConfigNone) { value, forceTest -> if (real && !forceTest && value.isNotEmpty()) value else testId }

// The Fonts list and the bundled non-Maven files for the Credits screen (P5-07); the open-source list is AboutLibraries' (above).
androidComponents {
    onVariants { variant ->
        val notices = tasks.register<app.memix.licenses.GenerateBundledNoticesTask>("generateBundledNotices${variant.name.replaceFirstChar { it.uppercase() }}") {
            manifest.set(layout.projectDirectory.file("license-config/bundled-notices.json"))
            licenseTexts.set(rootProject.layout.projectDirectory.dir("core/designsystem/licenses"))
            fontFiles.set(rootProject.layout.projectDirectory.dir("core/designsystem/src/commonMain/composeResources/font"))
            // Any module's bundled model files, so a new one in another module is caught too (the walk skips build output).
            modelFiles.from(
                rootProject.fileTree(rootProject.layout.projectDirectory) {
                    listOf("assets", "resources", "composeResources").forEach { dir -> listOf("tflite", "task", "bin").forEach { ext -> include("**/src/*/$dir/**/*.$ext") } }
                    exclude("**/build/**", "**/.git/**", "**/.gradle/**")
                },
            )
        }
        variant.sources.assets?.addGeneratedSourceDirectory(notices, app.memix.licenses.GenerateBundledNoticesTask::outputDir)
        variant.manifestPlaceholders.put("mediaBaseUrl", localProperty("memix.media.baseUrl"))
        variant.manifestPlaceholders.put("supabaseUrl", localProperty("memix.supabase.url"))
        variant.manifestPlaceholders.put("supabasePublishableKey", localProperty("memix.supabase.publishableKey"))
        variant.manifestPlaceholders.put("googleWebClientId", localProperty("memix.google.webClientId"))
        variant.manifestPlaceholders.put("privacyPolicyUrl", localProperty("memix.privacy.policyUrl"))
        // Only the release variant reads the real ids; a release build without them stops at checkAdMobConfigIsSet (or, with
        // -Pmemix.adsConfig=none, carries Google's test ids).
        val usesRealAdIds = variant.buildType == "release"
        variant.manifestPlaceholders.put("admobAppId", adMobId(usesRealAdIds, admobAppIdSetting, testAdMobAppId))
        variant.manifestPlaceholders.put("admobRewardedId", adMobId(usesRealAdIds, admobRewardedIdSetting, testRewardedUnitId))
        variant.manifestPlaceholders.put("admobInterstitialId", adMobId(usesRealAdIds, admobInterstitialIdSetting, testInterstitialUnitId))
    }
    onVariants(selector().withBuildType("release")) { variant ->
        variant.outputs.forEach { output -> output.versionCode.set(releaseVersionCode) }
    }
}

// Crashlytics adds uploadCrashlyticsMappingFile<Variant> to every minified variant and runs it right after R8. The
// upload fails the build when it can't reach Firebase, so it is limited to what is useful:
//   release (default): the owner's Play build, with the Mac online.
//   all: also benchmark, for the one-time check that a crash is deobfuscated (docs/TECHNICAL_DESIGN.md → Release builds).
//   none: CI, whose google-services.json is a placeholder.
// Pass it as -Pmemix.mappingUpload=<release|all|none>.
val mappingUploadTaskPrefix = "uploadCrashlyticsMappingFile"
val mappingUploadVariants: Set<String> = when (val choice = providers.gradleProperty("memix.mappingUpload").getOrElse("release")) {
    "release" -> setOf("Release")
    "all" -> setOf("Release", "Benchmark")
    "none" -> emptySet()
    else -> throw GradleException("memix.mappingUpload must be release, all or none, not '$choice'.")
}
tasks.configureEach {
    val variant = name.removePrefix(mappingUploadTaskPrefix)
    val isMappingUpload = variant != name
    if (isMappingUpload && variant !in mappingUploadVariants) enabled = false
}

// Every runtime library's license, from the resolved classpath of each variant (P5-07). strictMode makes the build fail when a library's
// licenses are not all on the allow-list, so a GPL or LGPL dependency can never ship. docs/TECHNICAL_DESIGN.md -> Credits and licenses.
aboutLibraries {
    // No network at build time: the license texts come from license-config/licenses, so a missing site can't blank a license page.
    offlineMode = true
    collect {
        configPath = file("license-config")
    }
    license {
        strictMode = com.mikepenz.aboutlibraries.plugin.StrictMode.FAIL
        // Licenses that allow shipping in a closed-source app. The two Google terms cover Play services and ML Kit, which the app is allowed to ship.
        // CC BY is there for the animated emoji stickers and the photos the Make HD model learned from (license-config/bundled-notices.json); it asks for the credit the Credits screen gives.
        allowedLicenses.addAll("Apache-2.0", "MIT", "BSD-3-Clause", "ASDKL", "CC-BY-4.0", "CC-BY-2.0")
        // Matching, read from the plugin's 15.3.0 bytecode (BaseAboutLibrariesTask): the map key is a license's name or id, exactly; each value
        // is matched against a library's id by SUBSTRING (`uniqueId.contains(entry)`), not exactly and not by prefix. So every entry is an
        // artifact id written out in full, and a new artifact whose id contains one of them would be let through: keep them this long.
        allowedLicensesMap = mapOf(
            // Google's ML Kit libraries (the Subject Segmentation photo cut-out) carry no SPDX id.
            "ML Kit Terms of Service" to listOf("com.google.mlkit", "com.google.android.gms:play-services-mlkit-subject-segmentation"),
            // The one allowed GPL entry: checker-compat-qual lists "GPL2 with the classpath exception" and MIT as alternatives (annotations only);
            // Memix uses it under MIT. Exactly this artifact: any other GPL or LGPL library still fails the build.
            "GNU General Public License, version 2 (GPL2), with the classpath exception" to listOf("org.checkerframework:checker-compat-qual"),
        )
    }
}

dependencies {
    implementation(projects.composeApp)
    implementation(projects.platform.services) // LanguageOverride, applied in attachBaseContext
    implementation(libs.androidx.activity.compose)
    implementation(project.dependencies.platform(libs.koin.bom))
    implementation(libs.koin.android)
    // Reports leaked screens, ViewModels and views on the phone in debug builds; nothing ships in release.
    debugImplementation(libs.leakcanary.android)
    // Installs the baseline profile on first launch where Play has not (sideloaded and benchmark builds), and lets macrobenchmarks read profile state.
    implementation(libs.androidx.profileinstaller)
    baselineProfile(projects.baselineprofile)
}
