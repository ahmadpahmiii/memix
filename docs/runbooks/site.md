# Runbook: publish the policy and support pages on Cloudflare Pages (P6-04b)

Owner steps. P6-04a built the pages; nothing is deployed. The site is plain HTML and CSS in `site/`, generated from the PM's Markdown in `docs/pm/policy/` by `scripts/site/build_site.py` (Python 3.9+, standard library only). It has no scripts, cookies, trackers, external fonts or CDN, so it needs no cookie notice of its own.

| Address | File | Used by |
| --- | --- | --- |
| `/` | `site/index.html` | the developer website entered in Play Console |
| `/privacy` | `site/privacy.html` | Remote Config `privacy_policy_url`, Play Console privacy policy, AdMob GDPR message |
| `/support` | `site/support.html` | Play listing contact details |
| `/app-ads.txt` | `site/app-ads.txt` | AdMob (app-ads.txt crawler) |
| any other path | `site/404.html` | Cloudflare Pages serves it automatically |

Cloudflare Pages answers `/privacy` from `privacy.html` directly (no redirect to a folder). The app accepts only an `https://` address, and Pages is https only.

## 1. Before publishing: fill the placeholders
Every `[SQUARE BRACKET]` item and every `(unverified ...)` mark in `docs/pm/policy/*.md` shows as an orange box on the page; none are filled in the repo. Follow the owner steps in `docs/pm/policy/hosting-and-app-ads.md` (effective date, legal name, support address, retention periods, hosting region, Google disclosure checks, the legal check, decision 2). Edit the Markdown, not the HTML. In `app-ads.txt` the publisher ID is `pub-0000000000000000` in the repo; fill it at build time and do not commit it.

```
python3 scripts/site/build_site.py --publisher-id pub-<your 16 digits> --check-publish
```

`--check-publish` exits 1 and lists every placeholder still left (in the HTML and the publisher ID). Publish only when it exits 0. Open `site/privacy.html` and `site/support.html` in a browser on a phone-width window and read them once.

## 2. Hosting (decision 1A: one domain on Cloudflare)
Two ways; pick one.

**A. Upload the folder (simplest, no repo link).** Cloudflare dashboard, Workers & Pages, Create, Pages, Upload assets. Name the project `memix-site`, upload the **contents** of `site/` (built with your publisher ID, see step 1), deploy. Because the folder now holds your real publisher ID, build into a folder outside the repo: `--out ~/memix-site-publish`, and upload that.

**B. Connect the repo.** Pages, Connect to Git, this repository, production branch `main`. Framework preset none, build command `python3 scripts/site/build_site.py`, output directory `site`. This builds with the placeholder ID, so `app-ads.txt` would carry `pub-0000000000000000`: use A for the first publish, or commit the real ID in `docs/pm/policy/hosting-and-app-ads.md` (a publisher ID is not a secret, but the PM note says it is filled in on the owner's machine; owner's call). Cloudflare's build image needs Python; if it is missing, set the build command to nothing and commit the built `site/` instead.

## 3. Custom domain
Pages project, Custom domains, Set up a domain: the root domain from decision 1A (for example `<domain>`, not `media.<domain>`, which belongs to R2, see `r2-move.md`). The zone must be on Cloudflare; the dashboard adds the DNS record and certificate. Wait until the status is Active. The `*.pages.dev` address also works for a check; leave it out of every store form.

**app-ads.txt must be at the root of the domain that is entered as the developer Website in Play Console** (and the same domain that is on the store listing), so `https://<domain>/app-ads.txt` has to answer 200 with the line. If the Website in Play is `www.<domain>`, serve the file there too, or enter the root. AdMob then takes up to a day or more to see it (AdMob, Apps, app-ads.txt, shows the status).

## 4. Check after publishing
```
curl -sI https://<domain>/privacy | head -1        # 200
curl -sI https://<domain>/support | head -1        # 200
curl -s  https://<domain>/app-ads.txt              # google.com, pub-<yours>, DIRECT, f08c47fec0942fa0
curl -sI https://<domain>/nothing | head -1        # 404
```
Then set Remote Config `privacy_policy_url` to `https://<domain>/privacy` (the About sheet shows the policy row), the privacy policy URL and Website in Play Console, and the AdMob GDPR message. Cloudflare Web Analytics is off by default for Pages: leave it off (a tracker would need a notice in the policy).

## 5. Update later
Edit the Markdown in `docs/pm/policy/`, run the build command of step 1, re-upload (A) or push (B), and re-run the checks. Change the "Effective date" with every policy change. Translations arrive with P5-06b before the production rollout; the generator is English-only until then (a page per language is a small change to `PAGES`).
