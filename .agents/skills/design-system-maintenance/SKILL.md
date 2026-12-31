---
name: design-system-maintenance
description: "Use when auditing or changing a shared token, theme role, component or icon."
---

# Design system maintenance

## Context

Read `AGENTS.md`, `docs/DESIGN_SYSTEM.md`, `design/tokens.json`, `docs/ux/CHANGELOG.md`, `.agents/skills/design-system-maintenance/references/design-tokens.md`. Resolve paths from the repository root.

## Workflow

1. Search existing semantic roles, usages and shared components. Identify the repeated need and affected states.
2. Designer names the role, records usage, contrast and any board changes, and updates JSON, system docs and UX changelog. Engineer maps it in :core:designsystem and MemixTheme.
3. Compare usages across screens and platforms, audit hardcoded values and verify typography fallback, states and motion.

## Constraints

No one-off tokens to legitimize decoration, v1 palette, raw screen values or external canvas sync. Keep design and Kotlin writes within role limits.

## Deliverables and evidence

Show the old and new role, consumers, contrast calculations, JSON and Kotlin mappings, review images or explicit gaps.

## Completion

All representations agree and affected controls retain their meaning. Account for layout math separately.

## Escalation

Stop if a missing semantic role needs a new visual direction or cross-role updates are incomplete.
