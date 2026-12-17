---
name: ios-port
description: Phase 7 iOS work for Memix — AVFoundation VideoEngine (AVMutableComposition, custom Metal/Core Image compositor, AVAudioMix, AVAssetWriter, AVPlayerLayer via UIKitView), Vision segmentation, iOS photo encoders and iOS platform services (PHPicker, share sheet, AdMob+UMP+ATT, Firebase). Use only for iOS tickets P7-01…P7-10.
---

# iOS port

Android is the reference implementation: same declarative specs, same results, compared by eye against `docs/qa/references/`.

- Implement in `iosMain` with Kotlin/Native interop to Apple frameworks; keep Swift glue minimal and documented.
- Check Apple's current docs for every API (AVFoundation, Vision, Metal, PhotosUI) before coding.
- Video: build from the shared `CompositionPlan` (`:engine:video` commonMain, same as Android's Media3 builder) rather than re-reading the `Project`. `AVMutableComposition` for tracks, `AVMutableVideoComposition` with a custom compositor (Metal + Core Image) for effects and overlays, `AVAudioMix` for volume/fades, `AVAssetWriter` export as a background task with progress, `AVPlayerLayer` preview hosted in Compose via `UIKitView`.
- Video, as built in P7-03a (`engine/video/src/iosMain`): `AvCompositionBuilder` (plan to `AVMutableComposition`, off the main thread), `IosPreviewSession` (`AVPlayer`, observers removed on every swap and in `close()`, no lambda that captures the session in a block the player keeps), `VideoPreviewSurface` (`UIKitView` + `AVPlayerLayer`). The compositor of P7-04a1 plugs in through `VideoCompositionFactory` (replace `FitFillFraming`); photos are empty time in the composition until then; the audio mix and `AVAudioSession` are P7-06a; a call that waits for a later ticket logs once and does nothing. Media paths resolve through `IosAppFiles` (Application Support).
- Kotlin/Native bindings: `./gradlew :engine:video:compileIosMainKotlinMetadata` (or the module you changed) type-checks iosMain against the Apple bindings on Linux in seconds; run it before every push. The framework link itself still needs macOS or CI. Gotchas: AVFoundation members (AVPlayer, AVAssetTrack, `addMutableTrackWithMediaType`, `naturalSize`...) are category extensions and need explicit `platform.AVFoundation.*` imports; struct-valued properties (`CMTimeRange`, `CGSize`) are read-only, call `setX(...)`; `NSObjectProtocol` is in `platform.darwin`. Use positional arguments for Objective-C initializers and selectors (parameter names are easy to guess wrong), and struct-valued properties (`CMTime`, `CGRect`) through `useContents`.
- Segmentation: `VNGenerateForegroundInstanceMaskRequest` for photos (iOS 17+, the app's floor); `VNGeneratePersonSegmentationRequest` with one `VNSequenceRequestHandler` per clip for video.
- Services: PHPicker, share sheet + direct targets, AdMob + UMP + the ATT prompt, Firebase.
- Budgets as in `mobile-performance`; measure with Instruments.
- A Mac with Xcode is required; say clearly when something wasn't run on a simulator or device.
