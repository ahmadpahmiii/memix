# Owner checklist: Firebase, ads and the tracking prompt on iOS (P7-08a2, then P7-08b)

For the owner, on the Mac. Everything here is a one-time setup. Nothing in this list goes into the repo: the files named below are gitignored, and `docs/CREDENTIALS.md` says where each lives. Order matters a little: do 1 and 2 first, the rest in any order. Each step says how to tell it worked.

Needs Xcode 26.2 or newer (Firebase 13 requires it). The project file already names the packages and their exact versions, so there is nothing to "add" in Xcode; step 1 only makes Xcode download them.

## 1. Let Xcode fetch the Swift packages

The packages are already in `iosApp/iosApp.xcodeproj` (Firebase Apple SDK 13.3.0 with FirebaseCore, FirebaseAnalyticsCore, FirebaseCrashlytics and FirebaseRemoteConfig; Google Mobile Ads 13.13.0; Google User Messaging Platform 3.1.0).

1. Open `iosApp/iosApp.xcodeproj` in Xcode.
2. File -> Packages -> Resolve Package Versions. The first time it downloads several hundred MB (Google's binaries); wait for "Resolving" to leave the toolbar.
3. Xcode writes `iosApp/iosApp.xcodeproj/project.xcworkspace/xcshareddata/swiftpm/Package.resolved`. **Commit that file** (it holds versions and hashes, no secrets): it pins the libraries the three packages bring (GoogleUtilities, GoogleDataTransport, Promises, nanopb, GoogleAppMeasurement).
4. **Committing `Package.resolved` turns on pinning in CI:** when the file exists, the CI iOS build uses `-onlyUsePackageVersionsFromResolvedFile` and keys its package cache on it, so an upgrade is then a deliberate commit of the file.
5. Compare `Package.resolved` with `iosApp/license-config/swift-packages.json`: every package the app links must be listed there with its version and license text. If a version differs (GoogleUtilities 8.1.5 against 8.1.6, for example), change the version in the file. If a package is new, tell me; the Credits list must name it.

Worked when: the iosApp scheme builds for an iPhone Simulator with no "Missing package product" error.

## 2. Firebase: `GoogleService-Info.plist`

1. Firebase console -> your Memix project -> Project settings -> Your apps -> Add app -> iOS. Bundle ID: `app.memix` (the same as the Xcode target). Skip the SDK steps; the project already has the SDK.
2. Download `GoogleService-Info.plist` and put it at `iosApp/iosApp/GoogleService-Info.plist`. The folder is part of the Xcode target, so Xcode picks it up by itself. It is gitignored (`git status` must not show it).
3. Same console: Analytics -> make sure the iOS data stream exists (it is created with the app). Remote Config is shared with Android: the keys `media_base_url`, `privacy_policy_url`, `interstitial_enabled` and `interstitial_every_n_exports` you already set for Android apply to iOS.
4. For DebugView on a test phone, add the launch argument `-FIRAnalyticsDebugEnabled` to the scheme (Product -> Scheme -> Edit Scheme -> Run -> Arguments). Remove it for Release.

Without this file the app still runs: Firebase is simply not started and Analytics, Crashlytics and Remote Config stay off (CI builds this way).

CI never needs the file. If CI should ever build a signed app, put the base64 of the plist in the GitHub secret `GOOGLE_SERVICE_INFO_PLIST` and write it back before the build (`docs/CREDENTIALS.md`).

## 3. AdMob: the app id, the ad units and `Config.local.xcconfig`

1. AdMob console -> Apps -> Add app -> iOS. Bundle ID `app.memix`. Create two ad units: **Rewarded** (the watermark) and **Interstitial** (after exports). Never banners.
2. Copy `iosApp/Config.local.xcconfig.example` to `iosApp/Config.local.xcconfig` (gitignored) and fill in:
   - `MEMIX_ADMOB_APP_ID` (looks like `ca-app-pub-1234567890123456~1234567890`)
   - `MEMIX_ADMOB_REWARDED_ID` and `MEMIX_ADMOB_INTERSTITIAL_ID` (`ca-app-pub-...../...`)
   - `MEMIX_SUPABASE_URL` and `MEMIX_SUPABASE_PUBLISHABLE_KEY`: the same two values as `memix.supabase.url` and `memix.supabase.publishableKey` in `local.properties`. Publishable key only. In an xcconfig `//` starts a comment, so write the URL as `https:/$()/<project-ref>.supabase.co`.
   - `MEMIX_MEDIA_BASE_URL` and `MEMIX_PRIVACY_POLICY_URL`: optional fallbacks until Remote Config has them (as `local.properties` does for Android).
3. The values reach the app through `Info.plist` (`GADApplicationIdentifier`, `MemixAdMobRewardedId`, ...). You never type them into Xcode.
4. **Debug builds always use Google's public test ads**, whatever the file says, so a development phone never touches the real units. **Release builds refuse to build** with an empty or Google test id ("Check ad config" phase). To build a Release that is never uploaded without real ids, add `MEMIX_ADS_CONFIG=none` to the build command.
5. SKAdNetwork: `Info.plist` carries Google's own id (`cstr6suwn9.skadnetwork`). Google publishes a longer list of buyer ids for AdMob; paste the current list into `SKAdNetworkItems` before the first TestFlight build for full ad revenue (Google's "Configure SKAdNetwork" page for the Google Mobile Ads SDK). Missing ids cost revenue, never a crash.
6. In AdMob, after the app has an App Store listing, link it (App settings -> App store details). Add your iPhone as a test device (Settings -> Test devices) before you tap a Release ad.

Worked when: a Debug build shows a labelled "Test Ad" in an interstitial and in the rewarded flow (hand checks 10 and 11).

## 4. Crashlytics: dSYM upload

1. The project has a "Upload Crashlytics symbols" build phase (last in the target). It runs only when `iosApp/iosApp/GoogleService-Info.plist` exists, and uploads the dSYM of a Release build or an archive.
2. Product -> Archive on your Mac, or a Release build: look in the build log for "Crashlytics" lines and no error. In the Firebase console -> Crashlytics -> dSYMs the new build shows as "uploaded".
3. Builds you upload to TestFlight or the App Store are processed by Apple, which can make new dSYMs. If a crash shows hex addresses, download the dSYMs from App Store Connect (Xcode -> Window -> Organizer -> the archive -> Download Debug Symbols) and run the SDK's tool on them:
   `~/Library/Developer/Xcode/DerivedData/<project>/SourcePackages/checkouts/firebase-ios-sdk/Crashlytics/upload-symbols -gsp iosApp/iosApp/GoogleService-Info.plist -p ios <folder with the .dSYM files>`
4. Kotlin frames show Kotlin function names in the stack; the Swift and system frames symbolicate from the dSYM.
5. Check with hand check 8 in `docs/qa/phase-7/engineer-hand-checks.md` (P7-08b, part 2).

## 5. Apple: tracking and privacy

- The tracking prompt text already exists in five languages (`NSUserTrackingUsageDescription` in each `InfoPlist.strings`). It is asked once, after the Region sheet; there is no pre-prompt.
- App Store Connect -> App Privacy ("nutrition label"). Answers consistent with `docs/pm/data-inventory.md` (the Android Data safety answers), to be confirmed by the PM's P7-10a drafts before you submit:
  - **Does the app track you:** Yes. Tracking uses the advertising identifier through Google Mobile Ads, only after the person allows it in the system prompt.
  - **Data used to track you:** Identifiers -> Device ID (advertising identifier), purpose Third-party advertising.
  - **Data collected, not linked to the person** (no accounts, nothing ties it to a name or email), purposes Analytics, App functionality and Third-party advertising as listed:
    - Usage data -> Product interaction (Firebase Analytics events; ad interaction data from AdMob; analytics follow the consent choice).
    - Usage data -> Advertising data (AdMob).
    - Diagnostics -> Crash data and Performance data (Crashlytics, always on).
    - Identifiers -> Device ID, used for tracking, purposes Third-party advertising, Analytics and App functionality (the advertising identifier after the prompt; Firebase installation and app instance ids; the vendor identifier IDFV that Firebase Analytics collects by default).
    - Search history (the sound search text sent to the catalog), purpose App functionality.
    - Location -> Coarse location (Google derives it from the network address; the chosen region goes to the catalog) — answer as in the Android form.
    - User content -> Other user content (the optional note on a sound report).
  - **Not collected:** photos, videos, audio, contacts, name, email, precise location, purchases. Memix never uploads the person's media.
- Privacy policy URL: the same page as Android.
- Release builds also stop when `MEMIX_SUPABASE_PUBLISHABLE_KEY` is a secret or JWT key, or an AdMob id is Google's or the example placeholder.
- The app's own `iosApp/iosApp/PrivacyInfo.xcprivacy` exists (tracking true, the four required-reason APIs the app code uses, the collected data types above, none linked); the SDKs ship their own. **Before submission, check Google's current guidance on `NSPrivacyTrackingDomains`.** It is empty on purpose: listing Google's ad domains would block ad requests, including the non-personalised ones people who decline the prompt still get. Keep the manifest and the label answers in step.

## 6. Quick end-to-end

Run the hand checks `docs/qa/phase-7/engineer-hand-checks.md` -> "P7-08b, part 2" on your iPhone: first-run order (consent, Region sheet, tracking prompt), decline, the About "Ad tracking" row, analytics with consent off, a Crashlytics test crash, a Remote Config change, the interstitial rule and the rewarded ad.
