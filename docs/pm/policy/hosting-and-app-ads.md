# Hosting note and app-ads.txt (P6-04a)

PM draft, 15 Dec 2026, for the backend engineer (static pages) and the owner (P6-04b). Decision 1A (recommended, open): one domain on Cloudflare, the pages on Cloudflare Pages, `media.` for R2 (P6-07b). Decision 3A (recommended, open): `support@` the domain, forwarded by Cloudflare Email Routing.

## Pages

| Path on the domain | Source | Notes |
| --- | --- | --- |
| `/privacy` | `docs/pm/policy/privacy-policy.md` | https only (the app accepts only an `https://` URL); the address goes into Remote Config `privacy_policy_url`, Play Console (App content, Privacy policy) and the AdMob GDPR message |
| `/support` | `docs/pm/policy/support.md` | linked from the Play listing's contact details |
| `/app-ads.txt` | below | must be at the root of the domain entered as the developer **Website** in Play Console |

Plain static HTML, no cookies, no analytics or trackers on the site (otherwise the site itself needs its own cookie notice). English only for the closed test; the four translations come with P5-06b, before the production rollout (P6-06). The backend engineer moves these sources to the place the site is built from.

## app-ads.txt

One line, with the owner's AdMob publisher ID (AdMob, Settings, Account information) in place of the placeholder:

```
google.com, pub-0000000000000000, DIRECT, f08c47fec0942fa0
```

`f08c47fec0942fa0` is Google's published certification ID for AdMob lines (unverified here: Google's help page can't be read from the cloud session; AdMob shows the exact line under Apps, app-ads.txt). The publisher ID is not a secret but is account config, so it is filled in on the owner's machine at publish time and not committed with a real value.

## Owner steps (P6-04b)

1. Domain and hosting (decision 1A), support address (decision 3A).
2. Fill the placeholders: effective date, legal or trading name, support address, retention periods, the Supabase project's hosting region, Firebase Analytics data retention as set in the Firebase console.
3. Read Google's data-disclosure pages for Firebase Analytics, Crashlytics, Remote Config, Google Mobile Ads, UMP and ML Kit on the Mac; fix or confirm every "(unverified)" line; remove the marks.
4. The legal check (decision 2), then publish.
5. Set Remote Config `privacy_policy_url`, the Play Console privacy policy URL and website, and the AdMob GDPR message.
