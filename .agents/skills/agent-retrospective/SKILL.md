---
name: agent-retrospective
description: "Use at phase close or on explicit request to improve workflows from recurring problems and evidence."
---

# Agent retrospective

## Context

Read `AGENTS.md`, `docs/pm/acceptance-log.md`, `docs/qa/bugs.md`, `docs/ux/reviews/`, `.claude/agents/CHANGELOG.md`, `.agents/skills/agent-retrospective/references/retro.md`. Resolve paths from the repository root.

## Workflow

1. Collect scoped QA, PM, design and PR review evidence and dated lessons. Separate assumptions, historical observations, temporary task state and approved decisions.
2. Group by cause. Prioritize recurring issues (two or more) and every S1. Check current rules first and prefer deleting redundant guidance.
3. For each justified improvement propose the smallest exact edit, owner, expected benefit, cost, verification and rollback. Keep useful lessons linked to their source.

## Constraints

No silent policy changes, duplicated memory, permanent task notes, secrets or agent-authored approvals.

## Deliverables and evidence

PM writes the phase retrospective under docs/pm/retros with evidence, what worked, failures, proposed diffs and owner approval boxes.

## Completion

Finish proposals separately from implementation. After approval apply only accepted edits, validate and log them in the agent changelog.

## Escalation

Send material changes and uncertain lessons to the owner for decision. Keep unverified ideas explicitly provisional.
