---
name: code-review
description: "Use for independent review of a branch, Kotlin change, backend integration, tooling or fix."
---

# Code review

## Context

Read `AGENTS.md`, `docs/agents/workflow.md`, `docs/TECHNICAL_DESIGN.md`, `.agents/skills/code-review/references/code-standards.md`. Resolve paths from the repository root.

## Workflow

1. Confirm the base, head, scope and diff. Read nearby callers and every changed contract. Match each acceptance criterion to evidence.
2. Trace success, invalid input, recovery and cancellation. Check state and thread ownership, compatibility, platform APIs, privacy, build configuration and docs. For tooling exercise valid and malformed inputs.
3. For Kotlin apply the principal checklist. Route complexity, UI, performance, licenses and security to their respective reviews. Verify prior findings against the latest diff.

## Constraints

Review read-only and independently. Avoid speculative style findings. Self-review and code approval never substitute for security clearance.

## Deliverables and evidence

Return the reviewed SHA, findings in severity order with file and line, trigger, impact, minimal fix, checks actually run, gaps and recommendation.

## Completion

Approve only after material findings are resolved and the relevant evidence supports the contract. Say explicitly when no findings were observed.

## Escalation

Block on broken builds, data loss, missing material checks or unresolved high risk. Send policy decisions to the owner.
