# P7-06a handoff: iOS audio (written early, updated as the work goes)

Branch `claude/friendly-brown-km8lwu`. Builder: principal mobile engineer. Nothing here ran on a Mac, simulator or iPhone: the iOS code type-checks on Linux
(`./gradlew :engine:video:compileIosMainKotlinMetadata`, `:platform:services:compileIosMainKotlinMetadata`) and CI's iOS framework link is the first real compile.

## Done

- [x] **Session owner** `IosAudioSession` (`:engine:video` iosMain): leases (`AMBIENT`, `PLAYBACK`, `RECORD`), category derived from the leases held, deactivation with
      `notifyOthersOnDeactivation` off the main thread, route kind, output latency, output volume. Moved onto it: `IosSoundPlayer`, `IosResultPlayer`,
      `IosTemplatePreviewPlayer`, `IosPreviewSession` (lease for the life of the session), and `IosMediaVolume` (moved from `:platform:services` to `:engine:video`,
      bound in `videoEngineModule`, so one module owns the session).
- [x] **Microphone permission** `MicrophoneAccess.ios.kt`: `AVAudioApplication.sharedInstance.recordPermission` and `requestRecordPermissionWithCompletionHandler`, Settings through `openAppSettings()`.
- [x] **Mix and effects**: commonMain `ItemAudioChain` (the same order as Android's `AudioChain`) over the shared kernels; iOS `LaneTapState` + `AudioTaps` (an `MTAudioProcessingTap` per audio track, `PostEffects`); `AvCompositionBuilder` builds the `AVAudioMix`; preview sets it on the player item, the export on its `AVAssetReaderAudioMixOutput`.
- [ ] Voice recorder, M4A import, waveform reader, docs, hand checks (see the status block at the bottom).

## Decisions (builder choices, also in `docs/pm/decision-log.md`)

See the decision-log rows dated 18 Dec "P7-06a builder choices". Short list:
1. One session owner with leases in `:engine:video`; `IosMediaVolume` moves there. Taking a lease sets the category only; the player activates the session when it plays.
2. Gain (volume, keyframed volume, fades, join dips) is applied inside the tap, not as `AVAudioMix` volume ramps: sample-exact parity with Android, volumes up to 200%, live sliders with no mix rebuild. The `AVAudioMix` carries the taps and the Spectral time-pitch algorithm.
3. The Android processors are not refactored: the DSP kernels were already in commonMain (P3-09b) and the Android processors are thin wrappers. So no Android regression check applies, and no R8 bundle was needed for audio.
4. Pitch (user semitones and the chipmunk and giant voices) has no AVFoundation API, so a pure-Kotlin delay-line `PitchShifter` (commonMain) runs in the tap. It sounds different from Sonic (Android) and is about 20 ms late; judged by ear in P7-06b.
5. Echo tail: filler samples (real audio from the file's start) are placed after the sound and the tap silences them; an empty time range would give the tap no frames.
6. 0% items stay in the preview composition (live gain raises them); export plans still drop them.

## Risks (what a device must confirm)

- The tap's `timeRangeOut` is read as composition time (a composition track's time). Apple's page only says "asset time range". If it is source-file time the fades, keyframed volume and echo tails land at the wrong time after a seek: check P7-06b 2 and 3.
- The tap delivers frames with no heap allocation by design, but a Kotlin/Native callback on a foreign thread can still be paused by a GC another thread starts: Instruments check P7-06b 11.
- Pitch and the limiter delay the sound (about 20 ms and 5 ms); the last 5 ms of a sound with a limiter are dropped (a callback can't return more frames than it gets).
