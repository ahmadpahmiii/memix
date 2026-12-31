---
name: qa-verification
description: "Use for scoped regression selection, manual phase QA, bug retests or release verification."
---

# QA verification

## Context

Read `AGENTS.md`, `docs/TICKETS.md`, `docs/qa/regression.md`, `docs/qa/bugs.md`, `docs/qa/full-app-2026-12-30/report.md`, `.agents/skills/qa-verification/references/qa-verification.md`. Resolve paths from the repository root.

## Workflow

1. Reuse the completed owner emulator and physical-device cycle. Identify only changed behavior, affected adjacent paths and the highest-risk failure. Infrastructure-only work needs tooling checks.
2. Map Done when to steps, expectations and existing evidence. For future app changes execute the relevant manual design and behavior paths. Cover affected permissions, process death, low storage, offline, locales and saved files.
3. At phase end retain the manual plan, smoke list, fix loop and QA verdict. For future releases include the full regression. Use the appendix only for applicable new coverage.
4. Log S1 to S4 issues with steps, expected/actual, build, evidence and status. Recheck the failed path and update the regression list for fixes.

## Constraints

Do not request reruns of the current cycle or transfer its results to new commits. Keep P6-15 as the only app test exception. No invented checks, new generic audit or conflation with UX-06.

## Deliverables and evidence

Give a coverage matrix with build, platform, commands, observed outcomes, unverified gaps and reasons. Keep the phase plan, bugs, regression and report in docs/qa.

## Completion

Phase Pass requires all criteria verified and no open S1 or S2. Otherwise report Fail with remaining work. A scoped check alone cannot close a phase.

## Escalation

Escalate crashes, data loss, privacy or licensing issues and blocked core paths. Name new device-only gaps without recycling old checklists.
