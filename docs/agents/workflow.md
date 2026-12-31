# Delivery and conditional merge proposal

[Repository rules](../../AGENTS.md) apply throughout. No automatic merger or new permissions are installed.

## Work from evidence

1. Inspect `git status -sb`, fetch origin, compare against current main, check open PRs and workflow triggers. Preserve user edits. For planned phases use one phase-<n> branch and PR, with ticket commits. For approved standalone repairs or infrastructure, branch from current main and open one focused PR. The old phase 3–7 split is closed.
2. PM checks dependencies, size (at most L), testable criteria and decisions. Get a UI spec before UI implementation. Make one small change at a time. Keep a handoff with affected modules, why, evidence and limits. Fix findings before requesting renewed review.
3. Apply the relevant checks below. Get principal-level code review on Kotlin, independent code and simplicity review for implementation, and independent design and accessibility review for UI. Record reviewer, commit, scope, findings, disposition and gaps. Record PM provisional acceptance against each criterion. Use `<ID>: <ticket name>` and include handoff and reviews in ticket commits.
4. At phase end, reuse QA evidence, retest affected fixes, require no open S1/S2, PM phase gate and retrospective. Owner handles internal signing and upload. No gate passes by omission. A standalone infrastructure PR documents why product gates do not apply.

## Check selection

Run from the repository root. JDK 21 runs Gradle, JVM 17 is the bytecode target. Match [.github/workflows/ci.yml](../../.github/workflows/ci.yml). Every PR runs the baseline checks below. Use a draft PR for early feedback on a working branch.

- Instructions and skills — `python3 scripts/validate-agent-skills.py` and `git diff --check`. Review semantics against the decision log, especially exceptions, role ownership and merge conditions.
- Android — `./gradlew :androidApp:assembleDebug lint checkTranslations`. For draft/data work include `./gradlew :core:data:verifySqlDelightMigration :core:data:testAndroidHostTest`. Commit the required format sample. Use `:androidApp:installDebug` for manual checks and `:androidApp:installBenchmark` for minified measurements.
- Shared or iOS — before push run `./gradlew :composeApp:compileKotlinIosSimulatorArm64`. On macOS or CI also run `./gradlew :composeApp:linkDebugFrameworkIosSimulatorArm64`, `swift ci/check-kernels.swift engine/video/kernels` and the unsigned simulator app build with privacy manifest check from CI.
- Database — run `supabase/checks/run.sh` only against a disposable local PostgreSQL setup per CI. Verify changed access manually. Keep CI's unsigned R8 bundle and full secret scans.
- Record pass, fail, blocked or skipped with reason, build, platform and evidence. Missing runners or inconclusive checks leave the affected gate open.

## CI check selection

This section supersedes the older CI trigger descriptions in `docs/TECHNICAL_DESIGN.md`. GitHub Actions runs on PRs and pushes to `main`. Working branch pushes use the PR run alone. Before opening a PR, run local checks or choose **Actions → CI → Run workflow** on the branch for a full build. A manual run always selects every job. A newer PR revision cancels the previous run for that PR.

The **Secret scan** job always scans tracked files and checks repository instructions and the selector. On PRs it also scans every commit since the merge base. It uses the same full checkout to select the jobs below. A baseline failure blocks dependent jobs.

| Changed inputs | Additional jobs |
| --- | --- |
| Docs, agent instructions, design or website only | None |
| Supabase, content intake or media scripts | Database checks |
| Android app sources, Android source sets, host tests, baseline profiles or translation allowlist | Android build and lint |
| iOS app or iOS sources, iOS-only Core Image kernels and kernel checker | iOS framework compile and simulator app |
| Shared code, Gradle, shared kernels, bundled model assets, Android license config, iOS Info.plist or its translations | Both mobile jobs |
| Workflow, selector, secret scanner, unknown input or unavailable diff | All three |

[Selection rules](../../ci/select_checks.py) combine jobs across files. PRs compare the merge base with the branch head. Main pushes compare the revisions before and after the push. Moving a file checks both its old and new paths. Keep the job names stable for branch checks. Record skipped jobs separately from passes.

Run `python3 -B ci/test_select_checks.py` when changing the rules. To inspect a local PR diff, run `GITHUB_EVENT_NAME=pull_request BASE_SHA=$(git rev-parse origin/main) HEAD_SHA=$(git rev-parse HEAD) python3 ci/select_checks.py`.

## Before opening a PR on either client

1. Scan staged files before committing and run the tracked and range scans before publishing. Push with upstream tracking. Fetch and confirm the remote head and base. For a non-main base use the actual branch name in MEMIX_PR_BASE and adjust the range.
2. Request a separate [security review](../../.agents/skills/security-review/SKILL.md). Only the reviewer writes the private verdict. No independent reviewer or incomplete evidence means stop. Never manufacture a verdict.
3. Claude's PreToolUse hook covers recognized PR commands. Codex and other clients must **explicitly run the same gate** immediately before creation. With the intended PR head checked out, use the following from the repo root. Use that same branch in the PR request.

```sh
branch=$(git branch --show-current) && test -n "$branch" &&
python3 -c 'import json,sys; print(json.dumps({"tool_name":"create_pull_request","tool_input":{"head":sys.argv[1]}}))' "$branch" |
  MEMIX_PR_BASE=main python3 .claude/hooks/pr_security_gate.py
```

4. Require exit zero, verify the actual remote SHA again, then open with scope, decisions, verification, reviews, gaps and links. For phases include ticket verdicts, QA and PM reports. Any head change invalidates prior clearance. Repeat reviews, scans and gate after fixes. Reassess a changed base.

## Merge decision

Owner merge remains the fallback. Only consider conditional auto-merge when authorized and **all** of these hold at merge time.

- Current head and base are verified, required CI and repository checks are green, and branch protections, required approvals and repository settings permit the method.
- Independent security PASS covers this exact pushed commit. Relevant independent code, simplicity and design reviews pass on the final diff. No unresolved critical or high findings, unresolved required conversations or unapproved product changes.
- No production database change, destructive migration, credential or security-policy change, scope or monetization change, explicit owner decision, incomplete or ambiguous verification. This migration changes agent policy and stays for owner review.
- Prefer squash if allowed. Never use admin override, force push, skip checks or queue a merge that could proceed after an unreviewed push. If enforcement of these conditions is uncertain, leave auto-merge off.
