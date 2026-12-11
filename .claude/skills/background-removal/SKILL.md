---
name: background-removal
description: Implement or change Memix background removal — the Segmenter interface, ML Kit Subject Segmentation for photos, MediaPipe person segmentation for video, Apple Vision on iOS, mask caching, the refine brush and "Save as sticker". Use for tickets P2-06, P2-07, P4-13, P7-07 or any cut-out bug.
---

# Background removal

Free in both editors, on-device only. Photos: any prominent subject. Video: **people only in v1**.

| Case | Android | iOS (P7) |
| --- | --- | --- |
| Photo | ML Kit Subject Segmentation (`play-services-mlkit-subject-segmentation`, beta, model via Google Play services) | `VNGenerateForegroundInstanceMaskRequest` (iOS 17+) |
| Video, people | MediaPipe Image Segmenter, VIDEO running mode, person model | `VNGeneratePersonSegmentationRequest` + one `VNSequenceRequestHandler` per clip |

Rules:
- Everything sits behind `Segmenter` in `:core:domain`; features never import ML Kit/MediaPipe/Vision.
- ML Kit is beta: check model availability first (`Segmenter.modelState`), show "Preparing…" while Play services downloads it (`prepareModel`, `CutoutProgress`). **No photo fallback in v1** (owner, 5 Nov 2026): if the model is unavailable the user sees "can't remove the background right now" with a retry; P4-13 reconsiders. Features use `RemoveBackgroundUseCase`, which returns a distinct `SegmentationFailure` per case.
- Photo input is decoded at 1024 px long side and the mask comes back at that size as a grayscale PNG file in the project's media folder (never rewritten in place). Pinned: ML Kit subject segmentation 16.0.0-beta1. Debug hook: `memix.segmentCheck` / `memix.segmentPasses` (MemixSegmentCheck log).
- Check current official docs (ML Kit subject segmentation for Android, MediaPipe image_segmenter, Apple Vision) before coding.
- Photo target: < 1.5 s for a 12 MP photo on the owner's phone, the median of 5 warm runs; report the first run (model download and load) apart.
- Video (P4-13a, built): MediaPipe `tasks-vision` 0.10.35 with the bundled selfie segmenter model (Apache-2.0, 250 KB, a Java resource of `:engine:segmentation`), VIDEO mode, one `PersonMaskModel` per clip, timestamps rising in ms. The mask is `confidenceMasks().last()` (the person; the model has one label). `Segmenter.cutOutVideo(request): Flow<VideoCutOutEvent>` cuts on a 30 fps grid in source time, resumes by the cache files that exist, and stops when the collection is cancelled; the cache format and names are shared code in `:core:domain` `cutout/` (`CutOutMaskCodec` run-length frames, `CutOutCacheLayout`), written by `:engine:segmentation` and read by `:engine:video`'s `CutOutEffect` (the first pass in the clip's chain, before turns and crop). Features use `VideoCutOutUseCase`, never the interface; the editor's `CutOutControl` starts every job from the project (the tap, a trim outward, a lost cache), so a job exists exactly when the project asks for one. Decode with a sequential `MediaCodec`, never a seek per frame. P4-13b (built): the refine is a signed distance field (`CutOutField`, pure Kotlin in `:core:domain`) made from the averaged masks of the 2r+1 frames around a frame (Steady edges) and sampled bilinearly by the shader at the output's size, so Edge softness (0.2% to 1.5% of the shorter side) and Edge size (0.2% a step) are the same at preview and export; brush strokes are `Stroke` vectors in `VideoCutOut.strokes` (thousandths of the file's picture's longer side from its centre, 2,000 points) drawn once into a bitmap by `CutOutStrokes`; the export alone adds the guided step (`CutOutMaskSource.guided`). The cache key is the file, model version and range only: settings and strokes never recompute a cut. The cache stays the 256-pixel answer. Release builds need `-keep class com.google.mediapipe.** { *; }` (in `androidApp/proguard-rules.pro`).
- Refine brush: erase/restore strokes saved as a mask-layer PNG at canvas resolution in the project; edge softness = feather radius.
- "Save as sticker" writes a trimmed transparent PNG/WebP into the local sticker list (never uploaded).
- UX per the spec and `design/screens/RemoveBackground.dc.html`: checkerboard, white brush ring, Erase/Restore, brush size and edge softness sliders, success status with duration, Apply as the one blue button.
- Analytics: `bg_remove` with editor, success, duration_ms.
