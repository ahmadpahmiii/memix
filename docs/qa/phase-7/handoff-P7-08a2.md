# Handoff: P7-08a2, Firebase, AdMob, consent and the tracking prompt on iOS

Status: **written; type-checked on Linux** (`:platform:services` and `:composeApp` `compileIosMainKotlinMetadata`), Android `:androidApp:assembleDebug`, `lint`, `compileCommonMainKotlinMetadata`, `checkTranslations` pass locally. **The Swift code and the project file have never been compiled by me** (no Xcode here); CI's new "Build the iOS app" step is their first compile. **Nothing has run on a Mac or iPhone.** CI result for the head: see the last section.

## What is built

| Piece | Where |
| --- | --- |
| Interop seam: callback interfaces and `IosNativeServices` | `platform/services/src/iosMain/.../IosNativeBridges.kt` |
| Kotlin services over the seam | `IosFirebase.kt` (`IosLogger`, `IosAnalytics`, `IosAppConfig`), `IosAdsConsent.kt`, `IosAds.kt`, `IosTrackingPermission.kt`; bindings in `PlatformServices.ios.kt` (every `TODO(P7-08)` stub removed) |
| Swift wrapper (forwards only, no rules) | `iosApp/iosApp/Native/` (`NativeServices`, `FirebaseBridges`, `UmpConsentBridge`, `AdMobBridge`, `FrontViewController`, `NativeErrors`), `iOSApp.swift` calls `NativeServices.install()` before Koin |
| Framework exports `:platform:services` so Swift sees the interfaces | `composeApp/build.gradle.kts` |
| Tracking permission (domain) | `consent/TrackingPermission.kt`: `TrackingPermission`, `NoTrackingPermission` (Android), `AskTrackingPermissionUseCase`, `OpenAdTrackingSettingsUseCase`; `AboutInfo.showsAdTracking` |
| App root asks when Home is free | `App.kt` (one `LaunchedEffect` on the existing `consentFormAllowed` flag), Koin in `Koin.kt` |
| About "Ad tracking" row (iOS only, last in Privacy) | `AboutSheet.kt`, `AboutUiState.kt`, `AboutViewModel.kt` |
| Strings (3, five languages): `about_ad_tracking`, `about_ad_tracking_body` (the two deferred from P7-02a) and `about_open_settings_a11y` in `feature/home` | `feature/home/.../composeResources/values*/strings.xml` |
| Project file: three exact-version packages, six product links, two script phases ("Check ad config", "Upload Crashlytics symbols"), `Config.xcconfig` | `iosApp/iosApp.xcodeproj/project.pbxproj` |
| Info.plist: `GADApplicationIdentifier`, SKAdNetwork (Google's id), analytics collection off and every consent type denied, the `Memix*` build values | `iosApp/Info.plist` |
| Config files | `iosApp/Config.xcconfig` (committed defaults), `iosApp/Config.local.xcconfig.example`, `.gitignore` for `GoogleService-Info.plist` and `Config.local.xcconfig` |
| Licenses of the Swift packages in the iOS Credits list | `iosApp/license-config/` (manifest + 8 texts), `generateIosSwiftPackageNotices` in `platform/services/build.gradle.kts`, `NoticeBook` third file |
| `AdSlot` and `AdShowEnd` moved to commonMain (pure Kotlin, iOS reuses them; Android unchanged) | `platform/services/src/commonMain/.../AdSlot.kt`, `AdShowEnd.kt` |
| CI builds the iOS app | `.github/workflows/ci.yml` (Xcode 26 selection, SPM cache, `xcodebuild build`) |
| Docs | `docs/TECHNICAL_DESIGN.md` (new section, decision row, stale lines), `docs/CREDENTIALS.md`, `ios-port` and `memix-architecture` skills, `docs/qa/phase-7/owner-checklist-P7-08.md`, hand checks `engineer-hand-checks.md` -> "P7-08b, part 2" |

## How the verification of APIs went

Google's documentation host (`developers.google.com`) and `firebase.google.com` are not reachable from this session (the sandbox does not resolve them), so I read the primary sources that are on GitHub instead:

- **Versions:** `git ls-remote --tags` on the three package repos and the release pages (22 Dec 2026): Firebase Apple SDK 13.3.0 (needs Xcode 26.2+, swift-tools 6.2, read in its `Package.swift`), Google Mobile Ads 13.13.0 (`Package.swift` read at the tag: iOS 13+, depends on UMP `1.1.0..<4.0.0`), UMP 3.1.0. The Firebase dependency list (GoogleAppMeasurement 13.2.x, GoogleUtilities, GoogleDataTransport, Promises, nanopb) is from its `Package.swift`; which packages a product links I read from the target dependencies (interop-ios, grpc, abseil, leveldb and gtm-session-fetcher belong to Auth and Firestore and are not linked, so they are not in the license list).
- **Swift API names** (Google Mobile Ads 12+ dropped the `GAD` prefix): from Google's sample repository `googleads/googleads-mobile-ios-examples` at `main` (`Swift/admob`): `InterstitialAd.load(with:request:)`, `RewardedAd.load(with:request:)`, `present(from:)` and the reward trailing closure, `FullScreenContentDelegate` and `FullScreenPresentingAd` callbacks, `MobileAds.shared.start()`, `ConsentInformation.shared` (`canRequestAds`, `privacyOptionsRequirementStatus == .required`, `requestConsentInfoUpdate(with:)`), `RequestParameters`, `DebugSettings`, `ConsentForm.loadAndPresentIfRequired(from:)`, `ConsentForm.presentPrivacyOptionsForm(from:)`. **Not confirmed from a source I could read:** `ConsentForm.load()` and `form.present(from:)` (the async forms, taken from the ObjC selectors and Swift import rules), `MobileAds.shared.start(completionHandler:)` with a trailing closure, `requestConfiguration.maxAdContentRating = .teen`, `ConsentInformation.shared.reset()`, `DebugGeography.EEA` (it is in Google's sample as a comment). Firebase: `Analytics.setConsent` with `.analyticsStorage` / `.granted` and `Analytics.setAnalyticsCollectionEnabled` (a Google page for consent mode, via search), `Crashlytics.crashlytics().log` and `record(error:)`, `RemoteConfig.remoteConfig().fetchAndActivate`, `configValue(forKey:).source` are from memory of the public API and **unverified**. If CI's Swift compile fails, these are the lines to look at first.
- **Info.plist keys** `FIREBASE_ANALYTICS_COLLECTION_ENABLED` (Google's consent-mode page, via search) and `GOOGLE_ANALYTICS_DEFAULT_ALLOW_*` (from memory, unverified): a wrong name would leave analytics collecting before consent, so hand check 7 looks at it first (no events in DebugView before the answer).
- **ATT:** `platform.AppTrackingTransparency.ATTrackingManager` resolves in the Kotlin/Native bindings (the Linux metadata compile found it); the Swift-side names are not needed.

## Decisions (owner rule: take the recommendation, list it; the PM logs from here)

1. **Interop as the PM recommended:** thin Swift wrapper in `iosApp`, Swift objects handed to Kotlin through `IosNativeServices` before Koin starts, Kotlin implements the real domain interfaces over it. Confirmed after reading the code: the interfaces needed are `Analytics`, `AppConfig`, `Logger` (Crashlytics), `AdsConsent`, `Ads`; no new domain interface was required except the tracking one.
2. **The seam lives in `:platform:services` and the framework exports that module** (`export(...)` plus an iosMain `api` dependency), instead of declaring the interfaces in `:composeApp`: platform code must stay in `:platform:services` (architecture rule 3), and it cannot depend on `:composeApp`. Cost: the generated header lists that module's public API. **Unverified on a real link** (needs macOS): CI's `xcodebuild` is the first time the export is linked into Swift.
3. **Callbacks are named interfaces** (`NativeCompletion`, `NativeAdLoadResult`, `NativeAdEvents`), not Kotlin lambdas, because a Kotlin lambda is imported in Swift returning `KotlinUnit`.
4. **The consent answers (TCF purposes, GPP keys) are read by Kotlin from `NSUserDefaults`**, so Swift passes no consent strings and the GDPR/GPP/US-state rules are the same shared code as Android.
5. **Tracking prompt trigger = the existing "Home is free" flag** (`consentFormAllowed`) plus `AskTrackingPermissionUseCase`: it waits for the consent check to settle, skips while the first-run Region sheet is unconfirmed, then waits 0.8 s and asks if "not determined" and the app is active. Re-asked each time Home is free until answered, which is the spec's "one retry at a later Home start" in a simpler form (the spec says once more at the next cold start; mine retries within the run too, and never when answered). I judged the spec's cold-start-only wording to be about not nagging, which "decided" already guarantees.
6. **No ad request before the tracking answer:** `IosAds.initialize` waits for the answer; preload and show calls skip at once until the SDK has started, so an export never waits on a dialog. Consequence: if the person never gets asked in a run (always in an editor), ads do not load that run.
7. **Ad config:** Debug always carries Google's public iOS test ids in the project's Debug settings; Release fails a build phase on an empty or test id unless `MEMIX_ADS_CONFIG=none`. This mirrors Android's `-Pmemix.adsConfig=none`. There is no separate benchmark build type on iOS.
8. **CI without the real files:** no placeholder plist is needed: `NativeServices.install` checks that `GoogleService-Info.plist` is in the bundle and leaves Firebase off otherwise, and the plist is not referenced by the project (the target's folder is synchronised), so the build does not need it. CI also needs no AdMob id (Debug).
9. **Xcode on CI:** Firebase 13 needs 26.2+; the step picks the newest `Xcode_26*.app` on the runner and fails with the list of installed Xcodes if there is none. **If CI shows the runner has no suitable Xcode,** the fallback is pinning Firebase to the last 12.x (`12.19.3`) in the project file and deleting the selection step.
10. **Package pins:** exact versions in the project file; `Package.resolved` is for the owner to commit after the first resolve (checklist step 1). Transitive library versions in the license list are the latest in each declared range at 22 Dec; the owner compares with `Package.resolved`.
11. **SKAdNetwork:** only Google's own id is in `Info.plist`; the long buyer list is a paste for the owner (I could not read Google's page), costing revenue not stability.
12. **The Swift packages' licenses** are Apache-2.0 (nanopb: zlib) from each repository's `LICENSE` at the pinned tag. For GoogleAppMeasurement, Google Mobile Ads and UMP the repositories are Swift Package Manager distributions of Google's compiled libraries; the copyright line says the compiled library is provided under Google's terms. A lawyer-level check of that wording is not done.
13. **Crashlytics symbol upload** is a build phase that skips quietly with no plist or no SDK script, so CI and plain builds are unaffected. The SDK's script path assumes the default derived-data layout (`BUILD_DIR` minus `/Build/*`, then `SourcePackages/...`); with a custom `-clonedSourcePackagesDirPath` (as CI uses) it is skipped with a warning, which is what we want in CI.
14. **Debug hand-check launch arguments** for consent (`-memix.consentDebugGeography eea`, `-memix.consentReset YES`) replace Android's `ConsentDebug` extras; both are `#if DEBUG`.
15. **The app's `Supabase`, media base URL and policy URL on iOS** now come from Info.plist keys (build settings), replacing three `TODO(P7-08)` empty values. This was in the stubs' own TODO text, so I did it; with the file empty the catalog serves from the phone only, as before.

## Owner steps

`docs/qa/phase-7/owner-checklist-P7-08.md`: resolve the packages and commit `Package.resolved`; put `GoogleService-Info.plist` in `iosApp/iosApp/`; create the AdMob iOS app and units and fill `iosApp/Config.local.xcconfig`; paste Google's SKAdNetwork list; check the dSYM upload; App Store privacy answers.

## Known limits and open items

- **The app has no `PrivacyInfo.xcprivacy` of its own.** The Firebase and Google Mobile Ads packages bring theirs, but Apple also wants the app's own manifest for tracking (`NSPrivacyTracking`, tracking domains) and the required-reason APIs its own code uses (user defaults, file timestamps, disk space). I did not write it: the domain list and the APIs need a decision and Apple's validation. For P7-10a and the PM.
- Hand checks 1 to 14 in `engineer-hand-checks.md` (P7-08b, part 2) are all unrun. Unverified on a device: the prompt order and delay, the form over Home, DebugView, the symbolicated crash, Remote Config, the interstitial cap, the rewarded flow, the license list contents against `Package.resolved`.
- The US-state consent rule has no launch-argument route to test it.
- `Platform.isDebugBinary` gates the console output of events; Release prints nothing.
- Spec question from the P7 note ("Google's guidance on the order of ATT and the UMP form"): not read (Google's docs are not reachable here); the spec's order (UMP, Region sheet, ATT) is built, and swapping the ATT and form steps would only change `AskTrackingPermissionUseCase`.

## CI

Filled in at the end: see the report.
