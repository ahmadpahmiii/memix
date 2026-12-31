---
name: release-readiness
description: "Use to assess launch gates or prepare an explicitly requested manual Play or iOS release handoff."
---

# Release readiness

## Context

Read `AGENTS.md`, `docs/runbooks/first-release.md`, `docs/runbooks/community-flags.md`, `docs/runbooks/tool-visibility.md`, `docs/pm/STATUS.md`, `docs/qa/bugs.md`, `.agents/skills/release-readiness/references/play-release.md`. Resolve paths from the repository root.

## Workflow

1. Identify intended track, platform, version and exact commit. Compare CI including minified bundle or iOS link and app build, phase QA, PM acceptance and independent security evidence.
2. Verify release flags separately from owner testing, hidden tools, consent, age, licenses, content approval, country, privacy disclosures and known blockers. Check prior device records for the correct build.
3. Prepare the relevant manual checklist, rollout monitoring, stop and recovery criteria. Use Play instructions only on explicit request. Distinguish simulator results from iPhone readiness.

## Constraints

No key handling, signing, uploading, live switches or distribution. Owner controls store actions. Never present a placeholder CI bundle as a release.

## Deliverables and evidence

Give go or hold by track with SHA, linked gate evidence, unresolved risks, owner-only steps and rollback plan.

## Completion

Recommend go only with all applicable release gates satisfied and verified distribution settings. A PR approval does not authorize distribution.

## Escalation

Hold for missing evidence, active owner-test flags, mismatched build, unresolved S1/S2 or pending legal or owner decisions.
