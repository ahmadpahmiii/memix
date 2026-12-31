# Contributing to Memix

Thanks for being here. Write to us in English or Indonesian, whichever is easier. *Boleh pakai bahasa Indonesia.*

## Ways to help

| You have | Do this |
| --- | --- |
| 10 minutes and an Android phone | Run a few checks from the [test list](docs/qa/2026-12-30-full-app-test-list.md) and report what failed |
| Another language | Read the app's words in Indonesian, Spanish, Portuguese or Hindi and correct what sounds odd |
| Some Kotlin | Pick an open bug from [`docs/qa/bugs.md`](docs/qa/bugs.md). S4 bugs are the smallest |
| An iPhone and a Mac | Try the iOS app. It compiles, but it hasn't been run on a phone yet |
| A new idea | Open an issue. New features wait until the closed test has run, so please don't build one yet |

For anything bigger than a small fix, open an [issue](https://github.com/ahmadpahmiii/memix/issues) first so nobody does the same work twice.

## Report a bug

Tell us four things: what you did, what you expected, what happened, and your phone model with its Android version. A screen recording is worth a page of text. Remove anything private from it first.

**Found a security problem, or a key in the code?** Don't post the details. Open an issue that only says you found one, and we'll arrange a private way to talk.

## Your first pull request

1. Fork the repository and [run the app](README.md#run-it).
2. Turn on the secret check, once per clone:

   ```bash
   git config core.hooksPath .githooks
   ```
3. Make a branch from `main` and keep it to one change.
4. Before you push, run the main checks from CI:

   ```bash
   ./gradlew :androidApp:assembleDebug lint :core:data:testAndroidHostTest
   ```

   If you touched shared or iOS code, also run this (it works on Linux, too):

   ```bash
   ./gradlew :composeApp:compileKotlinIosSimulatorArm64
   ```
5. Try the change by hand on a phone or an emulator.
6. Open the pull request against `main`. Say what changed, what you checked and on which phone. Add screenshots if the screen looks different.

## House rules for code

- **Features call use cases only,** never a repository, engine or SDK. Platform code lives in `androidMain` and `iosMain` of `engine/` and `platform/`.
- **Time is microseconds** (`Long`). `Project` is immutable.
- **Colors, sizes and fonts come from `MemixTheme`,** never typed into a screen. See the [design system](docs/DESIGN_SYSTEM.md).
- **Every word people see is a string resource in all five languages.** The build fails if one is missing.
- **No FFmpeg, and no GPL or LGPL library,** in the app. Memix's own code is GPL, but a library from someone else under those terms would clash with the app stores and with the Google SDKs we use.
- **No new automated tests.** That's on purpose: we check by hand and write down what we checked. The only two we keep make sure that old drafts still open and that random edits leave a valid draft.

The full set, with the reasons, is in [`CLAUDE.md`](CLAUDE.md) and [`docs/TECHNICAL_DESIGN.md`](docs/TECHNICAL_DESIGN.md).

## Translations

The words live in `strings.xml` files under `composeResources/values`, with `-id`, `-es`, `-pt` and `-hi` next to them. Read the [glossary](docs/ux/localization/GLOSSARY.md) and the [tone guide](docs/ux/localization/TONE.md) first: they say which word we use for "layer", "sticker" and the rest.

Keep placeholders such as `%1$s` exactly as they are, then check your work:

```bash
./gradlew checkTranslations
```

No Android setup? Open an issue with the old text, your text and why it's better. That's enough.

## Sounds and templates

We'd love your own recordings and drawings. Open an issue before you send files, and tell us:

- **who made it,** and when it isn't you, a link to the source;
- **its license.** We take your own work, CC0, and CC BY with a credit.

We can't take clips from films, songs, games, TV or YouTube, however famous the meme is. Every item in Memix has its license on record.

## The license of this repository

Memix is under the [GNU GPL, version 3](LICENSE), with [two added permissions](GPL-EXCEPTION.md): the app may ship with Google's SDKs and through app stores. By opening a pull request you agree that your contribution comes in under the same license with the same permissions. Only send work you made yourself or are allowed to share that way.
