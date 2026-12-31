---
name: ios-engineering
description: "Use for Kotlin/Native, Swift bridges, iOS lifecycle, AVFoundation, Vision, simulator builds or parity work."
---

# iOS engineering

## Context

Read `AGENTS.md`, `docs/TECHNICAL_DESIGN.md`, `docs/ux/specs/P7-ios-adaptations.md`, `.github/workflows/ci.yml`, `.agents/skills/ios-engineering/references/ios-port.md`. Resolve paths from the repository root.

## Workflow

1. Trace the common contract, iosMain actuals and Swift entry or SDK bridge. Confirm availability and unsupported-device behavior.
2. Review ownership across ARC and Kotlin, cancellation, UI dispatch, audio session, interruptions, permissions, safe areas and foreground transitions.
3. Compare identical projects with Android references. Separate metadata checks, simulator Kotlin compile, framework link, kernel compile, unsigned app build and actual iPhone evidence.

## Constraints

Keep Swift glue narrow. No Android imports, device claims from simulator results, new signing material or silent unsupported effects.

## Deliverables and evidence

Provide parity results, changed bindings, Xcode/SDK details, lifecycle observations and the exact checks executed. Record Mac or phone gaps explicitly.

## Completion

All affected symbols link and supported paths match the contract or are clearly held for verification.

## Escalation

Escalate platform-only behavior, unverified native dependencies, minimum OS changes or device-only parity gaps.
