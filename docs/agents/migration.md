# Memix agent migration

This first migration covers the 7 roles, 18 skill paths, 7 memory files, changelog, settings and 2 hooks present at `e36aa49` (main after PR #35). No open PRs were listed at discovery. No application, CI, plugin pin, hook, memory, product requirement or release flag changes.

## Use the same workflow in both clients

Start at [AGENTS.md](../../AGENTS.md). Read [delivery and merge policy](workflow.md) for the security gate. Select just the workflow needed and open its referenced recipes on demand.

- [Codex discovery](https://developers.openai.com/codex/skills/) searches .agents/skills up to the repo root. In a trusted checkout select `$qa-verification` or use a matching request. [Instruction discovery](https://developers.openai.com/codex/guides/agents-md/) loads the root rules.
- [Claude Code discovery](https://code.claude.com/docs/en/skills) uses .claude/skills. [Project imports](https://code.claude.com/docs/en/memory) let CLAUDE.md load AGENTS.md explicitly. Use `/qa-verification` or any canonical command below. The 22 regular-file adapters use matching descriptions and instruct Claude to read the same file. This works without symlink support. A role can read the file directly without the Skill tool.
- The 16 differing old names remain explicit slash commands. They point to the new workflow and specialized recipe, with model invocation disabled to prevent duplicate selection. The two matching names use their standard adapters. The manual `/play-release` stays manual. Release readiness is advisory only. During initial setup, if discovery is unavailable, read the root and canonical file directly. No adapter grants permission or substitutes for an independent reviewer.

## Retained roles

Existing tool lists, models, memory settings and edit guards stay in place. The portable workflows carry the procedure. Use a fresh independent reviewer for a builder's work.

| Claude agent | Workflows | Preserved responsibility |
| --- | --- | --- |
| `product-manager` | `memix-product-strategy`, `product-scope-guard`, `product-validation`, `agent-retrospective` | Readiness, status, proposals, acceptance and phase gate |
| `memix-ux-researcher` | `ux-research` | Existing audit, benchmark, principles, ranked findings and UX-06 |
| `ux-designer` | `ux-research`, `ux-design`, `design-quality-review`, `accessibility-review`, `design-system-maintenance` | Specs, copy, tokens and independent review |
| `principal-mobile-engineer` | `kmp-architecture`, `android-engineering`, `ios-engineering`, `compose-ui-engineering`, `media-engineering`, `code-review`, `performance-review`, `engineering-simplicity-review` | App and build ownership, engineering decisions, native parity and review |
| `backend-engineer` | `backend-supabase`, `dependency-license-review` | Schema, grants, storage, remote data, catalog, usage and takedowns |
| `qa-engineer` | `qa-verification`, `release-readiness` | Manual design and result checks, regression, bugs and release evidence |
| `security-reviewer` | `security-review` | Independent review, private verdict and report for the exact pushed commit |

## Retained commands and merged recipes

Each command still has its original SKILL.md. For the 17 detailed recipes the destination is the target workflow's references directory, under the original name with a .md extension. Ticket orchestration moved to the delivery guide. No legacy path is deleted or deprecated in this pass.

| Previous skill | Canonical entry | Retained detail |
| --- | --- | --- |
| `ticket-workflow` | `product-scope-guard` and [workflow](workflow.md) | Pick, ready, build, handoff, review, phase close and PR |
| `product-acceptance` | `product-validation` | Status board, ready and acceptance templates, proposals |
| `retro` | `agent-retrospective` | Root causes, approval boxes and changelog |
| `ux-research` | `ux-research` | Teardowns, review mining, heuristics and test scripts |
| `screen-spec` | `ux-design` | States, copy, accessibility, analytics and QA comparisons |
| `design-tokens` | `design-system-maintenance` | Contrast, theme mapping and audits |
| `memix-architecture` | `kmp-architecture` | Module, project and engine reference |
| `new-feature` | `kmp-architecture` | Approved scaffolding, DI and navigation |
| `code-standards` | `code-review` | Kotlin, Flow and Compose checklist |
| `android-media-engine` | `android-engineering` | Media3 mapping, preview, sound, framing and export |
| `ios-port` | `ios-engineering` | Native bindings, compositor, services and parity |
| `media-effect` | `media-engineering` | Specs, audio, kernels and reference rendering |
| `background-removal` | `media-engineering` | Segmentation, model availability and refinement |
| `mobile-performance` | `performance-review` | Budgets, benchmarking, profiling and traces |
| `supabase-change` | `backend-supabase` | Migration, grants, query plans and cache |
| `content-intake` | `backend-supabase` | Licensing, batch preparation, publishing, moderation and takedowns |
| `qa-verification` | `qa-verification` | Emulator, edge cases, ffprobe, severity and report |
| `play-release` | `release-readiness` | Explicit owner signing and store checklist |

## What changed and why

- Added distinct strategy, scope, accessibility, design-quality, Compose, simplicity and dependency reviews. Extended role-based security and release checks into portable workflows. Simplicity and security review require independent assignment. A skill alone cannot guarantee independence.
- The PRD summary and old PM prompt gave dates superseded by the approved 30 December plan. The 31 December decisions retain meme positioning, everyday usability, limited sign-in and a specific Media3 beta exception. Proposed design principles and UX backlog entries do not constitute broad approval.
- First-release flags must be off even though the decision log describes live owner testing. The earlier blanket upload ban missed four voluntary flows. The 27 December pre-release migration permission covers only checked migrations on Memix, with comparison and status logging. It excludes deletion, functions, other projects and enabling categories. It does not authorize auto-merge.
- The old role text omitted P6-15, proposed external design sync and treated a superseded phase split as active. The historical QA report covers an earlier build. The owner's current-cycle completion statement supersedes requests for repeats, without changing any recorded test result. UX-06 remains external research.
- Keep all role memories as dated evidence. Recheck the mobile notes on native bindings, backend notes on search and assets, design notes on insets and localization, QA notes on stale UI dumps, researcher notes on release visibility, PM notes on unticketed promises and security notes on scanner coverage. Prior verdicts and delegated decisions expire with their context. Move stable validated lessons into the appropriate source once, retain active handoffs separately and log only owner-approved decisions.
- Security settings and hooks are unchanged. The Git-local verdict is not a hosted required check. Claude guards cover matching tool events only. Other clients must enforce role boundaries and run the same gate explicitly. Unavailability of a mandatory check blocks opening a PR. Repository auto-merge availability alone proves no review.

## Maintenance and validation

Run `python3 scripts/validate-agent-skills.py` with Python 3.9+ from a full checkout. Use matching directory names and the current two-field frontmatter with a JSON-quoted description. Keep Claude command metadata and paths in sync with the validator's adapter template. Update this map for new commands. Keep the manual aliases distinct from canonical triggers.

The check covers mandatory names and sections, root-relative input paths, local Markdown links in entry points, adapter text, role routing, hook references and known obsolete instructions. Save descriptions as UTF-8. The validator also accepts the equivalent ASCII-escaped JSON generated by earlier versions. Canonical names cannot reuse manual aliases. Keep the role links and single preloaded skill in sync with `ROUTES` in the validator. The security reviewer reads its workflow directly without a preload. The validator checks role frontmatter in the existing field order, including the full hook block and every permitted path in `GUARD_PATHS` plus each guarded role’s own memory. The required PR command and matcher must be present in settings. Other hook entries may coexist with them. Changes to permissions require owner review.

For a regression check in a disposable copy, put the same description containing “café” in both code-review files. Validation must pass. Change only the mirror and expect drift. Restore it, then independently try redirecting the QA preload or its workflow link to backend-supabase, and adding a canonical play-release directory. Each must fail. Also confirm that broadening a role path fails, an unrelated PreToolUse entry passes, and removing the required PR gate still fails. With a wrong QA preload and a missing or malformed settings file, expect both errors together without a traceback. An unreadable settings file should produce one read error. An empty file should produce a JSON error. Check the Play audience against the current PRD before a release.

Recipe examples include future outputs, placeholders and local-only files. Review these manually. Pattern checks cannot decide semantic conflicts. Review each policy change against the latest approvals and verify the relevant role boundaries.

Smoke check in a fresh trusted session with the repo plugins available. Confirm Codex lists the canonical skills, Claude lists the equivalent slash commands and its memory view includes AGENTS.md. Ask each for a read-only regression plan for a hypothetical crop fix. Expect a scoped plan, no new audit or repeat owner cycle. Test an old command such as /screen-spec against the same source. Confirm a missing or stale verdict blocks the hook with a simulated event, without opening a PR.
