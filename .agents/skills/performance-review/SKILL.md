---
name: performance-review
description: "Use to evaluate actual or suspected Android and iOS startup, editor, timeline, rendering and export costs."
---

# Performance review

## Context

Read `AGENTS.md`, `docs/PRD.md`, `docs/qa/phase-6/engineer-hand-checks.md`, `.agents/skills/performance-review/references/mobile-performance.md`. Resolve paths from the repository root.

## Workflow

1. Name the changed hot path, expected mechanism and affected devices. Select baseline and candidate commits, the same media and edits, OS, device, build type and comparable thermal conditions.
2. Measure cold start, editor opening, timeline scrub latency, frame drops, allocations, retained memory, bitmap scaling and video buffers as relevant. Use Android benchmark/release builds with Perfetto, gfxinfo or profilers and iOS release with Instruments.
3. Inspect export duration, A/V sync, lifecycle leaks, cancellation, background work and battery or thermal impact. Repeat comparable runs and note warmup, cache state and noise.
4. Compare measurements with baselines and ticket budgets, reporting median, worst and sample count. Label unmeasured mechanisms as hypotheses and propose a targeted measurement.

## Constraints

No invented numbers, debug timing conclusions, cross-device comparisons as proof, or optimization claims without evidence. Emulator results are indicative only.

## Deliverables and evidence

Give per-platform results, build and fixture, commands or traces, measured regression or uncertainty, possible cause and smallest remedy.

## Completion

Separate measured effects from theoretical risk. Name unsupported platforms, missing traces and limits before recommending approval.

## Escalation

Escalate leaks, repeated budget misses, output drift, thermal shutdown or absence of a comparable baseline for a claimed improvement.
