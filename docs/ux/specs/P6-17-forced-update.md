# P6-17 · Forced update

Owner, 30 Dec 2026, P0: the app isn't stable yet, so when a new version is out, old ones must update. The number that decides is in Remote Config: `docs/runbooks/force-update.md`.

**Done when:** a version below the number shows only this screen, by itself; a version at or above it never does; an open edit or a running export is never cut off.

## The screen
It stands in the place of the tabs, bottom nav included. In the middle, top to bottom (`EmptyState`):

1. Title, `display-xl`: "New version" (short on purpose: at 200% font on a 320 dp phone a longer one breaks inside a word in Spanish and Portuguese)
2. Body: "Update Memix to keep using it. It has important fixes, and your drafts stay on this phone."
3. Primary button: **Update now**. Opens Memix's page on Google Play.

No close button and no "Later": it is a forced update. Back leaves the app. At a large font size the screen scrolls. TalkBack reads the title when the screen comes up.

## When it shows
| Moment | What happens |
| --- | --- |
| Memix starts, and the phone already knows the number | At once, also without internet |
| Memix comes to the front | The phone asks Remote Config again (at most once an hour) and shows the screen when the number went up |
| The user is in an editor, an export or any other full screen | Nothing changes there; the screen is what they find when they go back |
| Another app shares a photo to Memix | It waits; Memix opens on the update screen |
| No number, a typo, or no internet on a first start | Memix works as usual |

## Not part of it
A reminder that can be closed, a list of what's new, and iPhone (there is no App Store page yet; `IosFirebase.kt` says what to add).
