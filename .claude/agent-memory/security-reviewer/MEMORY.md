# security-reviewer memory

Lessons for this project only, newest first. Keep under ~150 lines; prune stale items. Focus: Confirmed false alarms and why, secret formats this project uses, near-misses.

- 2026-10-08 · setup · The repo went public on 8 Oct 2026. A full-history scan (22 commits) found no credentials and no credential files. `androidApp/google-services.ci.json` is a committed placeholder with fake values; the real `google-services.json` stays local. The Supabase project ref and URL appear in docs and `.mcp.json` by design (not secrets).

<!-- - 2026-10-xx · P1-xx · lesson … -->
- 2026-10-27 · P1 PR · 94 commits / 480 paths, PASS. mcp__github__run_secret_scanning fails ("no GitHub Advanced Security") on this repo: do the manual diff review instead and note it as a warning. Release build is unsigned by design (benchmark uses the debug key); google-services.ci.json is unchanged and not AIza-shaped.
- 2026-10-27 · main bd80eee · Owner force-added a real androidApp/google-services.json (despite .gitignore) to main. check-secrets --range misses it once it is on main (not in range) and merge commits show no diff. Firebase API keys are client identifiers, not secrets, but project policy keeps the file local: restrict the key (package + SHA-1) or rotate. Check `git ls-tree -r origin/main` for local-only names at each review.
- 2026-11-10 · P2 PR · 36 commits / 866 paths, PASS. Scanner tool still unavailable. StickerPackProvider checked: permission-guarded, listed-file and canonical-path checks.
- 2026-12-23 · P3-7 merge (claude/friendly-brown-km8lwu a53d0e4) · 243 commits / 2488 paths, PASS. GitHub MCP failed to connect (proxy 403), so no scanner. Known-benign: Google test AdMob ids (pub 3940256099942544) in project.pbxproj Debug and build.gradle.kts; iosApp/Config.xcconfig is all-empty and includes gitignored Config.local.xcconfig; build.gradle.kts and an Xcode phase reject sb_secret_/service-role keys. origin/main tree no longer holds google-services.json. Fast method: `git log -p --no-merges origin/main..HEAD` minus images, then regex the + lines per commit/file.
