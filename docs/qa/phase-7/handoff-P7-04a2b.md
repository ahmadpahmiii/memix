# Handoff: P7-04a2b, the 20 transitions and the text animations on the iOS compositor

Status: **written; type-checked on Linux (`:engine:video:compileIosMainKotlinMetadata`) and, once CI is green on this head, by CI's iOS link and kernel step; nothing has run on a Mac or iPhone.** Builds on P7-04a1a, a1b and a2a. Code: `engine/video/src/iosMain/.../` (`AvCompositionBuilder.placePartnerLayer`, `IosHeldFrames`, `BuiltComposition` (`PlacedPartner`), `compositor/`: `FrameRecipe`, `CompositorFraming`, `FrameRenderer`, `TransitionStage`, `TransitionKernels`, `CaptionStage`, `CaptionPainter`, `CoreTextCaptionLayout`) and `engine/video/kernels/transition_*.cikernel` (20 files). No commonMain or Android file changed.

## The brief's A/B track layout is not needed

The ticket brief expected the two clips to be overlapped on two tracks, shortening composition time. Android does not do that: `TransitionPlanner` keeps the main clips back to back, puts a window half in each, and builds the other picture of each cut as a **partner layer** beneath the main video (the incoming clip's footage before its trim, the outgoing clip's after it, or its edge frame held where there is none). The iOS build mirrors that layer, so composition time is unchanged and **audio, overlays, captions, effects and export length stay in sync by construction**; a project with no transitions has no partner track and reads no kernel (`plan.transitionLayer` is null). Decoder budget: the planner already takes one decoder off while windows exist, so main, partner and overlays together stay within the 4 of `IosDecoderBudget`; the partner track is read only inside windows (its pieces split the instructions).

## What is drawn

| What | How |
| --- | --- |
| Partner layer | One extra video track; each `PartnerClip` placed by `SourceRange` + `AvTrackWriter.append` at its composition time; a photo's piece is drawn from its file; a `PartnerHold` is a JPEG of the source frame (`IosHeldFrames`, `AVAssetImageGenerator`, upright, 1920 px at most, `transition-holds/`, pruned at a week). Unreadable: that side shows black, logged in `notRendered`. |
| The frame inside a window | `FrameRenderer.drawMainThroughTransition`: the window is the main clip's own `transitions` entry holding the frame time (first match, as Android's `windowAt`); main and partner are drawn with the normal clip chain (partner with its fixed framing, never the live one) and made opaque and frame-sized; `TransitionStage` runs the clip's kernel. It sits where Android's `TransitionEffect` does: after Fit or Fill, framing and looks, before overlays, stickers, captions, effects and the mark. |
| 20 transitions | `transition_<id>.cikernel`, one per id, every number a `@TOKEN@` from `TransitionMath`. 14 blended (`mix(A, B, m)` over two samplers), 6 hard swaps at progress 0.5 (dip black, dip white, blur through, flip, glitch cut, pixel swap) over the one picture that shows. Timing: `TransitionWindow.progressAt`, the cut, `TransitionMath.eased`, `glitchBurstAt` and `glitchSlices`; nothing recomputed. |
| Text animations | `CaptionStage`: `CaptionClip.animateInto` (shared `TextAnimationFrame`) every frame; offset share of the shorter canvas side, scale, turn, group alpha (255 steps), reveal crop (`CoreTextCaptionLayout.reveal`, Android's `clipToRevealed`). |

The 11 "looks" of P4-11 are presets that set the three animation slots and the caption style (`applyTextLook`, domain); they need no engine work beyond the animations.

## Approximate or different from Android

- **Blend in one pass.** Android blends two layers (`top * a + bottom * (1 - a)`, 8-bit); here one kernel makes `mix(outgoing', incoming', m)`, the same formula with one rounding.
- **Bilinear read** is Core Image's (clamped to the frame edge, with `inside()` making outside black) where Android's is the GL texture's.
- **No per-frame repaint of captions** (Android redraws its overlay every frame an animation moves): the picture is cached and only placed, faded and cropped. It is made for the animation's peak scale (Pop 1.15, Pulse 1 + 2 x 4%).
- **Box and reveal:** Android never clips the box, so a caption with a box and Typewriter or Erase is two cached pictures (box, and everything else), laid together before the single alpha.
- **Right-to-left reveal** mirrors Android's first-letter rule and is unverified on Android too; Core Text's caret offset gives the edge.
- **Clock:** the exact centre pixel has no angle (`atan(0, 0)`); it is nudged a thousandth of a pixel (one pixel on odd frame sizes only).
- **Glitch cut:** slices and burst come from the shared maths at the frame size, as Android's at its layer size.
- **Per-frame allocation (corrected):** a frame does allocate Core Image objects (the pictures of the pass, a `CIVector` for the state, the reveal's crop images, the fade's filter) and, in a window, none of the layout, painting or kernel making; nothing is repainted or re-laid-out per frame. The per-frame strings of a refused kernel are built once (`OnceLog.say` with a lambda).
- **Holds** live in the Caches directory (a week, at most 50 MB, oldest first), at their real size; the compositor reads them by absolute path (`IosAppFiles.existingFile` takes a path starting with `/`).
- **A missing neighbour:** `AvCompositionBuilder` strips the windows of a clip that plays black (missing file) from the played plan and the placed clips, as Android's `withGapsFor` does.
- **Blur through is the device-gated cost:** hand check 37 at 1080p on an A12 or A13 decides. If it misses 16 ms the fix is a separable horizontal-then-vertical pair (14 reads, same maths), not the quarter-size Gaussian. Skipping the 49 reads under half a pixel would need a per-variant kernel (a run-time branch is not allowed), so it is left as it is.
- **A hold unreadable** leaves black beneath that side of the cut, as Android's missing hold.

## Kernel rules

Input pictures first; no `if`, `?:`, `&&`, `||` on run-time values (weights from `step`, `mix`; `flip` uses `step` and `max`; the blur's 49 taps written out with spacing 0 under half a pixel); every divide guarded (`max(size, 1.0)`, `max(width, FLIP_MIN)`, `max(total, 0.0001)`, `max(cell, 1.0)`); numbers as plain decimals through `kernelNumber` (tokens); each kernel made once (`lazy`, a refusal is null and said once), pre-made in `CompositorAssets.prepare` from the plan's windows.

## Rule 5 references

All 20 transitions have Android references in `docs/qa/references/P4-08-transitions` and the text animations in `docs/qa/references/P4-11-text-animations` (`in`, `out`, `loop` contact sheets, one frame per animation). a2b adds no spec, so no new reference. **No transition lacks a reference.** The contact sheets show one frame per animation: the reveal with a box, the first and last frame of each animation and RTL have no Android picture (hand checks 39 to 41 compare against Android frames exported at the same times).

## Live

A change to a transition or a text animation changes the plan, so the composition is rebuilt, exactly as on Android (no live path exists there: no `LiveTransition`, and `CaptionOverlay` is built from the plan). The caption being typed or moved stays hidden through `LiveFrameState.hiddenCaption`. A paused preview redraws when the new composition is shown.

## Unverified on device (everything)

See the P7-04a2b section of `docs/qa/phase-7/engineer-hand-checks.md` (30 to 44). Most likely to bite: CIKL accepting `atan(y, x)`, `smoothstep`, `exp`, `floor` and a user function used by 49 taps (CI's kernel step proves they parse); `CIKernel` ROI with two samplers and a clamped infinite-extent input; `AVAssetImageGenerator` frames for held edges (the last frame); AVFoundation accepting an instruction that lists the partner track alongside the main one; frame time of blur through and twirl at 1080p on an A12 or A13 with a caption animation (under 16 ms is the bar, 49 reads is the suspect); `CTLineGetOffsetForStringIndex` offsets for reveal in Devanagari and RTL.
