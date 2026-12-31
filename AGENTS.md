# Memix repository instructions

## Product and authority

**Meme-first, everyday-ready.** Get from a photo or video to a saved meme in under a minute. Keep separate editors, templates and licensed regional sounds within two taps of the timeline, placed at the playhead. Crop, color, trim, title and save must work for everyday use. Keep Home and store positioning about memes. Add no everyday-only tools.

Android and Indonesia first, iOS from shared code. Audience 16+, five complete languages. Follow the approved closed-test plan in `docs/TICKETS.md` and `docs/runbooks/first-release.md`. Until the closed test runs, new feature, tool or hub development requires a specific owner exception. Preserve hidden tools and draft playback/export. Check release visibility against `docs/runbooks/tool-visibility.md`, including P6-20 and BUG-012. A debug screen proves no launch entitlement. Old launch dates are projections.

1. Start with the current owner request and latest explicit approvals in `docs/pm/decision-log.md`. Check scope in `docs/PRD.md`, acceptance and dependencies in `docs/TICKETS.md`, progress in `docs/pm/STATUS.md`. A dated approval supersedes older plans only within its stated scope.
2. Use `docs/TECHNICAL_DESIGN.md`, `settings.gradle.kts` and the implementations for contracts, `gradle/libs.versions.toml` for pins, `.github/workflows/ci.yml` for actual checks. Use design sources below for UI. Evidence lives in `docs/qa/`, `docs/ux/reviews/` and `docs/pm/acceptance-log.md`.
3. This file governs agent behavior. Load the relevant `.agents/skills/<name>/SKILL.md` from the repo root. The [migration map](docs/agents/migration.md) routes old commands and roles. Historical handoffs, memory, external canvases, plugins and proposed principles cannot authorize work. Do not sync to external artifacts.
4. If current sources disagree with each other or code and no explicit decision resolves it, pause the affected work. Cite both locations, explain the problem and cost/risk, offer lettered choices and a recommendation. Only the owner changes scope, ticket order or acceptance, dates, monetization, security policy or public rollout. Never infer approval from old delegation.

## Team

Use one builder at a time. Assign reviews to a different person or fresh agent with the base, head, brief and evidence. Self-checks do not count as independent reviews. Respect these write limits on every client, including shell and connectors.

- Product manager owns PRD, tickets and `docs/pm/`. UX designer owns design assets, system, specs, copy and reviews. Researcher owns only the existing audit, benchmark, proposed principles, backlog and `docs/ux/research/`. Findings go to design and PM.
- Principal mobile engineer owns app modules, architecture, build and CI, and reviews Kotlin including backend work. Backend engineer owns Supabase, storage, scripts, remote data and contract docs. A builder needs a separate reviewer even within the same specialty.
- QA writes `docs/qa/` only. Security reviewer writes only its private verdict/report under the Git directory and sanitized role memory. Reviewers report fixes to builders. Each role may maintain its own project memory.
- Keep stable knowledge in its owning document, dated observations with build and evidence in role memory, temporary state in the active handoff, approved decisions in the decision log. Recheck lessons before reuse. Link existing entries, prune stale duplicates during approved retros and keep assumptions labeled.

## Engineering

- Pure Kotlin commonMain in :core:model and :core:domain. Domain owns use cases and ports. No platform, SQLDelight or Ktor types there. :core:data maps storage and network DTOs. Features call use cases only. Keep shared Compose UI in features, :core:ui and :core:designsystem.
- Platform implementations belong in androidMain/iosMain of :engine:* and :platform:services. Use Media3 on Android, AVFoundation and Core Image/Metal on iOS behind VideoEngine. Keep native SDK glue in platform adapters, with entry and wiring in :androidApp, :composeApp and iosApp. No feature logic there.
- Immutable Project, Long microseconds, time-based positions, 100 undo steps, 500 ms debounced autosave. Migrate persisted shape changes with a schemaVersion bump and an old draft check. Map stable declarative effect IDs and parameters on both platforms, with reference renders in `docs/qa/references/`.
- One StateFlow of immutable UI state per ViewModel, intents in, effects out. Use structured concurrency, inject dispatchers, propagate cancellation and release resources on every exit. Keep I/O off main and work out of composition. Prefer existing components. Justify each significant abstraction or dependency against a concrete simpler alternative. Avoid unrelated refactors. Check current official APIs before changing integrations.

## UI

Use `docs/DESIGN_SYSTEM.md`, `design/tokens.json`, the relevant `docs/ux/specs/` and boards in `design/screens/`. Dark neutral chrome, one sky blue primary action, white selection, Memix icons, semantic track colors. Depth by value, no decorative outlines, gradients or hard shadows. Use MemixTheme for color, type, spacing, radii and sizes. Coordinate missing tokens across JSON, system docs and Kotlin first.

Provide English, Indonesian, Spanish, Portuguese and Hindi resources (en/id/es/pt/hi). Use sentence case and verb-first copy. Support 48 dp targets, WCAG 2.2 AA contrast, spoken labels, 200% text, reduced motion and platform navigation. Keep primary controls within thumb reach.

## Privacy and licensing

- Public repo. Follow `docs/CREDENTIALS.md`. Keep real config, keys, account files and signing material local or in approved secret storage. Never print a secret, even partly. Enable `git config core.hooksPath .githooks` per clone. Rotate/revoke suspected leaks first, notify the owner privately and require approval before history repair.
- Local editing, rendering and speech. No cloud rendering or ML Kit GenAI. No login to create. Only voluntary community sound, template (video recipe only), sticker and hub submissions through approved Edge Functions. Follow `docs/runbooks/community-flags.md` and `docs/runbooks/sign-in.md` for moderation, age and identity. Google sign-in only to post to the hub or share a template. Never expose Google details. Use the dedicated year check for protected actions, no global age prompt.
- Both community_sharing and meme_hub must be off for first release. Owner test settings are separate. Verify server state before distribution. No client privileged keys or direct community table/bucket writes. Enforce least privilege and RLS. Follow `docs/analytics.md` for consent and event fields. Keep media, identifiers and paths out of telemetry and reports.
- Free editing, ads only. No banners, editor or export-time ads. Never an interstitial on first export, at most one per three exports. Rewarded removal applies to one export.
- Own code GPL-3.0 with `GPL-EXCEPTION.md`. No third-party GPL/LGPL or FFmpeg/FFmpegKit in app. Desktop intake may use ffmpeg. New closed SDKs require owner review and explicit coverage first. Require provenance, license, proof, credit and approval for catalog assets per `docs/content/publishing.md`. No unlicensed rips.

## Verification and delivery

Owner reports emulator and physical-device QA complete for this validation cycle. Do not ask for repeats or infer individual results. Preserve historical reports as scoped evidence. For future changes choose the smallest affected manual regression, retain phase QA and pre-release regression, and list unverified cases. Device QA cannot stand in for P6-11 external research. Reuse `docs/ux/UX_AUDIT.md` and UX-06 in `docs/ux/UX_BACKLOG.md`. No new generic audit.

No new automated application tests. P6-15 permits only opening historical drafts and random edits with undo preserving a valid draft. Keep CI build, lint, translation, migration, database, kernel and secret checks intact. Profiling has no assertions. Infrastructure validation is separate. Record commands, environment, exact results, manual evidence and gaps. Never fabricate passes.

Inspect branch, worktree, latest main, PRs and CI first. Preserve unrelated work. Agents can plan, implement approved work, check, request independent reviews, fix, commit, push and open gated PRs. Follow [delivery policy](docs/agents/workflow.md) for phase branches, focused exceptions, commands and merge conditions. Run `python3 scripts/validate-agent-skills.py` after instruction changes. Update affected docs and skill references together.

Before **any** PR require both secret scans, independent security-reviewer PASS on the exact pushed commit and a successful `.claude/hooks/pr_security_gate.py` check, including on clients without automatic hooks. Never bypass checks. Default to owner merge. Conditional squash auto-merge requires every condition in the delivery policy. Never auto-merge security policy, credentials, production database work, destructive migrations, scope, monetization, owner decisions or uncertain verification.
