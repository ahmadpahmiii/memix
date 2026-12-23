# Handoff: P7-04a1b, masks, keying, looks, LUTs and captions on the iOS compositor

Status: **written, compiled on Linux (`:engine:video:compileIosMainKotlinMetadata`) and by CI's iOS link; nothing has run on a Mac or iPhone.** Builds on the P7-04a1a compositor (`docs/qa/phase-7/handoff-P7-04a1a.md`). Code is in `engine/video/src/iosMain/.../compositor/` plus `CaptionStandIn.ios.kt`.

## What is drawn

| Spec | Where | Twin of |
| --- | --- | --- |
| Green screen (key, strength, softness, spill) | `KeyStage`, `PictureKernels.chromaKey` | `ChromaKeyEffect` |
| Shape masks (rectangle, circle, linear, mirror; softness, invert, rotation) | `MaskStage`, `PictureKernels.mask` | `MaskEffect` |
| Filters and LUTs, Adjust (brightness, contrast, saturation, warmth) | `LookStage`, `LutLibrary`, `PictureKernels.lookColour`, `CIColorCube` | `LookColorEffect`, `LutTables` |
| Sharpen, vignette | `LookStage`, `PictureKernels.lookDetail` | `LookDetailEffect` |
| Captions: fonts, fill, outline, shadow, box, alignment, wrap, size rule, position, turn, scale, keyframes, emoji, Devanagari | `CoreTextCaptionLayout`, `CaptionPainter`, `CaptionStage`, `CaptionTypefaces` | `AndroidCaptionRenderer`, `CaptionOverlay` |
| Caption measure for the editors, the editor's stand-in | `CoreTextCaptionMeasurer`, `CaptionStandIn.ios.kt` | `AndroidCaptionRenderer.measure`, `CaptionStandIn.android.kt` |
| Live edits: `hideCaption`, `previewChromaKey`, `previewMask`, `previewLook`, `previewCutOut` | `LiveFrameState`, `IosPreviewSession` | `Media3PreviewSession` |
| Removed background (the ramp, steady averaging, distance field) | `CutOutStage`, `CutOutMaskSource` | `CutOutEffect`, `CutOutRefiner` |

Stage order and the layered rule are in TECHNICAL_DESIGN, "iOS compositor".

## Still stubbed or left out

- **Cut-out masks:** `NoCutOutMasks` is the default `CutOutMaskSource`: a clip with a removed background draws whole and the build logs it. P7-07a supplies a source that reads the cache folder (`CutOutCacheLayout`, `CutOutMaskCodec`) and binds it in `CompositorAssets`. Not ported: the guided step (export only), the Refine brush's strokes, `showOnlyClip` and the transparency pattern.
- **Caption animations (in, out, loop, Typewriter, Erase):** P7-04a2. The hook is `TODO(P7-04a2)` in `CaptionStage.drawCaption`.
- **Photo editor text on iOS (`SceneCaptions`):** still `NoSceneCaptions`, `TODO(P7-09)`. The layout and painter serve it.
- **Effects, transitions:** P7-04a2.

## Rule 5 references

All the specs a1b draws have an Android reference in `docs/qa/references/`: `P4-03-masks`, `P4-04-green-screen`, `P4-07-video-filters`, `P2-03-text`, `P2-11-text-shadow-box`, `P2-07-cutout`, `P4-13-cutout-video` (and `P4-13b-cutout-video`). None lacks one. a1b adds no spec, so no new reference.

## Decisions

See the decision-log row "P7-04a1b builder choices" (2026-12-18): Core Image Kernel Language kernels, the intensity folded into the colour cube, looks live for any clip, caption pictures cached and moved, CPU shadow blur, line height, Devanagari runs, the stand-in and measurer, the cut-out seam, `CompositorAssets`.

## Android

Unchanged: only `iosMain`, docs and the ios-port skill changed. `:androidApp:assembleDebug lint compileCommonMainKotlinMetadata checkTranslations` pass. No commonMain code was touched, so `bundleRelease` was not needed.

## Unverified on device (everything)

Hand checks 11 to 20 in `docs/qa/phase-7/engineer-hand-checks.md` (P7-04a1b section). The ones most likely to find something:

1. **Kernels (11).** Core Image Kernel Language is deprecated; if a kernel is refused, key, mask, look and sharpen draw without their effect and the log says so. The fix is Metal kernels built by Xcode.
2. **Kernel syntax.** `premultiply`/`unpremultiply`, `smoothstep`, `distance`, `if`/`else` and `sampler`/`samplerTransform` are used from memory of the language reference, which the Linux build can't check; a typo makes the kernel `null`, not a crash.
3. **`CIColorCube` input keys** (`inputCubeDimension`, `inputCubeData`) and that it keeps the input's alpha for a keyed clip.
4. **Caption line height and the first and last line's padding** against Android's `includePad`.
5. **Devanagari** shaping and line height with Teko Bold (hand check 16).
6. **`CaptionStandIn`:** Skia's `Image.makeRaster` bytes order (RGBA premultiplied, as Core Graphics wrote them) and the transform order.
7. **Time Profiler (19):** under 16 ms with a caption, a look and a key at 1080p.
8. **Cut-out field orientation** (a grey `CGImage`'s first row is the top): only P7-07a can show it.

## Review fixes (second pass)

- The colour kernels (key, look colour) are now applied with their input picture; every `applied` helper logs once when Core Image returns nothing.
- No kernel branches on an argument: the mask uses one-hot shape weights, the look's second pass is three kernels (sharpen, vignette, both), cached by size and variant with refusals kept.
- Kernel sources are files in `engine/video/kernels/*.cikernel`; `GenerateKernelSourcesTask` makes `KernelSources` for iosMain; CI's `ios` job runs `swift ci/check-kernels.swift engine/video/kernels` before the link (stage 1 only, no render compare).
- Also: LUT loads locked and `isLoaded`; 4 cubes by filter and intensity in one array; the colour kernel is skipped for a filter-only look and the cube at 0%; first captions made at build time off the render queue (cache behind a lock); look-ahead only when a caption was newly made; repaint hysteresis; `includePad` from the font's bounding box; `hideCaption(null)` waits while catching up; kernels touched in `CompositorAssets.prepare`; hidden ids compared by identity; the stand-in awaits the fonts; fonts aren't retried after a full failure; whole-pixel placement when unturned.
- Sharpen still blurs unpremultiplied colour, as Android's shader does (blurring premultiplied colour would not match at soft edges).

## Note for P7-07a

`CutOutMaskSource.maskAt` is called on the render queue for up to 2 x steady radius + 1 frames each frame: it must be a memory lookup (decode ahead, keep the last 12 masks as Android's reader does), with a prefetch hook for the frames around the playhead and a release hook when the composition closes. `CutOutStage.fieldOf` allocates its arrays per new frame: reuse the buffers (as Android's `CutOutRefiner`) when the source exists.
