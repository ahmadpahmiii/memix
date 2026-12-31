---
name: product-scope-guard
description: "Use before starting a ticket or accepting new requirements, changed priorities, criteria or dates."
---

# Product scope guard

## Context

Read `AGENTS.md`, `docs/TICKETS.md`, `docs/PRD.md`, `docs/pm/decision-log.md`, `docs/pm/STATUS.md`, `docs/agents/workflow.md`. Resolve paths from the repository root.

## Workflow

1. Compare the request line by line with the approved ticket and newest explicit decisions. Identify any hidden scope in design, data use or flags.
2. Check Needs, a checkable Done when, size at most L, questions resolved and a linked UI spec before building. Separate scoped infrastructure from phase work.
3. For a change, draft a dated proposal under docs/pm/proposals with problem, options, recommendation, schedule, quality and risk. Keep it proposed until approval.
4. After documented approval PM updates the plan, tickets and dated decision log with approver and rationale.

## Constraints

Never reorder, split, merge or add tickets by implication. Research, code already present, agent memory and historical delegation grant no scope.

## Deliverables and evidence

Return Ready or Not ready with ticket and decision references, exclusions, unresolved dependencies and the next authorized step. PM records ticket status.

## Completion

Only an approved, bounded change with explicit checks can move to implementation.

## Escalation

Stop affected work on missing authority, conflicting sources, missing UI spec or proposed change to acceptance.
