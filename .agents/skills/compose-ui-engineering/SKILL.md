---
name: compose-ui-engineering
description: "Use to implement shared Compose screens, previews, state, gestures, timeline controls or localization."
---

# Compose ui engineering

## Context

Read `AGENTS.md`, `docs/ux/specs/`, `docs/DESIGN_SYSTEM.md`, `design/tokens.json`, `.agents/skills/code-review/references/code-standards.md`, `docs/analytics.md`. Resolve paths from the repository root.

## Workflow

1. Read the approved state table. Reuse :core:ui and design-system components. Separate lifecycle collection and effects from a stateless screen taking state and intents.
2. Keep Modifier first optional and applied at the root, stable list keys and immutable data. Defer frequent playhead and scrub reads to layout or draw. Scope effects to stable keys.
3. Provide previews for each specified state, localized resources, haptics, semantic actions, back support and reduced motion. Check feedback within 100 ms and a haptic tick on sound placement. Check narrow layouts and Hindi at large type.
4. Run checkTranslations and affected builds. Compare the smallest changed journey with the spec and capture relevant states for independent review.

## Constraints

No work or I/O during composition, SDK calls from features, raw design constants or screenshot assertions.

## Deliverables and evidence

Hand over a state-to-preview list, resources, build output, manual interaction evidence and gaps. Identify any hot-path measurements.

## Completion

State transitions, rotation or restoration, error recovery and focus remain coherent across affected screens.

## Escalation

Stop for missing spec, inaccessible interactions, token gaps or performance changes needing measurement.
