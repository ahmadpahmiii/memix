# Handoff: P7-04a2a, the 30 video effects on the iOS compositor

Status: **written; type-checked on Linux (`:engine:video:compileIosMainKotlinMetadata`) and by CI's iOS link and kernel step; nothing has run on a Mac or iPhone.** Builds on P7-04a1a and P7-04a1b. Code: `engine/video/src/iosMain/.../compositor/` (`EffectStage`, `EffectRunner`, `EffectKernels`, `EffectTables`, `GlitchEffects`, `BlurEffects`, `RetroEffects`) and `engine/video/kernels/effect_*.cikernel`.

## What is drawn

All 30 ids of `EffectCatalog`, over the whole composed frame after captions and stickers and before the mark (Android's `EffectsEffect`). There is no per-clip targeting on Android: an effect item always covers the whole frame (`EffectTargets.kt` on Android holds only GL render targets), so none was invented here. Spans come from the shared `effectSpansOf` (plan), strength from the shared `effectStrength`; at most 3 active, in lane order, each from the picture the one before made. Every number comes from the shared `EffectMath`, `GlitchMath`, `BlurMath`, `RetroMath`, `EffectNoise` (commonMain), so the time base (composition time in µs, tau = time into the item), the 1/30 s frame rounding, the seeds and the hash are Android's by construction. No commonMain code moved; Android is unchanged.

| Effects | How |
| --- | --- |
| zoom_punch, slow_push, shake, wobble, bounce | `CIImage` affine from `EffectMath.motionPose` (clamped edge, bilinear) |
| flash, light_pulse, negative, mono, duotone | `CIColorMatrix` from `EffectMath.colorTransform` |
| poster, spotlight, sun_leak | kernels `effect_poster`, `effect_spotlight`, `effect_sun_leak` |
| glow | kernel threshold copy at 1/4 size, `imageByApplyingGaussianBlurWithSigma(glowSigma)`, kernel screen-add (linear upscale) |
| deep_fry | kernel `effect_fry_colour` (photo editor recipe, grain table image) then the look's sharpen kernel |
| glitch, rgb_split, tear | kernel `effect_shift` (10 slice vectors; a glitch frame outside a burst is not run, it would copy the frame) |
| pixelate, static, film_grain | `effect_pixelate`, `effect_noise` (256x256 noise table image, wrapped with `mod`) |
| blur, tilt_blur, soft_focus | `effect_blur_down` (4x4 average at 1/4 size), Gaussian of `BlurMath.copySigma`, `effect_blur_mix` / `effect_tilt_mix` |
| radial_blur, smear | `effect_radial`, `effect_smear` (16 taps written out) |
| vhs, old_screen, fisheye, mirror | `effect_vhs`, `effect_old_screen`, `effect_fisheye`, `effect_mirror` |

Live: `LiveFrameState.effectSpans` is read per frame; `previewEffectIntensity` swaps the list; an edit of effect items alone no longer rebuilds the composition (the plan is compared with its effects removed, the new list goes into the live state). Exports have no live state and read `plan.effects`.

## Approximate or different from Android

- **Gaussian blur (glow, blur, tilt blur, soft focus):** Android runs two separable GL passes with weights `exp(-k^2/2s^2)` over 3 nominal sigma; here `CIImage.applyingGaussianBlur(sigma:)` with the same sigma on the same quarter-size copy. Same maths, Apple's implementation (may differ in the last 8-bit step). If a Mac compare shows a visible difference, replace with a generated tap kernel.
- **Motion:** CI bilinear affine, not a per-pixel shader; same pose numbers.
- **Glow threshold:** `luma > 0.6` is `1 - step(luma, 0.6)`, exact.
- Android's unrelated clamping at each pass is the 8-bit working format here (`kCIFormatRGBA8`), the same clamp.

## Kernel rules

Input picture is the first argument everywhere (`sampler image`); no `if`, `?:`, `&&`, `||` on run-time values (weights from `step`, `mix`); divides guarded with `max(..., 1.0)`; tokens only for numeric constants; each kernel made once (`lazy`), a refusal is null and the effect draws the picture untouched, said once; `CompositorAssets.prepare` makes the kernels of the plan's effects off the render queue. The kernel files are picked up by `GenerateKernelSourcesTask` and `ci/check-kernels.swift` by directory listing: no change to either.

## Rule 5 references

All 30 effects have Android references in `docs/qa/references/P4-06-effects` (glitch only at 800 ms, its burst). a2a adds no spec, so no new reference.

## Unverified on device (everything)

See the P7-04a2a section of `docs/qa/phase-7/engineer-hand-checks.md`. Most likely to bite: CIKL accepting `step`, `mod` and the helper function in `effect_fry_colour`; the `R8` bitmap images read back as 0..1 with no conversion; `CIKernel` ROI index semantics with two samplers; a ping-pong of three kernels in one frame at 1080p under 16 ms.

## Review fixes

- **M1** a paused preview redraws after an effect-only edit (`Prepared.Unchanged` compares the list and calls `redrawWhenPaused`, as Android's `showEffectEdit`).
- **S1** `live.effectSpans = plan.effects` is set before `swapItem`, so the new item's first frame never draws the old list.
- **S2** `CIColorClamp` after the colour matrix, so two stacked colour effects clamp between passes as Android's passes do.
- **S3** kernel numbers are plain decimals (`kernelNumber`, ten decimals) in the tap reads and the tokens; `ci/check-kernels.swift` has a control kernel with `0.00074`.
- Nits: `noised` lives on `EffectRunner` (no second `GlitchEffects`); VHS's band array is a field; a refused kernel is said once per name with no string built per frame; the noise table is made in `CompositorAssets.prepare` and Deep-fry's grain on the building thread (`EffectStage.prepare`, from `prepareCaptions`).

