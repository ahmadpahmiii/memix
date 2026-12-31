---
name: product-validation
description: "Use for ticket acceptance, phase gates and interpreting P6-11 or closed-test evidence."
---

# Product validation

## Context

Read `AGENTS.md`, `docs/TICKETS.md`, `docs/pm/acceptance-log.md`, `docs/qa/bugs.md`, `docs/ux/UX_BACKLOG.md`, `docs/analytics.md`, `.agents/skills/product-validation/references/product-acceptance.md`. Resolve paths from the repository root.

## Workflow

1. Build a matrix of criterion, expected result, evidence, build, reviewer, observed result and gap. Include scope, ads, privacy, licenses, localization and analytics.
2. Distinguish owner device QA from external P6-11. For five target creators compare their usual app with Memix, time to saved photo meme, sound placement, watermark feedback and intent to keep. Include UX-06.
3. Check the ticket thresholds against actual notes. Treat missing sheets or measurements as unknown. Review fixes and QA verdicts before final acceptance.

## Constraints

No repeated owner QA, generic audit or guessed pass. Never equate compilation, a demo or a proposed study with user research.

## Deliverables and evidence

PM logs Provisional accept, Needs work or Reject with reasons. For a phase report include final verdicts, QA links, severity, budget deltas, dates, risks, recommendations and owner decisions.

## Completion

Each verdict is traceable. Require verified criteria and no open S1/S2 for phase passage, then run agent-retrospective.

## Escalation

Hold the gate on missing evidence, severe bugs or unclear thresholds. Route changes to product-scope-guard.
