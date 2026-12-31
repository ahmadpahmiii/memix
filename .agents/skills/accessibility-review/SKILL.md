---
name: accessibility-review
description: "Use to review changes to controls, gestures, semantics, contrast, focus, motion or localized layouts."
---

# Accessibility review

## Context

Read `AGENTS.md`, `docs/DESIGN_SYSTEM.md`, `design/tokens.json`, `docs/ux/specs/`, `docs/ux/specs/P7-ios-adaptations.md`. Resolve paths from the repository root.

## Workflow

1. Trace a task without color, sound or precise dragging. Check equivalent controls, minimum 48 dp targets, visible focus and non-overlap.
2. Measure foreground and effective background for labels and controls including selected states. Check 4.5 to 1 text and 3 to 1 UI contrast. Check small widths, all five languages and 200% type.
3. Inspect roles, names, state announcements, errors, dialog focus restoration, keyboard and back. Where available run TalkBack and VoiceOver and repeat with reduced motion.

## Constraints

Static semantics cannot prove spoken order. Avoid color-only cues, inaccessible gesture-only actions and forced font scaling.

## Deliverables and evidence

Provide a state-by-platform table with ratios, target bounds, build, assistive settings, observed output, missing runs and remediation.

## Completion

Each critical action has a reachable, labeled path. Distinguish verified, failed and unverified behavior.

## Escalation

Block inaccessible primary actions, lost focus and unreadable copy. Refer token defects to design-system-maintenance.
