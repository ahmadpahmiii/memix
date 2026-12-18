# Handoff: P7-04a1a, the iOS custom compositor frame

Status: **review fixes applied (see below)**; originally **in progress** (WIP snapshots on `claude/friendly-brown-km8lwu`). Written on Linux; compiled by `compileIosMainKotlinMetadata` and CI's iOS link only. Nothing here has run on a Mac or iPhone.

## What it is

A custom `AVVideoCompositing` (`MemixCompositor`) draws every frame of the iOS preview (`AVPlayerItem.videoComposition`) and export (`AVAssetReaderVideoCompositionOutput`), through Core Image on one shared `CIContext` (`compositor/CoreImageSupport.kt`). Code is in `engine/video/src/iosMain/.../compositor/`.

- `MemixCompositor` + `MemixInstruction`: the two ObjC protocol implementations. The compositor keeps no state (AVFoundation makes it with a bare `init`, which does not run Kotlin initializers); each request's instruction carries the `CompositorRecipe`.
- `CompositorFraming`: the factory behind the `VideoCompositionFactory` seam. Cuts the composition into `FrameSegment`s at every main piece and overlay clip boundary (a boundary is where a decoder starts or stops; `requiredSourceTrackIDs` lists only the tracks of that segment).
- `FrameRenderer`: the Core Image graph per frame. `FrameGeometry` + `Affine`: the maths (top-left pixel space, one flip to Core Image at the end).
- `PhotoCache` (bounded: 4 photos / 64 MB, render queue only), `StickerPictures` (open window like Android's), `LiveFrameState` (@Volatile live edits), `CompositorQueue` (one serial GCD queue, cancel by generation).

## Drawn

Main clips (file turn, crop/turn/flip, Fit/Fill, same-shape stretch), colour / blur / image background, framed clips (keyframes + live framing), photos on the main track and as overlays (EXIF turn, decoded once at drawn size), video and photo overlays (position, scale, rotation, opacity, z-order, keyframes), stickers (still and animated via ImageIO with a 3-frame cache), the watermark (export only, last). Trim frames, `hideOverlay`, `previewOpacity`, `previewClipFraming` are live.

## Still stubbed (log once, do nothing)

Captions, key, mask, cut-out, look: P7-04a1b. Effects, transitions: P7-04a2.

## Decisions (builder choices, logged in docs/pm/decision-log.md)

See the decision-log rows dated 18 Dec "P7-04a1a builder choices".

## Unverified on device

Everything. See `docs/qa/phase-7/engineer-hand-checks.md`, section "P7-04b".

## Review fixes (second pass)

Keyframe time base for framing (M1); cancel per compositor instance (M2); `cfKey` shared and used by the reverse copy maker (M3); black filler clip under photos and gaps (M4, `BlackFiller`); last instruction ends at the composition's `CMTime` (S1); `PhotoCache` rewritten (own-size cap, sRGB, per-frame use counter, prefetch, S2/S7); sticker null cache and own-size cap (S3); GC by bytes, closed renderer (S4); chase seek for paused redraws (S5); transparent photos over black (S6, owner question in the decision log); `hideOverlay(null)` while catching up (S8); export guard and mark off the main thread (S9); class object via `MemixCompositor().class()`, read-back log and request counter (S10); nits. New unverified points: the black filler clip's file written by `AVAssetWriter` (32 x 32 may be refused by the encoder: the fallback is the old empty time), `addObserverForName` for the memory warning, hand checks 0 and 7 in P7-04b.
