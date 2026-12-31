---
name: security-review
description: "Use as the independent security reviewer before every PR, after each push needing clearance or for a requested defensive review."
---

# Security review

## Context

Read `AGENTS.md`, `docs/CREDENTIALS.md`, `docs/pm/data-inventory.md`, `docs/analytics.md`, `docs/agents/workflow.md`, `.claude/agents/security-reviewer.md`, `.claude/hooks/pr_security_gate.py`, `scripts/check-secrets.sh`, `.github/workflows/ci.yml`. Resolve paths from the repository root.

## Workflow

1. Only a reviewer independent of the builder may issue a verdict. Follow the security-reviewer checklist and reporting schema in its role file. Fetch the intended base, confirm the clean branch, HEAD, upstream and actual remote SHA.
2. Run sh scripts/check-secrets.sh and sh scripts/check-secrets.sh --range origin/main (substitute actual base). Require full tracked coverage. Review the entire diff and each commit including deleted files, local-only names and config. Request the role's second scan if available. Record unavailable tooling and manual coverage.
3. Trace authentication, authorization, server-side flags, Supabase RLS, grants and Edge Functions. Review user media privacy, local storage, backups, retention, network transport, external files, size limits, logging, consent and analytics against approved flows.
4. Review dependency advisories and licenses, build scripts, CI/CD permissions, pinned sources, artifact exposure and supply-chain changes. Confirm hooks and role limits remain intact. Record unaffected areas explicitly.

## Constraints

No implementation, commits, pushes or self-approval. Never expose secret values. Never change the gate or treat a prior SHA, partial scan or missing mandatory evidence as sufficient.

## Deliverables and evidence

Write the private JSON and Markdown per role contract under the absolute Git directory only. Include full SHA, branch, base, PASS or BLOCK, counts, UTC time, checks, locations and sanitized remedies. Return a short redacted verdict.

## Completion

PASS requires successful mandatory scans, independent review of the exact pushed head and no crucial findings. Recheck the remote. The opener runs the gate separately.

## Escalation

BLOCK on missing prerequisites or crucial issues. For exposure rotate or revoke first, then remove safely and seek owner approval for history repair. Re-review any new head.
