# Smooth editing in Memix

**Product requirements and execution plan · 1 January 2027**

**Approved direction.** Keep Memix meme-first and use Compose first on both platforms. Choose the smallest implementation that makes editing feel immediate. A feature can use Swift or another language when evidence justifies the cost. [Owner decision](../decision-log.md) · [Product requirements](../../PRD.md) · [Build tickets](../../TICKETS.md)

**Start with P6-02b.** Reuse the current measurements and fill gaps for the affected journey. Repair existing behavior before the closed test. The experiments below have no launch date or release entitlement. New features and tools wait until the closed test has run. Keep the [release plan](../../runbooks/first-release.md) and [tool visibility](../../runbooks/tool-visibility.md) intact.

## What creators should experience

An Indonesian creator has a short clip and wants a sound to hit the instant someone slips. They should be able to finish and save the meme in under a minute. They should never have to choose a rendering engine or wait for a whole video to be converted before starting.

1. **Open and edit.** Start with a local clip or reopen a draft. Show a usable picture and timeline promptly. Keep photo and video editors separate. A photo caption, crop and save must remain responsive after a video session.
2. **Find the moment.** Drag forward, reverse direction and stop on the impact. During fast movement a nearby frame is acceptable. On release show the requested frame. A late result must never overwrite the latest position. Split, trim, text and sounds use the project time even while a picture is catching up.
3. **Add the joke.** Reach a licensed regional meme sound in at most two taps from the timeline and place it at the playhead. Add text and try an effect. Opening or changing the effects category must leave playback controls responsive.
4. **Save and return.** Check the hit, export, reopen and move the caption. Preserve timing, framing, layer order, color and audio. A low-quality preview or evicted cache must never lower export quality or invalidate a draft.

## How we will judge a change

Use the [existing quality targets](../../PRD.md#platform-performance-and-quality), P1-04 through P1-08 and the [Android measurement procedure](../../qa/phase-6/engineer-hand-checks.md). These are targets. There is no measured speedup in this plan.

| Creator action | Measure | Target or decision rule |
| --- | --- | --- |
| Open the app and editor | Cold start to Home, then editor tap to first usable picture and timeline. Also record import to first interaction. | Home under 1.5 s and editor under 1 s. Report any preparation outside the editor timer. |
| Scroll and scrub | UI frame timing separately from input to displayed video frame. Also time finger release to the exact picture. | Timeline 60 fps, Android janky frames under 5%, scrub updates under 100 ms. Flag slow settling separately. |
| Trim, split or move an item | Intent to first correct edited picture, including player replacement | Under 100 ms. Include slow samples even if the median passes. |
| Play a composition | Presented video frames, dropped frames and longest visible hold over 20 s | 1080p with six tracks at least 30 fps, 60 where supported. Report actual render resolution and active tracks. A reduced preview cannot certify 1080p. |
| Export and replay | Time a 60 s 1080p30 project through completion. Compare the frame and sound at marked cuts. | At most 60 s. Sound within one frame in preview and export. Preserve requested output and intended watermark behavior. |
| Leave and return | Five open/edit/close cycles, retained memory, temporary bytes and released players | No leaks, persistent growth or lost drafts. Keep download under 50 MB. Record heat and battery changes. |

The end-to-end check is time to a **saved, correctly timed meme**. Reuse P6-11 and [UX-06](../../ux/UX_BACKLOG.md) for evidence about task time, wrong taps and finding tools. Keep technical measurements separate from creator research. Do not infer a usability win from frame rate alone.

## Work within existing tickets

The rows below are work steps. They preserve the order and acceptance criteria in the build tickets. Engineering changes depend on a measured problem. PM records the disposition and QA records evidence for the affected path.

| Step and owner | Needs | Work and exit condition | Size |
| --- | --- | --- | --- |
| 1. Android baseline · mobile + QA, P6-02b | P6-02a, relevant device results | Compare available traces with the table above. Fill only missing measurements. Name the first missed target and its cost in the trace, or record that no change is needed. | S |
| 2. Effects grid · mobile, P6-02b | Step 1 shows competition from thumbnail work | Prioritize visible tiles, cancel obsolete jobs and bound look-ahead. Rapidly switch tabs, scroll away, close and reopen on another clip. No stale tile or blocked tap. Show the change in first visible row time, CPU work and scroll timing. | M |
| 3. Seek and playback · Android, P6-02b and P6-20 | Step 1 isolates seek or player cost | Compare ordinary clips and existing layered drafts. Trace seeks, player replacements and first presentation. Change one workaround at a time. Keep the smallest fix that meets timing without a freeze, late picture or sound drift. | M |
| 4. Preview resolution · mobile, P6-02b | GPU time still limits the affected path | Compare normal rendering with a lower-cost interactive render. Restore detail when paused. Reject oscillation, a player rebuild on every move, altered export or wrong geometry. Record resolution alongside timing. | M |
| 5. iPhone parity · iOS + QA, P7-02b through P7-06b as applicable | Corresponding phase 7 prerequisites and an iPhone build | Measure the same journey in Compose with the existing native player. Identify the time spent on UI, decoding and composition. Record the smallest justified implementation and compare reference frames, sound and leaks. | M |

**First engineering handoff.** On the current main revision, inspect the P6-02b evidence for the timeline and first effects row. If a comparable trace exists, use it. Otherwise capture the missing interval on a benchmark build. If the timeline is smooth but the picture lags, investigate the preview path first. If both stutter, inspect the main thread and thumbnail work. If neither misses, keep the current path. Record unmeasured cases as unknown.

### Where to look in the code

- [EffectTiles](../../../feature/video-editor/src/commonMain/kotlin/app/memix/feature/videoeditor/effects/EffectTiles.kt) makes thumbnails from a frame of the user's clip off the main thread. It orders the open tab first, then traverses all built effects. An active job for the same picture can outlive a tab switch. Preserve the user's picture, working tap targets and cancellation on close.
- [Media3PreviewSession](../../../engine/video/src/androidMain/kotlin/app/memix/engine/video/Media3PreviewSession.kt) already uses scrubbing mode. Composited seeks can schedule a rebuild after 100 ms of settling. This delay alone does not measure user latency. Check [BUG-004, BUG-012, BUG-016, BUG-019 and BUG-020](../../qa/bugs.md) before relaxing a workaround. Recheck the trimmed layer start, a split under a layer, a still between videos, live adjustment and midtones against export. Keep hidden tools hidden.
- [IosPreviewSession](../../../engine/video/src/iosMain/kotlin/app/memix/engine/video/IosPreviewSession.kt) already uses AVPlayer with tolerant seeks while dragging and exact seeks at rest. Separate the Compose interaction from native picture delivery before testing a different UI.

## Conditional experiments after the closed test

These are options for a measured gap. They do not add scheduled tickets. Each experiment needs a scoped implementation brief, a comparison with the simpler path and a way to revert it.

### Selective preview copies

**Trigger.** On a supported device, decoding a high-resolution or sparse-keyframe clip still misses the scrub target after simpler fixes. Keep direct playback for clips that already work. Compare against the original source with both empty and warm caches.

- Start editing immediately. Prepare only a costly range in the background. Prioritize the current playhead and cancel work for an abandoned range. Yield to playback, recording and export.
- Evaluate reuse of the all-keyframe pass and verification in [CopyMaker](../../../engine/video/src/androidMain/kotlin/app/memix/engine/video/copies/CopyMaker.kt). Reverse and slow-motion copies can carry edits. Keep them separate from disposable preview copies. Maintain the original timeline mapping for variable frame rates, speed changes, rotation and split clips.
- Bound memory and disk use using measured device headroom. Store copies locally in an evictable cache excluded from backups. Invalidate on source replacement or processing changes. Discard partial files after cancellation or interruption. Under low storage, memory pressure or encoder failure, keep editing from the regular source.
- Keep the project and its undo history independent of cache contents. Export through the existing full-quality path. Check that deleting the cache, reopening an old draft and exporting produce the same timing and output. Preserve microsecond positions, 100 undo steps and 500 ms autosave.
- Ship only if the improvement survives setup time, cold import, sustained editing and thermal checks. A manual setting needs a separate UX spec if creators need control.

### Compose first, native where justified

| Decision | Evidence needed | Boundary and fallback |
| --- | --- | --- |
| Keep Compose | Meets the targets, or differences fall within run-to-run variation | Default for both platforms. Share the project model, interaction rules, design and translations. |
| Try Swift for one iOS interaction | Instruments isolates a persistent interaction or platform integration problem. Compare the optimized Compose component with a narrow SwiftUI or UIKit alternative using the same AVPlayer and media. | Keep logic and state in KMP. Check gestures, VoiceOver, Dynamic Type, safe areas, lifecycle and cancellation. Retain Compose if outcomes are equivalent. |
| Try Rust for one computation | A trace isolates CPU work such as mask refinement or audio processing. Compare optimized Kotlin or platform APIs against a batched native operation including copying and bridge overhead. | Keep platform adapters behind existing contracts. Count binary size, build time, memory ownership and maintenance cost. Retain the current path if the end-to-end gain is unclear. |

A candidate must resolve the measured miss or a documented platform limitation without a new quality regression. Record why simpler changes were insufficient, baseline and candidate results, risks, maintainer and rollback. Keep business rules out of Swift and Rust. No full rewrite, new renderer, cloud processing, on-device FFmpeg or third-party GPL/LGPL code. Use [CanCut](https://github.com/thumanggors/cancut/tree/19df7582377773feab89ee94f662c24a063e5dd1) as a reference for independent frame access and visible-card scheduling only.

### Discovery and polish

Preserve the dark neutral theme, sky-blue primary action, centered playhead and quick meme sound. Test a text action on an empty track, tool search limited to visible tools, clearer original-ratio choices and animation of a focused effect only if creator observations support them. Keep 9:16 as the video default. Avoid duplicate Home draft work already covered by P6-21. Use the existing three-of-five threshold in UX-06 for repeated friction. Require a UI spec, five languages, 48 dp targets, screen-reader labels, 200% text and reduced motion before implementation.

## Measurement and release record

1. Use the same licensed fixtures, edits, device, OS, build type, power state and starting temperature. Compare revisions on the same device. Include a 1080p30 clip, a sparse-keyframe clip, a six-track composition and a 4K60 stress case where supported. Record unsupported cases separately. Use a low-memory Android phone to check the fallback.
2. Use Perfetto and the existing Android benchmarks on a minified build. Use Instruments on a release iPhone build. Pair UI timing with actual video presentation. A decoder counter or simulator alone cannot establish smoothness. Use the existing five opens and ten edit samples, separate cold and warm runs, and report sample count, median, worst and visible holds.
3. For a changed path, check cancellation, background and foreground, low storage, repeated opening, preview/export parity and a historical draft. Revert the experiment if the saved result changes, a freeze returns, or the benefit disappears under comparable conditions. Keep P6-20 independent of this decision.
4. Attach a short result to the owning ticket using the fields below. Keep media, personal identifiers and local paths out of reports. No new analytics events or automated application tests.

| Revision pair and fixture | Phone, OS, build and cache | Metric, sample count, median and worst | Timing, quality and resource changes | Evidence, gaps, decision and rollback |
| --- | --- | --- | --- | --- |
| Baseline → candidate | Record per device | Record each metric separately | Include failures and skipped cases | Keep, revert or investigate |

The mobile engineer recommends a path, QA checks the affected behavior and PM records acceptance against the original ticket. The owner decides changes to scope, launch timing and public rollout.
