---
name: kmp-architecture
description: "Use for module boundaries, feature scaffolding, domain contracts, model changes or shared KMP decisions."
---

# KMP architecture

## Context

Read `AGENTS.md`, `settings.gradle.kts`, `docs/TECHNICAL_DESIGN.md`, `.agents/skills/kmp-architecture/references/memix-architecture.md`, `.agents/skills/kmp-architecture/references/new-feature.md`. Resolve paths from the repository root.

## Workflow

1. Trace intent to use case, domain port, adapter and composition root. Check actual dependencies before choosing a module. Reuse an existing contract first.
2. For approved scaffolding wire convention plugins, Koin, navigation, lifecycle ViewModel, resources and analytics. Keep state immutable and engine types behind domain ports.
3. For model edits trace microsecond timing, undo, autosave, SQLDelight, schema migration, defaults and older draft behavior on both platforms. Compile both sides per delivery policy.

## Constraints

No platform API leaks, feature-to-repository calls, speculative layers, schema changes without migration or unrelated module moves.

## Deliverables and evidence

Report affected graph edges, contract units, ownership, failure modes, simpler alternatives, draft evidence and compile results. Record meaningful decisions in technical design.

## Completion

Dependency direction remains valid and every consumer, draft version and platform has a checked path or documented gap.

## Escalation

Stop for incompatible persisted data, changed API obligations or an unsupported platform path.
