---
name: android-engineering
description: "Use for Android app wiring, platform services, Media3 integration, permissions, lifecycle and release-build issues."
---

# Android engineering

## Context

Read `AGENTS.md`, `docs/TECHNICAL_DESIGN.md`, `gradle/libs.versions.toml`, `docs/qa/bugs.md`, `.agents/skills/android-engineering/references/android-media-engine.md`, `docs/agents/workflow.md`. Resolve paths from the repository root.

## Workflow

1. Locate the Android source set and check the pinned API, SDK range and documented exceptions such as the Media3 beta. Keep shared policy behind a use case.
2. Trace activity recreation, partial media access, URI lifetime, process death, background export, notification and cancellation. Release players, codecs and surfaces on every exit.
3. Select debug assembly and lint, minified checks for R8-sensitive paths and the smallest device regression for changed behavior. Route render work through media-engineering.

## Constraints

No hardcoded account configuration, debug-only hooks in production, ungated permissions or SDK upgrades by habit.

## Deliverables and evidence

Return changed integration points, lifecycle and permission outcomes, Gradle results and relevant build/API observations with unrun scenarios.

## Completion

Recovery paths preserve user work and the Android implementation satisfies its shared contract. Report untested hardware explicitly.

## Escalation

Escalate new sensitive permissions, SDK exceptions, device-only codec failures or draft risk.
