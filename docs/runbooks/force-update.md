# Making old versions update (P6-17)

Memix reads one number from Firebase Remote Config: `min_version_android`. A version from Play with a **lower version code** shows only "New version", with a button to Google Play. No value means every version works.

## After each release (owner)

1. Upload the new version to Play and wait until it is really there: open Memix's Play page **on a tester's phone** and see "Update". In a staged rollout, wait for 100%.
2. Play Console → the release → copy its **version code** (a number like 524160, not the "0.3.0" name).
3. Firebase console → Remote Config → `min_version_android` (type Number) → that code → **Publish changes**.

Phones ask for new values when Memix comes to the front, at most once an hour. So a tester can go on with the old version for up to an hour; after that it shuts by itself, also without internet.

**Don't set it before step 1 is true.** A phone that can't get the new version yet would be stuck on the update screen.

## Letting people back in

Wrong number, or the new version is worse: set `min_version_android` lower (or `0`) and publish. Phones let people in again when Memix next comes to the front with internet, up to an hour after they last asked. Never set a number higher than the newest version in Play: nobody could pass it.

## Hand check on an emulator (debug or benchmark build)

Builds made on a computer all have version code 1 and are never asked to update, so your own testing isn't cut off. To see the screen:

1. In Remote Config set `min_version_android` to `3` and publish. It touches nobody: versions from Play have codes over 500,000.
2. Start the app as if it were version 2:

   ```bash
   adb shell am force-stop app.memix; adb shell am start -n app.memix/.android.MainActivity --el memix.versionCode 2
   ```

   The update screen shows within a second or two. Back leaves the app. **Update now** opens Google Play (an emulator without Play opens the browser).
3. Airplane mode, then step 2 again: the screen shows at once.
4. Start it with `--el memix.versionCode 3`, then from the launcher icon after a force-stop: the app opens as usual.
5. As version 2, but first open a draft, then put a debug build's app in the background and back: the editor stays; closing it shows the update screen.
6. The five languages and the largest font size: everything can be read, the button is reachable.

Not possible on a debug build: the update itself. Check that once with two builds in the internal testing track.
