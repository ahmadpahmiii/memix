# Phase 5 · hand checks for the owner

The engineers' checks for each ticket's "Done when", copied from their handoffs. Nothing here has run on a device yet (cloud checkout, no emulator): QA folds these into the phase-end pass.

## L-10 · 500 MB trim and stall watchdog for downloaded template files

Notes: `docs/TECHNICAL_DESIGN.md` -> Template catalog -> Assets. Built in a cloud session with no emulator: only the Gradle checks and a JVM harness (39 checks: trim order, use refresh, in-use protection, missing and orphan files, the stall rule). Needs a debug or benchmark build with a Supabase catalog that has at least 8 template rows with hosted files (the three fixture templates are local and never download). Hand-check builds trim at 24 MB, not 500 MB (`handCheckModule`); the release build trims at 500 MB.

Files are in `files/templates/<template id>/`. List them with `adb shell run-as app.memix ls -l files/templates/*` (debug build; the benchmark build is not debuggable, so use Device Explorer or compare free space).

### Done when: after opening templates past the limit, the oldest unused files go and the total stays under it
1. Open templates one after the other on the Template screen (each starts its download as soon as it shows) until the total under `files/templates/` passes 24 MB. Expect: the folder of the template opened first is gone (or its files), the newest are there, the total is at most 24 MB.
2. Open an early template again before the limit is passed, then go past it: the one you opened again stays, the next oldest goes (a use refreshes the order).
3. Open Template A, fill its slots and tap Open in editor while other downloads run, then keep opening other templates: the draft from A opens and plays, and survives A's cache files being trimmed later (delete A's folder by hand with `rm -r` and reopen the draft: it still plays).
4. Open a template whose files were trimmed: the button shows "Getting the template..." and the files come back; nothing is shown to the user about the trim.
5. Delete one file by hand (`run-as app.memix rm files/templates/<id>/<file>`) and open that template: it downloads again; opening other templates afterwards does not remove more than the limit needs.
6. Update-from-older-build check (needs an install of an earlier build with some downloaded templates): install this build over it; after the first Template screen the old files are kept while under the limit; once past the limit the old ones go first.
7. Force-stop the app during a download and reopen the Template screen: no `.part` file is left in `files/templates/`.

### Done when: a download held with no data fails within about 20 s with the retry toast
8. Open a template that downloads, then block data in a way that keeps the connection open (airplane mode on after the request started, or `adb shell svc wifi disable` mid-download; best: a proxy that accepts and sends nothing). Expect: the button keeps its busy look, then about 20 s after the last byte the retry toast shows (no automatic retry); Open in editor works once the network is back and the toast's Try again is tapped. Nothing waits for the 2 minute request timeout.
9. A slow but steady download (throttle to ~50 KB/s) is not cut: bytes keep arriving, so the stall rule never fires.
10. Back out of the Template screen mid-download: no toast, no row for the half file (`.part` files are removed at the next launch).

### Memory and smoothness (benchmark build, name the device)
11. Opening the Template screen with 100 downloaded files: no visible lag from the launch sweep (it runs on the I/O thread); `adb shell dumpsys gfxinfo` janky frames under 5% while the first screen opens. The benchmark build trims at 24 MB, so its trim cost is not representative of release (500 MB).

### Known limits
- A stall is not retried by itself (an ordinary network error is, twice); the user's Try again is the retry. The sound downloads keep their own rule (15 s, retried twice).
- The sweep runs when the first template files are asked for (the `TemplateAssets` singleton), not at app start, so a phone that never opens Templates never trims; the files only grow when Templates are opened.
- If a trim takes a template's files after its screen showed Ready, Open in editor fetches them again once (a short wait); only a failed second fetch shows the existing error.
- The hand-check builds trim at 24 MB; the benchmark build is one of them, so offline templates there are fewer than in a release build.
