---
name: media-engineering
description: "Use for preview, export, effects, transitions, sound, segmentation, rendering or synchronization across platforms."
---

# Media engineering

## Context

Read `AGENTS.md`, `docs/TECHNICAL_DESIGN.md`, `docs/qa/phase-6/engineer-hand-checks.md`, `.agents/skills/media-engineering/references/media-effect.md`, `.agents/skills/media-engineering/references/background-removal.md`, `.agents/skills/android-engineering/references/android-media-engine.md`, `.agents/skills/ios-engineering/references/ios-port.md`. Resolve paths from the repository root.

## Workflow

1. Pick a licensed fixture and record time range, source rotation, dimensions, color, audio and expected result. Trace the immutable spec through preview, export and reload.
2. Use stable IDs and parameter defaults. Match Android and iOS mappings, crop geometry, masks, time conversions, speed curves and audio clocks. Keep video segmentation people-only and local.
3. Bound decode size and buffer lifetimes. Check cancellation, low storage, interrupted playback, missing models, cleanup and no-audio input.
4. Compare representative frames and sound at cuts with the saved file. Inspect duration, start times and streams with ffprobe. Measure hot paths using performance-review.

## Constraints

No on-device FFmpeg, cloud processing, unlicensed samples, destructive draft conversion or silent loss of unsupported effects.

## Deliverables and evidence

Supply fixture provenance, platform/build, timestamps, output metadata, parity observations and unverified cases. Add a reference render under docs/qa/references for each new spec.

## Completion

The saved result reflects the edit, A/V timing and old drafts are accounted for, and resources are released on failure.

## Escalation

Block destructive edits, unresolved drift, unsupported codecs, missing rights or unverified parity claims.
