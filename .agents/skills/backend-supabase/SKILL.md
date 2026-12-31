---
name: backend-supabase
description: "Use for Supabase migrations, RLS, Edge Functions, remote DTOs, storage, catalog intake or takedowns."
---

# Supabase backend

## Context

Read `AGENTS.md`, `docs/TECHNICAL_DESIGN.md`, `docs/CREDENTIALS.md`, `docs/content/publishing.md`, `docs/runbooks/community-flags.md`, `docs/runbooks/r2-move.md`, `.agents/skills/backend-supabase/references/supabase-change.md`, `.agents/skills/backend-supabase/references/content-intake.md`. Resolve paths from the repository root.

## Workflow

1. Confirm the intended Memix environment and authorization before any write. Map actor, data, flag, grants and allowed action. Default to a disposable local database.
2. Write forward migrations with RLS, least grants, bounded input, search indexes and reproducible seed data. Enforce identity and moderation server-side. Keep privileged keys server-only.
3. Run `supabase/checks/run.sh` locally. Compare actual client request shape against grants and visibility with switches off and on. Check query plans at realistic size, DTO mapping, cache invalidation and SQLDelight migration.
4. For a live migration covered by the 27 December 2026 decision, verify pre-release status and the exact project against `docs/pm/decision-log.md`. Compare after applying and log results in `docs/pm/STATUS.md` with PM. Deletion, function deployment, other projects and opening categories are outside that permission.
5. For intake verify source, rights, credit, normalization, approval and takedown visibility. Use media_base_url, check the active storage backend and estimate storage, egress and operations before rollout.

## Constraints

No live deployment, uploads or flag flips without explicit authority. Never log raw credentials, user media or personal data. No direct community writes from clients.

## Deliverables and evidence

Return migration and contract changes, sanitized access matrix, measured query plans, restore strategy, cost assumptions and local checks. Hand remote Kotlin to principal review and monthly usage risks to PM. Review a Pro upgrade around 1,500 DAU or 70% of a current limit. Prefer small projections, keyset pagination for deep lists and immutable R2 keys with long cache lifetimes.

## Completion

Permitted and denied outcomes match the contract, inactive items disappear on refresh and release-off behavior is demonstrated.

## Escalation

Stop on uncertain target, destructive changes, wider grants, sensitive data, missing rights or a cost threshold. Require owner and independent security review as relevant.
