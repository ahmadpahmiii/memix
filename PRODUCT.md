# Product

<!-- impeccable:product-schema 1 -->

<!-- Read by the Impeccable design skill. A short map, not a second spec: docs/PRD.md is the source of truth and wins wherever the two differ.
     Every fact below comes from docs/PRD.md, docs/DESIGN_SYSTEM.md or CLAUDE.md; nothing here was asked of the owner separately. -->

## Platform

adaptive

One Compose Multiplatform interface with Memix's own components on both systems. Android ships first (it was planned for 7 March 2027; the date moves, owner, 29 Dec 2026), iOS follows from the same code.

## Users

TikTok and Reels creators, 16 or older, anywhere in the world. First market: Indonesia, people who post memes several times a week. Second: people making quick memes for group chats. They bring their own photos and videos and want a finished meme in under a minute.

## Product Purpose

The fastest way to make a photo or video meme with the right sound. Success is 5,000 daily active users by month 3 after the Android launch.

## Positioning

Two editors (video and photo) around a large, licensed, regional meme-sound library: any sound is at most two taps from the timeline and lands at the playhead.

## Capabilities and Constraints

- Editing, background removal and export run on the phone. No cloud rendering, and no account to make memes. Nothing is uploaded, except what someone chooses to share with others; posting a meme and sharing a template need a Google sign-in (L-76).
- Ads only, never inside an editor or during an export. Every editing feature is free.
- Every sound, template, sticker and font has a recorded license.
- Five languages: English, Indonesian, Spanish, Portuguese, Hindi.
- Phones 360 to 430 dp wide.

## Brand Commitments

The look is fixed by the owner: "neutral chrome, one blue" (`docs/DESIGN_SYSTEM.md`, `design/tokens.json`). Dark only, untinted grays, one sky-blue accent, white for selection, no gradients, no hard shadows. Anton, Space Grotesk, Space Mono, and Teko for Hindi display text. Memix has its own icon set. Refine inside this; don't replace it.

## Evidence on Hand

Not launched yet: there are no users, reviews, ratings or usage numbers to quote. Don't invent any.

## Product Principles

1. Sound first.
2. Fast path, deep tools.
3. The user's meme is the most colorful thing on screen.
4. Free core.
5. Legal by default.
6. On the phone.

## Accessibility & Inclusion

WCAG 2.2 AA contrast, 48 dp touch targets, spoken names for every control, reduce motion honored, layouts that hold at 200% font. Per-screen rules are in `docs/ux/specs/`.
