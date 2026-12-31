# UX backlog

31 Dec 2026 · **the four decisions below are taken** (owner, 31 Dec 2026); UX-01, UX-02 and UX-03 are tickets now, **everything else is still a proposal** · evidence behind each `F-` number: [UX_AUDIT.md](UX_AUDIT.md)

The launch plan says no new feature, tool or hub code until the closed test has run. These items respect that: P0 and P1 are repairs, order, words and checks on what exists. Anything that adds a choice waits in P2.

- **P0** before the closed test (beta) · **P1** during the test, once a person has confirmed it or if it is nearly free · **P2** after the test
- **Effort:** S up to a day, M up to three, L more. My estimate from reading code; the engineer confirms
- **Sure?** High = seen in code, a picture or a QA record. Medium = the fact is seen, the harm is not. Low = expected only

## P0 · before the beta

| Id | Problem and smallest fix | Who feels it | Sure? | Effort | Needs · what could break |
| --- | --- | --- | --- | --- | --- |
| **UX-01** → P6-19 | **Crop leaves white bars** (F-01). When the photo is the only layer and has no format, let the canvas take the crop's shape, in the same undo step | Everyone who crops a photo; the most common everyday edit | High | M | Decision 2 (reopens P2-04, question 1). Could break undo, Caption bar and Panels, drafts already cropped: apply only to new crops, never when a draft opens. `ImageEdits.kt:48`, `PhotoEditorViewModel.kt:1547` |
| **UX-02** → P6-20 | **The video preview freezes or stays behind** (F-02: BUG-012, 016, 005). Already waiting for the owner; listed because no layout change matters more | Anyone who uses a layer or a transition | High | S to hide, M to repair | Decision 3. Hiding covers BUG-012 and BUG-016; BUG-005 (an effect from another moment) stays open. Media3 beta touches preview and maybe export: smoothness, export, live edits and a real phone are unchecked |
| **UX-03** → P6-21 | **Home shows no drafts** (F-03). Show the existing "Your drafts" row when there is at least one; show nothing when there is none | Every returning user, every time | High (the gap), Medium (the effect) | S | Decision 4. The row is built for the hub: See all must open the Drafts tab without a back arrow. The two cards stay first. `App.kt:873`, `HomeDraftsSection.kt` |
| **UX-04** | **Drafts can look broken** (F-04). Say "This draft can't be opened" (the text exists) and scroll to the new draft on return | Rare, but it looks like lost work | High | S | BUG-006, BUG-007. Low risk. `DraftsViewModel.kt`, `DraftsScreen.kt` |
| **UX-05** | **Check what nobody has checked:** T-042 with the saved file opened, the 18 large-text, screen-reader and speed checks, and journeys 4 and 5 on a phone | Decides whether the rest of this list is right | High | S, no code | After P6-01a, by QA and the owner. Must not disturb the emulator run in progress |
| **UX-06** | **Add one everyday task to P6-11:** "crop this photo for Instagram" and "cut this video and add a title", beside the meme tasks, timed in their usual app and in Memix | Answers F-05 to F-08 and F-15 to F-18 | High | S, no code | P6-11. Ten more minutes per person. Script below |

## P1 · during the beta

| Id | Problem and smallest fix | Who feels it | Sure? | Effort | Needs · what could break |
| --- | --- | --- | --- | --- | --- |
| **UX-07** | **Crop and color are off the first screen** (F-05). Order: Formats, Text, Stickers, **Crop**, **color**, Remove BG, Add photo, …; for a selected photo put Crop and color before Opacity | Everyday photo edits | Medium | S | UX-06 first. Pushes Add photo and Remove BG back, which memes use: watch both. Amends L-72 |
| **UX-08** | **Same job, two names** (F-11). "Color" in both editors | People who use both | Medium | S | Five languages; designer owns the word. `tool_edit_photo` |
| **UX-09** | **Trim has no name** (F-06). Try the word first: "Trim" for the scissors tool, which already selects the clip with its handles | First-time video editors | Low | S | UX-06 first. The tool also leads to split and delete, so the word may mislead: test it |
| **UX-10** | **"Canvas" is named before it is seen** (F-07). Either error texts say "Tap 9:16 at the top", or the pill carries its name, as InShot does | Few, on weaker phones | High | S | Five languages. `explain_export_shape`, `explain_export_no_shape` |
| **UX-11** | **License code in sound rows** (F-13). Show the length alone when no credit is owed | Everyone who browses sounds | Medium | S | CC BY credits **must stay** in the row (license condition). The code stays in the details sheet |
| **UX-12** | **Thumbnail button above sharing** (F-16). Put the share buttons first | Everyone who exports a video | Low | S | Amends L-42's placement. No logic changes |
| **UX-13** | **"+" on Home starts a new video without saying so** (F-09). After the pick, the editor already has the sound; before it, one line: "Pick a clip for Bruh" | People who come in through a sound | Low | S | Five languages |

## P2 · after the beta

| Id | Problem and smallest fix | Sure? | Effort | Needs · what could break |
| --- | --- | --- | --- | --- |
| **UX-14** | **Every door says meme** (F-12). Keep the titles; let the small text on the cards say more, for example "Memes, crops, quick edits" | Medium | S | Decision 1 |
| **UX-15** | **Wide videos start tall** (F-07). An "Original" shape: the first clip's own | Medium | M | A new saved choice: `schemaVersion` and a migration. 9:16 stays the start for memes |
| **UX-16** | **Photos can't be saved at full size** (F-08). An "Original" size | Medium | M | Memory on phones with 3 to 4 GB; layers decode up to 4096 px today |
| **UX-17** | **About 18 tools on a selected clip** (F-17). Group them as L-72 did for the main bar | Medium | M | L-72 asks to watch a person first |
| **UX-18** | **Nothing says work is kept** (F-18). Only if someone hesitates at the X | Low | S | Must not slow down closing |
| **UX-19** | **A new text lasts 3 seconds.** "Whole video" in the text tools | Low | S | One more button in a full bar |
| **UX-20** | **Drafts' empty line** (F-14) | Preference | S | Decision 1; five languages |
| **UX-21** | **"Memes" would replace "Drafts"** in the bottom bar (F-10) | Medium | S | Decide before the hub opens anywhere |
| **UX-22** | **Nobody sees how much space drafts take** (F-19). Show the size in a draft's menu and in the delete question | Medium | S | Five languages. Sizes must be read off the main thread |

## Decisions for the owner

### 1. Is Memix also an everyday editor?

- **Problem:** the task for this audit describes "a clean, intuitive photo and video editor for meme creation and everyday editing". The PRD says "the fastest way to make a meme".
- **Considerations:** staying narrow is easier to explain and to win with. Widening the promise invites comparison with CapCut and InShot, which have far more. But most everyday tools are already built, and coming back is the number the plan steers by.
- **Options:** **A.** Meme-first in the store and on Home; everyday edits simply work well (UX-01, 03, 07), and no new tool is added for them. **B.** Present both equally, in the name, the store and on Home. **C.** Memes only; drop the everyday items.
- **Recommendation: A.** **Decided: A** (31 Dec 2026).

### 2. What should Crop do to a photo that stands alone?

- **Problem:** the saved picture has white bars.
- **Considerations:** the present rule protects captions and stickers from moving. It costs three more taps in the simple case, and after a free crop the bars can't be fully removed.
- **Options:** **A.** The canvas follows the crop only when the photo is alone and has no format. **B.** It always follows; captions would move. **C.** Keep the rule and say "Tap 4:3 to match the shape".
- **Recommendation: A.** **Decided: A** (31 Dec 2026).

### 3. The frozen preview

- **Problem and options** are in `docs/qa/bugs.md`, BUG-012: move to the Media3 beta, or hide layers and transitions until the stable version.
- **Seen from the user:** a tool that freezes the picture does more harm than a missing one.
- **Recommendation: hide** late layers and transitions for the closed test, unless the beta passes on your phone, export included, before the test starts. **Decided: hide** (31 Dec 2026). **Since then:** the beta is in `main` and repaired the freeze on the emulator; both tools stay hidden until it passes on your phone.
- **Found afterwards:** only transitions have a switch today. Layers were counted as a core tool, so this needs a small app change, and it hides every layer, not only late ones. Without layers the closed test has no green screen or picture-in-picture meme over a clip.

### 4. Drafts on Home during the feature freeze

- **Problem:** the row is built but tied to the hub.
- **Considerations:** it is a change of a condition, not a new feature, but it is still code during the freeze.
- **Options:** **A.** Now, with the P0 repairs. **B.** After the test.
- **Recommendation: A.** The closed test measures whether people come back, and this is the screen they come back to. **Decided: A** (31 Dec 2026).

## The extra tasks for P6-11 (UX-06)

Ask each person to do these in the app they usually use and in Memix. Swap the order for every second person. Say the task once and then stay quiet.

1. "Crop this photo so that it fits an Instagram post, make it a little brighter and save it."
2. "Cut the first three seconds off this video, write a title on it and save it."
3. The next day, or after ten minutes in another app: "Go back to the video and change the title."

Write down for each: seconds, wrong taps, the first place they looked, whether they noticed bars or the mark in the saved file, and one sentence in their words. **The items in P1 go ahead if three of five stumble at the same place.**

## Left out on purpose

A light theme, more filters or templates because others have them, a coach-mark tour, accounts, cloud drafts, AI generation, a second "simple mode". None is backed by evidence from Memix users, and each makes the app heavier.
