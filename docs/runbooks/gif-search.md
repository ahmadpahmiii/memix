# Switching on GIF search (L-34)

The GIFs tab is built and hidden. It shows once Firebase Remote Config has a value for `gif_search_key`. The service is [KLIPY](https://docs.klipy.com): free, made for apps, with a safe-content filter that Memix always sets to its strictest step.

**Why it isn't on yet.** KLIPY's rules let an app show its stickers in a search. They say nothing clear about what Memix also does: put a sticker into a picture or video that the user saves and posts, and keep a copy of it in the draft on the phone. Its [integration rules](https://docs.klipy.com/integration-requirements) refuse copies "unless KLIPY has approved a different delivery method in writing". So ask first, in writing, and keep the answer.

## Steps (owner)

1. **Send the email below** to `developers@klipy.com`. Save the answer as a PDF in `content/licenses/` (`klipy-approval.pdf`). A no, or no answer: leave the tab off; nothing else in the app needs it.
2. **Get a key:** partner.klipy.com → API Keys → create the platform "Memix". A new key is in testing mode (100 requests an hour), enough for one phone. Ask there for production access before the launch.
3. In the partner panel, block what Memix doesn't want (**Manage content**: words and searches, for example names of drugs or weapons). The strict filter is already on.
4. **Privacy first:** publish the new privacy policy (§2.3 is about KLIPY) and send the store forms again (`docs/pm/policy/play-forms.md`, F10).
5. Firebase console → Remote Config → add `gif_search_key` with the key, publish. The tab is there at the next start of the app. To switch it off again, empty the value.
6. Do the phone checks in `docs/ux/specs/L-29-stickers-that-move.md` → L-34.

The key isn't a secret: every phone gets it, as with every app that uses such a service. Don't put it in the repo all the same (`docs/CREDENTIALS.md`). If someone misuses it, make a new one in the panel and change the value in Remote Config; no app update is needed.

## The email

> **Subject:** Permission to use KLIPY stickers inside memes people make and export
>
> Hello,
>
> I'm building Memix, a free meme maker for Android and iOS (paid for by ads). I'd like to add your Sticker API to it: a separate tab with "Search KLIPY", your results in your order, requests straight from the user's phone, the content filter on "high", and your report and share calls.
>
> Your documentation covers showing stickers in a search. Memix also does two things I'd like your written permission for:
>
> 1. When a user taps a sticker, it becomes part of the photo or video they are editing. They then save that picture or video and may post it on Instagram, TikTok, WhatsApp and so on.
> 2. So that the user can go on editing later, also offline, the app keeps a copy of that one sticker file inside the draft on the user's own phone. Nothing is copied to a server of ours, and search results aren't kept.
>
> Is that allowed with your API? If it is, is there anything you want in return, such as a mark in the exported video, a limit, or a cost?
>
> Thank you,
> [NAME]
