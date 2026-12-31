---
name: ux-design
description: "Use before an approved UI ticket to specify a screen, interaction, copy or recovery path."
---

# UX design

## Context

Read `AGENTS.md`, `docs/ux/specs/`, `docs/ux/UX_AUDIT.md`, `docs/ux/UX_BACKLOG.md`, `docs/DESIGN_SYSTEM.md`, `design/tokens.json`, `docs/ux/localization/TONE.md`, `.agents/skills/ux-design/references/screen-spec.md`. Resolve paths from the repository root.

## Workflow

1. Identify the ticket, evidence, one primary job and nearest existing screen. Map entry, exits, saved result, Back, undo and recovery.
2. Use existing components and board. Specify layout, gesture alternatives, selection, motion and reduced motion, haptics and thumb reach. Keep sound insertion at the playhead.
3. Cover default, loading, empty, offline, error, disabled, permission, long content and success. Include character budgets, five locales, semantics, focus, 200% text and approved analytics.

## Constraints

No unapproved behavior, Kotlin edits by design, decorative components or invented tokens. Use design-system-maintenance for gaps.

## Deliverables and evidence

Write the ticket spec in docs/ux/specs with source links, board differences, state table, copy, token names, platform differences and three to six QA comparisons.

## Completion

Every action has an outcome, every failure a recovery and each criterion a visible or spoken check.

## Escalation

Hand missing evidence to research and new behavior to PM before build.
