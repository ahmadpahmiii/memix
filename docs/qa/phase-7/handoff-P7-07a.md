# Handoff: P7-07a, background removal on iOS with Apple Vision

Status: **written; type-checked on Linux** (`:engine:segmentation`, `:engine:video`, `:engine:photo` and `:composeApp` `compileIosMainKotlinMetadata`) **and, once CI is green on this head, by CI's iOS link and kernel step; nothing has run on a Mac or iPhone.** Android: `:androidApp:assembleDebug`, `lint`, `compileCommonMainKotlinMetadata`, `checkTranslations` and the R8 `bundleRelease` pass (the shared `MaskTrackWriter` moved to `commonMain`). Provisional accept only when CI's iOS framework link is green on this branch. Hand checks: `docs/qa/phase-7/engineer-hand-checks.md` -> P7-07b. Design: `docs/TECHNICAL_DESIGN.md` -> Photo rendering and background removal (iOS background removal), iOS compositor (Cut-out seam). No new strings, no new tokens, no spec (the UI is shared Compose); nothing for the designer.

## What is built

| Piece | Where | Android twin |
| --- | --- | --- |
| Photo cut-out | `VisionPhotoSegmenter` (ImageIO decode at 1024 px, `VNGenerateForegroundInstanceMaskRequest`, all instances, grayscale PNG) | `MlKitSegmenter`, `MaskImages` |
| Segmenter | `IosSegmenter` (always `Ready`, nothing to download); `SegmentationEngineModule.ios.kt` | `SegmentationEngineModule.android.kt` |
| Video people cut | `IosPersonVideoCutter` (events, heat, cancel, resume, storage check, cache trim), `IosPersonMaskModel` (`VNGeneratePersonSegmentationRequest` on one `VNSequenceRequestHandler`), `IosVideoFrameReader` (AVAssetReader, 256 px upright BGRA, 30 fps grid) | `PersonVideoCutter`, `PersonMaskModel`, `VideoFrameDecoder` |
| Cut and cache | `MaskTrackWriter` + `MaskFrameStore` now in `commonMain`; `IosCutOutFiles` (atomic writes, coverage, person share from the header, trim) | `MaskTrackWriter`, `CutOutCacheFiles` |
| Compositor seam | `CutOutMaskSource` (`maskAt` memory only, `ensure`, `release`), `IosCutOutMasks` (64 masks, LRU, memory warning, read-ahead on a serial queue), `FrameRenderer.cutOutNeeds`, `MemixCompositor` (reads ahead before the frame is queued), `CompositorRecipe.close` releases | `CutOutMaskReader`, `CutOutMaskSource` |
| Buffers reused | `CutOutStage` -> one `ClipField` per clip (arrays made once) | `CutOutRefiner` |
| Refine brush strokes | `CutOutStrokePicture` (Core Graphics, Android's order and units), kernel `cut_out_strokes` | `CutOutStrokes`, `CutOutEffect` |
| Guided step (export) | kernel `cut_out_guided` (the Android shader's numbers, tokens from `CutOutVideoCatalog`); used when `live == null` | `CutOutEffect` `uGuided` |
| `showOnlyClip` | `IosPreviewSession`: a rebuild of the plan through the shared `withOnlyClip` | `Media3PreviewSession` |
| Transparency pattern | `CheckerboardPicture` (Core Graphics), `PlanBackground.Checkerboard` | `CheckerboardPicture` |
| Save as sticker / cut-out picture | `IosImageToolRenderer` (`bitmapOf`, `encodePng` on Skia; PNG keeps its alpha) | `AndroidImageToolRenderer` |
| Guided cut-out step | the guided kernel above; the photo refine brush is shared Compose and needed no iOS code | |

## How the seam keeps the render queue free

`MemixCompositor.startVideoCompositionRequest` runs on AVFoundation's thread. For a segment with a cut-out clip it asks `cutOutNeeds` (frame index and Steady radius, the stage's own maths), then `ensure(needs, ready)`: all masks in memory means `ready` runs at once; otherwise the files are read on the source's own serial queue and `ready` queues the frame on the render queue afterwards. The render queue only does `maskAt` lookups, so it never waits for disk or Vision; a paused redraw, a seek, playback and the export all get their masks. `ensure` also reads 8 frames ahead in the clip's playing direction.

## Approximate or different from Android

- **Different models.** Vision's person and foreground masks differ from MediaPipe's selfie model and ML Kit's: the edge and the thin parts (hair, a hand) will not be identical. Parity is judged by eye (P7-07b), not by pixels.
- **Mask size on iOS** is the frame's own proportions at up to 256 px on the long side (Android's is the model's 256 x 256 square stretched over the picture). The cache format and index are shared; the reader scales either to the picture.
- **Reading ahead costs one latency on a cold frame.** A frame whose masks are not in memory waits for one small read (a few ms) before it is queued, instead of Android's read on the GL thread.
- **Vision can't be interrupted** in the middle of one photo or one frame: a cancel lands between them (a frame is tens of ms).
- **A photo's SLOW limit** (`SLOW_AFTER_MILLIS`) is not enforced: Vision can't be abandoned mid-call, and a photo takes about a second. Noted, not built.
- **`IosImageToolRenderer.isSupported` is false** and `process` returns null: only the cut-out's picture and the sticker's PNG work. The color tools are P7-09's. The photo cut-out screen also needs P7-09a's photo decoder (`IosSceneImageSource` returns null today), so the photo flow can't be driven end to end until then.
- **No performance numbers.** None of this has run on a device.

## Decisions (owner rule: take the recommendation, list it; the PM logs from here)

1. **Photo mask size:** the decode size (1024 px long side, never scaled up; ImageIO scales small pictures up, so the limit is capped by the file's own side), as Android, not the original size.
2. **Instances:** all of them together (`allInstances`), the way ML Kit's foreground confidence mask joins subjects.
3. **Person quality Balanced** (512 x 288 masks averaged down to 256): Fast is blocky at the edge, Accurate is 1920 wide and costs far more per frame.
4. **Heat:** `thermalState` Serious pauses (CoolingDown), Critical fails (THERMAL); the app in the background pauses the cut (Vision has no GPU there) instead of failing every frame.
5. **The cut thread:** `newSingleThreadContext("memix.cutout")`, as Android's limited IO thread: `Dispatchers.IO` is not public in Kotlin/Native, and the shared Default pool would lose a thread for minutes.
6. **`GC.schedule()` once per second of footage:** Kotlin can't release Vision's and AVFoundation's Objective-C objects by hand; CF objects (sample buffers, pixel buffers, CGImages) are released explicitly on every path, each frame inside an autorelease pool.
7. **`MaskTrackWriter` moved to `commonMain`** (with a `MaskFrameStore` interface) instead of being copied, so both platforms keep the same cut; Android's `CutOutCacheFiles` implements the interface, nothing else changed there.
8. **Frame numbering** from the range's first grid slot by rounding each sample's time on the exact 1/30 s grid (not truncating: 33333 us would land in the previous slot).
9. **Guided step in a separate kernel, used only in the export**, so the preview's per-frame cost stays at the ramp (and the strokes) as on Android.
10. **`IosImageToolRenderer` replaces `UnsupportedImageToolRenderer` on iOS** for the two calls Save as sticker needs; `isSupported` stays false (P7-09 replaces the class).
11. **A missing mask is remembered for 200 ms** so the frame loop doesn't stat a file 30 times a second while a cut is running.
12. **No fallback below iOS 17** (PM brief); no new strings.

## Not verified (needs the Mac and iPhone: P7-07b)

Everything runtime: Vision availability and quality on a phone, the shape of the masks (size, orientation of the grayscale `CGImage` of the field, `CutOutField` input), the Core Image kernels (CI's iOS job compiles the two new `.cikernel` files by Core Image itself), the strokes' orientation and the guided step's direction (the y-up gradient was derived by hand from the Android shader), memory over 10 s and 60 s clips, mask lag, the numbers (first mask, frames per second), preview-versus-export parity, the checkerboard and `showOnlyClip` pictures, and the photo flow (blocked on P7-09a's decoder).

## Review fixes

- **Must-fix: cut before the file's turn.** `FrameRenderer.shapedWithCut` (main clips and overlays) now stands the picture upright, cuts it (the stage, strokes and guided step see the upright picture at the standing size), then applies crop, turns and mirrors. A clip with no cut keeps the single combined transform. A portrait phone clip with a 90 degree transform no longer gets a rotated, stretched cut. Hand check 24.
- `IosCutOutMasks` is no longer released when a `CompositorRecipe` closes (an edit's swap dropped the masks of the clip still playing); it stays bounded at 64 and clears on a memory warning.
- `ensure`'s slow path finishes the frame request in a `finally`, exactly once.
- `AppForeground` is touched in `IosSegmenter`'s init, so a cut begun in the background pauses.
- `IosCutOutFiles.personShare`: an autorelease pool per frame around the mapped `NSData`.
- Nits: the wording of the frame numbering, the 9-frame look-ahead comment, "stateful" removed from the model KDoc, the Caches path rule cross-referenced in `IosCutOutMasks` and `IosSegmentationPaths`; hand checks 25 (the 200 ms memory, parity with Android) and 26 (sticker alpha edges).

Decision 13 (review): the cut goes between the file's turn and the clip's shape, not on the file's sideways picture.
