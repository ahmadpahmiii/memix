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
- [x] **Voice recorder** `IosVoiceRecorder` (`AVAudioEngine` input node into an AAC `.m4a` through `AVAssetWriter`, first sample stamped on `MonotonicClock`; `IosPreviewSession.sampleClock()` reads the same clock with the output latency taken off).
- [x] **M4A import** `IosSoundImporter` (`AVAssetExportSession`, Apple M4A preset). **Waveform** `IosPeaksReader` (`AVAssetReader` into the shared `PeakAccumulator`, cached like Android).
- [x] **Docs**: TECHNICAL_DESIGN -> iOS audio (and the three older mentions), decision log, ios-port skill, hand checks P7-06b (12 checks).
- [ ] CI's iOS framework link on the head commit (see the report; the last line of this file has the run).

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

## Stubs replaced (`TODO(P7-06a)` is gone from the repo)

| Stub | Now |
| --- | --- |
| `MicrophoneAccess.ios.kt` | `AVAudioApplication` permission and Settings |
| `IosPreviewSession` `previewVolume`, `previewFades`, `previewBass` | write `LiveAudio` of the item's tap |
| `IosPreviewSession.sampleClock` | player time minus output latency, with `MonotonicClock` |
| `VideoEngineModule.ios.kt` voice recorder, M4A import, waveform, AudioEffects note | `IosVoiceRecorder`, `IosSoundImporter`, `IosPeaksReader`, the tap chain |
| `IosExporter` audio output | same `AVAudioMix` and Spectral time-pitch |
| `AvCompositionBuilder` "not rendered" note and the 0% filter | removed; the mix is built and 0% items stay in the preview |
| `IosSoundPlayer`, `IosMediaVolume`, `IosResultPlayer`, `IosTemplatePreviewPlayer` session calls | leases of `IosAudioSession` |

## Not done, or only partly

- Pitch quality (a Kotlin shifter, not Sonic) and the 5 to 20 ms delay of pitch and the limiter: judged by ear in P7-06b.
- The Android processors were not touched (see decision 3), so there is no Android regression hand check to add.
- `primingUs` is 0 on the assumption that `AVAssetWriter`'s m4a edit list is honored on read; the clap test in P7-06b 5f proves it.
- `IosMediaVolume` reads `outputVolume` without activating the session; P7-06b 10 says what to do if it reads 0.

## Review fixes (second pass)

Done: M1 cancel-safe `open` (take kept outside the blocks, discarded in `NonCancellable`); M2 `TakeSink` lock and `closed` flag, counters read after `close()`; M3 `activateForPlayback()` before each play and the generation counter on deactivation; M4 `compositionFrame` seam, span bound, debug (reported, expected) log, `LaneItem.pieces`; M5 range check, `LiveAudio.setBass` on the main thread (the chain keeps the committed shelf too), callback path re-read (no `in` ranges, lambdas, boxing or collections: `flagsOut` and the live values are read with `if`); S1 `PlaybackHold` (3 s) in the preview and result player; S2 interruption and reset events from the owner; S3 25 ms flush tail and the P7-06c note; S4 seek by flag or over 1 s; S5 one `hasContent()`; S6 debug tap timing; S7 `finally { cancelReading() }`; S8, S9 and the gate in the hand checks; S10 sync comments on the Android side (comments only); nits (unused imports, overlap check before the copy, setCategory note, config-change check 13).

Still open for a device: everything in the risks list above, plus whether a take survives `AVAudioEngineConfigurationChange` at its start (check 13).
