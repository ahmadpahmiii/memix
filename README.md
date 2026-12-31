<p align="center">
  <img src="docs/readme/hero.svg" width="100%" alt="Memix. Make the meme, land the sound. A playhead runs over a timeline, and each time it reaches a meme sound the cat in the preview changes: smug, shocked, then crying with a thumb up.">
</p>

<p align="center">
  <a href="https://github.com/ahmadpahmiii/memix/actions/workflows/ci.yml"><img src="https://github.com/ahmadpahmiii/memix/actions/workflows/ci.yml/badge.svg?branch=main" alt="CI status"></a>
  <img src="https://img.shields.io/badge/Kotlin-Multiplatform-2BB3F3?labelColor=1B1B1B" alt="Kotlin Multiplatform">
  <img src="https://img.shields.io/badge/Android%2010%2B-first%2C%20iOS%20next-3DAE79?labelColor=1B1B1B" alt="Android 10 and newer first, iOS next">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-AA84EB?labelColor=1B1B1B" alt="License: GPL-3.0"></a>
  <a href="CONTRIBUTING.md"><img src="https://img.shields.io/badge/contributors-welcome-E78E40?labelColor=1B1B1B" alt="Contributors welcome"></a>
</p>

<p align="center">
  <b>English</b> · <a href="README.id.md">Bahasa Indonesia</a>
</p>

The joke is only as good as the sound that lands on it. **Memix is a meme maker built around that moment:** a video editor and a photo editor, with a library of licensed meme sounds never more than two taps from your timeline.

It runs on your phone, needs no account to make memes, and speaks English, Indonesian, Spanish, Portuguese and Hindi.

> **Where it stands:** not in the app stores yet. The Android app is built; next come checks on real phones, then a closed test in Indonesia. The iOS code compiles in CI and still has to be tried on an iPhone. This is the best time to come and break things.

## Pick your character

<table>
  <tr>
    <td align="center" valign="top" width="25%"><img src="docs/readme/cast/capy-chill.svg" width="150" alt="A calm capybara with an orange on its head"><br><b>I just like memes</b><br><a href="#what-you-can-make">See what it makes</a></td>
    <td align="center" valign="top" width="25%"><img src="docs/readme/cast/cat-yes.svg" width="150" alt="A happy cat with a thumb up"><br><b>I write Kotlin</b><br><a href="#run-it">Run it</a></td>
    <td align="center" valign="top" width="25%"><img src="docs/readme/cast/duck-panic.svg" width="150" alt="A panicking duck"><br><b>I break things</b><br><a href="docs/qa/2026-12-30-full-app-test-list.md">438 checks to try</a></td>
    <td align="center" valign="top" width="25%"><img src="docs/readme/cast/frog-happy.svg" width="150" alt="A frog with both hands up"><br><b>I speak id, es, pt or hi</b><br><a href="CONTRIBUTING.md#translations">Fix our words</a></td>
  </tr>
  <tr>
    <td align="center" valign="top"><img src="docs/readme/cast/dog-happy.svg" width="150" alt="A grinning dog"><br><b>I design</b><br><a href="docs/DESIGN_SYSTEM.md">Open the design system</a></td>
    <td align="center" valign="top"><img src="docs/readme/cast/hen-mock.svg" width="150" alt="A mocking hen"><br><b>I make noises</b><br><a href="CONTRIBUTING.md#sounds-and-templates">Bring us a sound</a></td>
    <td align="center" valign="top"><img src="docs/readme/cast/hen-strong.svg" width="150" alt="A very muscular hen"><br><b>I do video and shaders</b><br><a href="docs/TECHNICAL_DESIGN.md#video-engine">Meet the engine</a></td>
    <td align="center" valign="top"><img src="docs/readme/cast/cat-calm.svg" width="150" alt="A gray cat with a cup of coffee"><br><b>I read the docs first</b><br><a href="#how-its-built">How it's built</a></td>
  </tr>
</table>

<sub>The whole cast is ours, drawn in code in <a href="content/ready-templates/art.mjs"><code>art.mjs</code></a>. You'll meet them again in the templates.</sub>

## What you can make

<p align="center">
  <img src="docs/readme/screens.webp" width="100%" alt="Four Memix screens: Home with Video meme and Photo meme cards, Templates with cat and duck memes, the video editor with its timeline, and the Meme sounds list">
</p>

<sub>Drawn by the app's real Compose code, with sample content.</sub>

| You want to | Memix gives you |
| --- | --- |
| **Hit the exact frame** | Meme sounds that drop at the playhead, or a sound and a zoom punch together in one tap |
| **Start from a joke** | 37 ready templates in five languages. They work offline, and every word and picture can be changed |
| **Cut a video** | A multi-track timeline with speed curves, keyframes, green screen, 50 effects and 32 transitions |
| **Caption a photo** | Top and bottom text, caption bar, panels, demotivational frames and speech bubbles |
| **Remove a background** | People, pets and objects in photos, and people in videos, on the phone itself |
| **Turn a photo into a video** | One tap: the layers come along and the sound picker opens |

Some newer tools are in the code but hidden until they've [passed on a real phone](docs/runbooks/tool-visibility.md).

### What we promise

- **Your photos and videos stay on your phone.** Editing, background removal and export all happen there.
- **Every editing tool is free.** Ads pay for Memix, and they never show inside an editor or during an export.
- **Every sound has a recorded license.** So do the templates, stickers and fonts. Nothing is ripped from YouTube.

## Run it

You need JDK 21 and the Android SDK. No keys and no accounts: without them the app uses the sounds and templates that ship inside it.

```bash
git clone https://github.com/ahmadpahmiii/memix.git && cd memix
```

```bash
cp androidApp/google-services.ci.json androidApp/google-services.json
```

```bash
./gradlew :androidApp:installDebug
```

The second line puts a placeholder Firebase config in place; git ignores the copy. The third needs a phone or an emulator with Android 10 or newer. If Gradle can't find your SDK, open the project in Android Studio once, or put `sdk.dir=/path/to/sdk` in `local.properties`.

## How it's built

One Kotlin codebase holds the interface, the rules and the data. Only the heavy media work is written once per platform, behind interfaces the shared code owns.

```mermaid
flowchart LR
  F["Features<br/>Compose screens, ViewModels"] --> D["Domain<br/>use cases, interfaces"]
  D --> M["Model<br/>Project, Track, Clip, Layer"]
  R["Data<br/>Supabase, SQLDelight"] --> D
  E["Engines<br/>video, photo, segmentation"] -. implement .-> D
  E --- A["Android<br/>Media3, ML Kit, MediaPipe"]
  E --- I["iOS<br/>AVFoundation, Core Image, Vision"]
```

A few choices that make the code fun to read:

- **A project never changes.** Every edit returns a new `Project`, which is what makes 100 steps of undo simple.
- **Time is microseconds, everywhere.** Clips sit at a time, never at an index.
- **Effects are descriptions, not code.** An id and its parameters live in the shared model, and each platform's engine draws the same description.
- **The GIF encoder is our own**, in plain Kotlin. No FFmpeg inside the app.

| Folder | What's inside |
| --- | --- |
| [`feature/`](feature) | One module per screen or flow: editors, sounds, templates, drafts, export |
| [`core/`](core) | Model, domain, data, design system, shared UI |
| [`engine/`](engine) | Video, photo, segmentation and animation engines |
| [`platform/`](platform) | Ads, sharing, pickers and other phone services |
| [`supabase/`](supabase) | Database migrations, access rules and edge functions |
| [`content/`](content) | Templates, stickers and sounds, with their licenses |
| [`docs/`](docs) | [Product](docs/PRD.md), [technical design](docs/TECHNICAL_DESIGN.md), [tickets](docs/TICKETS.md), [design system](docs/DESIGN_SYSTEM.md) |

Memix is made by one developer. Codex and Claude Code share the [repository rules](AGENTS.md) and [skills and migration guide](docs/agents/migration.md).

## Come and help

**Most useful right now:** trying Memix on a real phone, fixing [known bugs](docs/qa/bugs.md), correcting translations, and making it easier to use with a screen reader or large text.

**Please wait with:** new features and tools. We've paused them until the closed test has run. Ideas are still welcome as [issues](https://github.com/ahmadpahmiii/memix/issues).

You don't have to write code. A clear bug report, or "nobody in Mexico says it like that", helps just as much. [`CONTRIBUTING.md`](CONTRIBUTING.md) takes you from here to your first pull request.

## License

Memix is free software under the [GNU General Public License, version 3](LICENSE). You can use, study, change and share it. If you share a version of your own, share its source code too, under the same license. [Two added permissions](GPL-EXCEPTION.md) let the app ship with Google's SDKs and through app stores.

Bundled fonts, sounds and libraries keep their own licenses.
