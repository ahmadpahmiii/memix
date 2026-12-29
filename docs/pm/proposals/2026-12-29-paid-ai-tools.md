# The CapCut tools that need a paid server

**Date:** 29 Dec 2026 · **Author:** builder, for the owner · **Status:** Proposed. The two tickets of option A are built already (they cost nothing and break no rule); B and C wait for your word

You asked for every CapCut feature. Everything that can run on the phone is built, also a voice that reads your text aloud (L-57), which is switched off until its terms are settled. This page is about the rest: AI pictures, AI video and talking avatars, dubbing, and drafts in the cloud.

## Problem

These four need a server. That costs money each time somebody taps, and it breaks rules we wrote down: everything renders on the phone, no uploads of the user's photos and videos, no accounts, ads only.

## What it would cost

Prices read or searched on 29 Dec 2026. The examples use the goal in the PRD, 5,000 people a day. How many of them would use a tool is our guess.

| Tool | Price | Example | Per month |
| --- | --- | --- | --- |
| Picture from words, cheap model | [about $0.0012 a picture; about 95 a day are free](https://developers.cloudflare.com/workers-ai/platform/pricing/) | 1,000 people make 3 a day | about $100 |
| Picture from words, Nano Banana 2 | [about $0.067 a picture](https://ai.google.dev/gemini-api/docs/pricing) | the same | about $6,000. Its terms also want an 18+ app; ours is 13+ |
| AI video | [$0.05 a second at 720p](https://the-decoder.com/?p=33867), the cheapest Google model | 100 people make one of 8 seconds a day | about $1,200 |
| Dubbing | [$0.33 to $2.20 a minute](https://elevenlabs.io/pricing/api), per language | 100 people dub one minute a day | $1,000 to $6,600 |
| Drafts in the cloud | [$0.015 for each GB a month, 10 GB free, no charge for downloads](https://developers.cloudflare.com/r2/pricing) | 5,000 people with 600 MB each | about $45 |

**What an ad brings in.** One rewarded ad earns roughly [$0.003 in Latin America, $0.008 in Asia and $0.014 or more in the US](https://blog.playio.co/mobile-game-ecpm-benchmarks-2026) (game apps, one source). So one ad pays for several cheap pictures. One AI video of 8 seconds costs as much as 50 to 120 ads. Ads can't carry video or dubbing; only a subscription can.

## Considerations

- **Rules.** A picture from words sends only the words, no photo. AI edits of a photo, dubbing and cloud drafts send the user's own media.
- **Google Play** wants a [report button in every app that makes pictures, video or voices with AI](https://support.google.com/googleplay/android-developer/answer/14094294?hl=en), and the maker of the app must keep bad results out. With users from 13 years on, that is the biggest risk: somebody will type things we don't want to see, and the store can remove the app.
- **A server can be abused.** The key can't be in the app, so we need our own small server with a limit for each phone, and somebody who looks at it.
- **Drafts in the cloud** also need accounts, a way to delete the account, and a new privacy policy.
- **Launch.** Nothing built since Phase 3 has been checked on a real phone. A server adds one more thing that can go wrong.

## Suggested fixes

**A. Do the same jobs on the phone, and leave the server out (recommended).**
- Sharper and bigger photos: on the phone (L-69, built).
- Instead of cloud drafts: save a draft as one file, put it in your own Google Drive or send it to another phone, and open it there (L-70, built).
- Instead of paid dubbing: captions, translation and a voice that reads them, all on the phone (read aloud, L-57, once you switch it on).
- AI pictures, AI video and avatars stay out.
- Costs nothing, breaks no rule.

**B. A, plus pictures from words after launch.** The cheap model behind our own small server, a few a day for each phone, a word filter, a report button, one line that says the words go to a server. About $0 to $100 a month and one large ticket. Needs your yes to a fourth exception to "no cloud".

**C. Everything, with a subscription.** AI video, avatars, dubbing and cloud drafts too. Needs accounts, payments, a server that holds people's videos, and real money before the first subscriber pays. Memix would no longer be the free one.

**Recommendation: A now.** It covers what people do with these tools, except inventing pictures and video. If you want that too, B is the small step, and it is easy to add after launch.

## Impact

A added two tickets (L-69, L-70), both built, and moves nothing else. B adds one large ticket after launch and changes one rule in CLAUDE.md. C changes the product: money, accounts, privacy and the launch date.
