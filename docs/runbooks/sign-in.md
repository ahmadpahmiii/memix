# Signing in with Google (L-76): what it does, and the owner's steps

Posting a meme to the hub and sharing a meme as a template need a Google account. Nothing else in Memix does. The age question always comes first.

**Google doesn't tell us an age.** Its sign-in proves who somebody is, not how old. So the age check is still our own question, "What year were you born?". More, and what else would be possible: `docs/ux/specs/L-76-sign-in.md`.

Community sharing and the hub are off in the first release (`community-flags.md`), so nobody can reach the sign-in there. Do these steps on a separate test project first, and on the live one only before you switch a flag on.

## 1. Google Cloud (once, about 20 minutes)

In the Google Cloud project that belongs to Firebase (console.cloud.google.com → Google Auth Platform):

1. **Branding:** app name Memix, the support address, the logo, the links to the home page, the privacy policy and the terms. **Audience:** External. **Data access:** add nothing; the sign-in asks only for name, address and picture.
2. **Clients → Create client → Web application.** Name it "Memix server". Its **client ID** is the one the app and Supabase need. It is public. The app and our code never use the client secret.
3. **Clients → Create client → Android**, package `app.memix`, one for each signature the app can carry, with its SHA-1:
   - your debug key: `./gradlew :androidApp:signingReport`
   - your upload key
   - **Google Play's own key** (Play Console → Test and release → App integrity → App signing). Without this one the sign-in works on your phone and fails for everybody who installs from Play.
4. Put the app in production ("Publish app"). While it is in testing, people you didn't list may not be able to sign in.

## 2. The app

`local.properties` on the Mac:

```
memix.google.webClientId=<the client ID of the Web client>
```

It ends in `.apps.googleusercontent.com`. Without it the app builds, and its sign-in says that it doesn't work yet.

## 3. The server (changes the live project: owner's go-ahead for each)

1. Supabase dashboard → Authentication → Sign In / Providers → **Google: on**, with the same Web client ID under Client IDs. Leave "Skip nonce checks" off. The app's way of signing in doesn't use the secret; if the page won't save without one, copy it from the Web client straight into that field and nowhere else (unverified: Supabase's docs don't say).
2. On the same page: **Email: off, Phone: off, anonymous sign-ins: off.** "Allow new users to sign up" stays on. Our functions refuse an account that didn't come through Google anyway; this keeps such accounts from being made at all.
3. Apply `supabase/migrations/20261231090000_accounts.sql` after the two of 30 December (`20261230220000_feature_flags.sql`, `20261230230000_publishing_rules.sql`). It adds the table `sent_log`, its triggers and functions, the tables for usernames and photos (`hub_people`, `hub_person_reports`; L-77), and a nightly job that clears lines after their 90 days (it turns the database extension `pg_cron` on), and replaces `add_hub_post` and `add_template_submission`. It deletes no data.
4. Right after it, because the old functions can't call the new ones (until then, posting and sharing a template answer "failed", nothing is lost):
   ```bash
   supabase functions deploy submit-template hub account
   # The first time, all five: supabase functions deploy submit-sound submit-template submit-sticker hub account
   ```

An app from before this change can't post or share a template any more: the server asks for an account that it doesn't know how to make. Nobody has such a build but you.

**The other way round too:** an app from after this change asks for the username next to every meme, so before step 3 its Memes tab says that it couldn't load, and nothing else is affected. In the live project the hub is still open for the owner's test (`docs/pm/STATUS.md`), so this shows in every new build until the three migrations are applied.

## 4. Checking it

On any computer with Postgres 16: `supabase/checks/run.sh` (also in CI).

After step 3, on the project (the first two must be refused):

```bash
U=https://<project>.supabase.co; K=<publishable key>
curl -s -w " %{http_code}\n" -X POST "$U/functions/v1/account" -H "apikey: $K" -F action=delete
curl -s -w " %{http_code}\n" -X POST "$U/functions/v1/account" -H "apikey: $K" -H "Authorization: Bearer $K" -F action=delete
curl -s "$U/rest/v1/sent_log?select=item" -H "apikey: $K"
```

In the SQL editor, `select jobname, schedule, active from cron.job;` shows `sent-log-clean`.

Wanted from the commands above: twice `{"result":"sign_in"} 401`, then an answer with "permission denied".

On a phone, with a test project whose flags are on:

- [ ] Share as a template, on a phone that wasn't asked yet: first the year. A year that is too young ends there: no Google window, and no account in the dashboard.
- [ ] An old enough year: "Continue with Google" opens Google's window. Close it: back on the page, no message. Choose an account: the form opens.
- [ ] Send it. `python3 scripts/media/accounts.py who <address>` shows the line, with the address of the Google account.
- [ ] Post to the hub: no sign-in again. Sounds, stickers, reactions and comments never ask.
- [ ] With the hub open, the first form after signing in asks for a username (L-77). Choose one and a photo, post, and say something under a meme. `python3 scripts/media/hub_posts.py review` asks about the person first; after a yes another phone shows both on the meme and on the comment. Change them in Your account: the old ones stay until your next yes.
- [ ] On the other phone: More → Report → "Their username or photo". `review` brings that person first.
- [ ] Aeroplane mode, then sign in: "You're offline".
- [ ] About → Your account: sign out, sign in again, delete the account. The memes, the username, the photo, the comments under it and the waiting template are gone, and so is the account in the dashboard. **Look at the function's log if this one fails:** deleting the Auth user with the new kind of secret key was only checked against a pretend server.
- [ ] A release build from Play's internal test signs in too (the third SHA-1 above, and the shrunk code).
- [ ] On a second phone set up from the first one's backup: signed out.

## Who sent it: looking somebody up

The table `sent_log` has one line for each post and each template: the account, its address, a fingerprint of the content, and when. Only the secret key reads it.

```bash
python3 scripts/media/accounts.py who <id of the post or template, an address, or a username in the hub>
```

- **Only for a reason:** a report, a question from the person, or an official request that the lawyer has read. Never out of curiosity, and never for somebody who only asks "who posted this about me?"; help them with the meme itself instead.
- A line goes with its post. Of something that was reported, hidden or refused it stays for **90 days** after the sender deletes it, also when they delete the account; a job clears it that night.
- A block from the hub (30 days after every third refused post) follows the account to a new phone, and to a new account with the same address.
- **Child abuse material:** look nothing up yourself and delete nothing; follow the lawyer's written steps.

## Deleting an account for somebody

In the app: About → Your account → Delete account. Google Play also asks for a way without the app: people write to the support address (`docs/pm/policy/support.md`). Answer within a few days:

1. The mail must come **from the address of the account**. If not, ask them to write from it.
2. ```bash
   python3 scripts/media/accounts.py delete <address>
   ```
   It shows what the account sent and asks before it deletes. If it stops with an error, run it again: nothing is lost.
3. Answer that it is done, and what stays (accepted templates without a name; lines of reported things for 90 days).

## Switching it off

Turn the flags of `community-flags.md` off: nobody can send anything, and nobody is asked to sign in. Leave the `account` function where it is: people must always be able to leave.
