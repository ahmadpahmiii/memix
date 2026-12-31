# L-76 · Sign in with Google before posting a meme or sharing a template

Owner, 31 Dec 2026: "people who want to post template or post at meme hub should login first but the other features not require to login", "so we can log it which user has post that thing", "before login make sure the age". This replaces "no accounts" for exactly these two things.

## What it is for, and what it can't do

| Wish | Answer |
| --- | --- |
| Know who sent something that is reported | **Yes.** One line per post and template in `sent_log`, for the owner only (`docs/runbooks/sign-in.md`) |
| Stop somebody who posts bad things | **Better than before:** a block follows the account to a new phone, and deleting the posts or the account doesn't lift it |
| Let Google check the age | **No.** Google's sign-in carries no age, birthday or age group. Our own question stays the check |
| Settle the law for social features | **No.** Accounts bring Memix further into Indonesia's rule for under-16s (PP Tunas), which asks services to check age and to switch off accounts of younger people. Memix is for 16 and older (owner, 31 Dec 2026), which takes the younger group out of the audience, not out of that rule. P6-12, the lawyer, says what is still needed |

**What Google could add later:** a separate permission (`profile.agerange.read`, People API) answers only "under 18", "18 to 20", "21 or older" or nothing. It can prove 18, never 13 or 16. It needs one more consent window. Google Play's Age Signals is only for places whose law asks for it; its page doesn't name Indonesia. Neither is built. The owner decided on 31 Dec 2026: Memix is for 16 and older, our own question stays, and the stores get the age when the app is published.

## Where it stands

In front of **Post to Memix** and **Share as a template**, as a full page in place of the form. Once done, both open without a question. Sharing a sound or a sticker, reacting, commenting, looking, and every editor work without it.

## The page

`canvas`, a top bar with Back and "Sign in", then one of three:

1. **The year.** "What year were you born?" (`title-l`), one line, the number field and Continue: the same question as in the hub (`AgeQuestion`, now in `:core:ui`), asked once for both. Only the first year somebody may take part in is stored, on the phone.
2. **Too young** (turns 17 later than this year): "Not yet", what still works, Done. No Google, no account.
3. **Sign in.** Title, why, what we keep and who sees it, then **Continue with Google** over the full width, and the privacy policy when there is one.

| State of 3 | What shows |
| --- | --- |
| Google's window is open, or we ask our server | The button reads "Signing in…" and can't be tapped |
| Closed by the person | Nothing |
| Offline, failed, no Google account on the phone, not possible on this phone | One line under the button, read out by a screen reader |

**A session that ends while a form is open** brings page 3 back in the form's place; after it the form is as it was, with its text.

## The button

Google's rules, not ours ([branding](https://developers.google.com/identity/branding-guidelines)): the neutral look (`google`, `on-google`), Google's own logo file at 20 dp with 12 dp before and 10 dp after it, never recolored, and one of its three texts. Three differences: our corner (`radius-md`; Google's own buttons come with 4 dp or round ends), our height (`touch-target`, theirs is 40 dp), and the phone's own font, because Google Sans isn't in the app. `GoogleButton` in `:core:designsystem`; nothing else uses these colors.

## Your account

About shows a row "Your account" with the address, only while somebody is signed in. The page: who is signed in, the username and photo while the hub is open (L-77), **Sign out**, **Delete account**. Deleting asks first, in a sheet that says what goes and what stays. If the server doesn't know the session any more, the page says that it can't tell whether the account is gone, and how to check.

## Copy

`feature/account` strings, all five languages. `account_google` must stay a translation of "Continue with Google". Changed: "Nobody sees who sent it" under a template now says "Other people don't see who sent it", because we do.

## Data

- The phone keeps the session in a file of its own (`memix_account`), which no backup and no move to a new phone takes along. Not in logs, crash reports or statistics.
- The server: Supabase Auth keeps the address, name and picture of the Google account; `sent_log` who sent what. No new event in the statistics.

## iPhone

Not there yet: the page says that signing in doesn't work. Apple asks for Sign in with Apple next to Google (guideline 4.8), so both come with the hub on iPhone.

Pictures of the built screens: `docs/ux/reviews/L-76/`.
