---
name: engineering-simplicity-review
description: "Use independently of the builder to challenge complexity in a plan or diff before approval."
---

# Engineering simplicity review

## Context

Read `AGENTS.md`, `docs/TECHNICAL_DESIGN.md`, `settings.gradle.kts`, `gradle/libs.versions.toml`, `docs/agents/workflow.md`. Resolve paths from the repository root.

## Workflow

1. Read the acceptance criteria and diff first. Sketch the smallest working change using current components or utilities. Compare it with what was built.
2. For every significant abstraction, interface, factory, manager, wrapper, layer or dependency name the current requirement and why the simpler approach fails. Check existing consumers and platform boundaries.
3. Trace state ownership, duplicate sources, coroutine scopes, cancellation, lifecycle, memory and resource release. Walk a failed operation through recovery, undo and reopening an older project.
4. Rank removals by reduced risk. Separate essential platform seams from speculative generality. Check maintenance and migration costs before recommending replacement.

## Constraints

Work read-only and independently. No unrelated refactoring, hypothetical extension points, dependencies without demonstrated need or wrappers without benefit. Keep established architecture unless evidence warrants change.

## Deliverables and evidence

Return keep, simplify or remove per significant choice, file and line, alternative, trade-off, failure scenario, compatibility evidence and verdict.

## Completion

Each retained abstraction has a present need and a reason simpler options fail. Recheck material findings on the final diff.

## Escalation

Withhold approval for unclear ownership, unnecessary high-risk changes, unsupported draft compatibility or inadequate evidence.
