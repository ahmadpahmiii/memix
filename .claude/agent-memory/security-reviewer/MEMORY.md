# security-reviewer memory

Lessons for this project only, newest first. Keep under ~150 lines; prune stale items. Focus: Confirmed false alarms and why, secret formats this project uses, near-misses.

- 2026-10-08 · setup · The repo went public on 8 Oct 2026. A full-history scan (22 commits) found no credentials and no credential files. `androidApp/google-services.ci.json` is a committed placeholder with fake values; the real `google-services.json` stays local. The Supabase project ref and URL appear in docs and `.mcp.json` by design (not secrets).

<!-- - 2026-10-xx · P1-xx · lesson … -->
- 2026-10-27 · P1 PR · 94 commits / 480 paths, PASS. mcp__github__run_secret_scanning fails ("no GitHub Advanced Security") on this repo: do the manual diff review instead and note it as a warning. Release build is unsigned by design (benchmark uses the debug key); google-services.ci.json is unchanged and not AIza-shaped.
- 2026-10-27 · main bd80eee · Owner force-added a real androidApp/google-services.json (despite .gitignore) to main. check-secrets --range misses it once it is on main (not in range) and merge commits show no diff. Firebase API keys are client identifiers, not secrets, but project policy keeps the file local: restrict the key (package + SHA-1) or rotate. Check `git ls-tree -r origin/main` for local-only names at each review.
- 2026-11-10 · P2 PR · 36 commits / 866 paths, PASS. Scanner tool still unavailable. StickerPackProvider checked: permission-guarded, listed-file and canonical-path checks.
- 2026-12-27 · L-18 to L-22 PR · 4 commits / 167 files, PASS. For files strangers send: test them, a signature check in the middle of the file is not enough, because ffmpeg picks the format from the whole content (force it with `-f`). For approval scripts: try refuse, then approve --all. Postgres 16, Node 22 and ffmpeg in the cloud session are enough to run the migrations, an Edge Function with stubs and the intake scripts on a copy (`unshare --user --map-user=1000` starts Postgres as root).
- 2026-12-27 · L-22 fixes · PASS. Always run the hostile file against the old code first (a control): a test file that does nothing proves nothing. Small PNGs can also hide memory bombs in text chunks (`zTXt`); `-max_alloc` stops them.
