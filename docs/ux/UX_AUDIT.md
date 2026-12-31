# UX audit

31 Dec 2026 · the app at commit `d027dbd8` (`main` plus the four commits of [PR 33](https://github.com/ahmadpahmiii/memix/pull/33)) · Android, first release

**Question:** is Memix a clean, easy photo and video editor for memes, and can it also do simple everyday edits well enough that people come back?

## How this was checked

| Source | What it can prove |
| --- | --- |
| The code of the shell and the main screens | What a screen shows, in what order, and what a tap does |
| Screenshots in `docs/ux/reviews/` | How it looks. Most are desktop renders with test pictures, some older than the last change |
| QA's run of 30 Dec (`docs/qa/full-app-2026-12-30/report.md`) and `docs/qa/bugs.md` | What worked on a Pixel 9 emulator, debug build. 35 of 438 checks were run |

**Not done:** I did not run the app or touch the emulator, where the owner's testing is going on. Nothing here was seen on a real phone, and no person was watched using Memix. Where nobody has checked something it says **unverified**.

**What is judged is the store build.** It hides 25 tools (`docs/runbooks/tool-visibility.md`), community sharing and the meme hub. A debug build shows more.

**Labels:** **Observed** = seen in code, a picture or a QA record. **Hypothesis** = expected, needs a person to confirm. **Preference** = taste. Fixes are in [UX_BACKLOG.md](UX_BACKLOG.md).

## Verdict

**Memix is a good meme maker with a strong base, and not yet a dependable everyday editor.** The tools for everyday work are nearly all there. What fails is the last step (the saved picture has the wrong shape), finding the basic tools, and coming back to a draft.

| Area | State | Why |
| --- | --- | --- |
| First launch | Good | One screen, filled in from the phone, one tap |
| Photo meme | Good | Five taps to a captioned meme (L-23) |
| Video meme | Good, with a serious fault | Sound in two taps. The preview can freeze with layers or transitions (BUG-012) |
| Coming back | Weak | Home shows no drafts, and two draft bugs are open |
| Everyday photo edit | Weak | A cropped photo is saved with white bars |
| Everyday video edit | Fair | Trim, text and export work. Wide videos start in a tall frame |
| Visual system | Strong | One set of tokens, one accent, clear states |
| Accessibility | Well built, unverified | Labels, sizes and contrast are in the code. The screen-reader and large-text checks were never run |

## The five journeys

Taps are counted from the code and specs on a phone where Memix is already set up. Typing and dragging are not counted. The first launch adds one tap (Continue on the region sheet).

### 1. First launch → photo meme → export

Photo meme → the photo → Classic → *type* → Next → *type* → Done → Export → Save to gallery. **7 taps.**

- Works: a few taps from Home to a meme (T-026 pass); JPG and PNG saved with the right size (T-068 pass).
- The "Start with a look" row turns one photo into five formats and leaves by itself after the first edit. Best idea in the app for this job.
- Unverified: a true first install (T-002 partly: it was an update), and time on a phone.

### 2. First launch → video meme → sound → export

Video meme → the clip → Add → "Add a meme sound" → **+** → Export → Export video. **7 taps**, plus the notification question once.

- Works: picking clips (T-019), sound added at the playhead (T-167), export (T-229), all passed, some with parts open.
- **Observed:** the preview log says sounds start 0.6 to 2.7 s late (QA, "Also noticed"). If that is audible, the main promise fails. Unverified by ear; P6-10 is the ticket.
- **Observed:** with a layer or some transitions the picture stops while the sound goes on (F-02).
- Only 10 sounds are live. That is content work (P3-12b1), but it decides this journey more than any screen.

### 3. Reopen a project → edit → export

Drafts → the draft → *edit* → Export → Save. **4 taps** and the edit.

- Works: nothing is lost when the app is killed a second after a change (T-084); drafts survive an update (T-001).
- **Observed:** Home gives no sign that a draft exists (F-03). Two open bugs make Drafts feel unsafe (F-04).

### 4. Open a photo → simple edit → export

For "crop this to 4:5": Photo meme → the photo → *swipe the tool bar* → Crop → 4:5 → Done → **ratio pill → 4:5 → Done** → Export → Save to gallery. **10 taps and a swipe.** The three in bold exist only to remove the white bars the crop left (F-01).

- After a free crop no shape in the list fits exactly, so the bars can't be fully removed that way.
- Unverified in the saved file: T-042 (crop, turn, mirror) was never run. The bars are certain in the editor picture and follow from the export code, which saves the whole canvas.

### 5. Open a video → trim → text → export

Video meme → the clip → Add → tap the clip → *drag a white handle* → back arrow → Text → *type* → Done → Export → Export video. **9 taps.** A wide video needs three more (ratio pill → 16:9 → Done) or it is saved tall with black bars (F-07).

- Works: split, trim, delete and reorder (T-081); text (T-106, part open: turning and resizing not checked); export (T-229).
- **Observed:** nothing on screen says "Trim" (F-06). A new text lasts 3 seconds (`TextEdits.kt:20`), so a caption for the whole clip needs a second drag.

## Everyday editing: what is already there

| Job | Already possible? | What gets in the way |
| --- | --- | --- |
| Text on a photo | Yes, well | Nothing |
| Filters, brightness | Yes: 32 filters, sliders and Auto | 7th in the bar, called "Edit photo" (F-05) |
| Crop a photo | Yes | White bars (F-01), off screen (F-05) |
| Resize for a post | Yes: five shapes and custom | The only door is a pill that says "4:3" (F-07) |
| Trim a video | Yes | Not named (F-06) |
| Add music | Yes: files and sound from videos, in the My sounds tab | The tool is called "Meme sounds"; own music is the last tab |
| Text on a video | Yes | 3 seconds long at first |
| Save in good quality | Video yes, up to 4K. Photo only partly | Photos start at 1080 px (F-08) |
| Post it | Yes: direct buttons for four apps | Nothing; TikTok and Instagram unverified (T-241 partly) |

**No new tool is needed for everyday editing.** The gaps are defaults, names and order.

## Findings

### Core editing

**F-01 · Cropping a photo leaves white bars · Observed · serious**
The photo's canvas keeps its old shape and the cropped picture is fitted inside it, on white. Picture: `docs/ux/reviews/P2-04/80-editor-cropped-1x1.png` (a 4:3 photo cropped to 1:1). Code: `core/domain/.../project/ImageEdits.kt:48-63` changes the layer only; `PhotoCatalog.kt:15` sets white. It is built as specified (`docs/ux/specs/P2-04-image-tools.md`, D2 and question 1: "the canvas keeps its shape"). That is right for a photo among other layers. For one photo alone, "crop" means "make the picture this shape".

**F-02 · The video preview can't always be trusted · Observed · serious**
BUG-012: the picture freezes with a late video layer, a split video or a photo under a layer, or a dissolve between split pieces. BUG-016: a paused preview with transitions or layers doesn't follow the finger. BUG-005: it can show an effect from another moment. The exported file is right, but nobody can know that while editing. The cause is in Media3 and the choice is already with the owner. *After the audit, 31 Dec 2026:* BUG-012 is repaired on the emulator with the Media3 beta; BUG-016 and BUG-005 are open.

**F-05 · The two basic photo tools are off the first screen · Observed (place), Hypothesis (harm)**
At 360 dp the bar shows five tools. Store order: Formats, Text, Stickers, Add photo, Remove BG, **Crop, Edit photo**, Draw, Censor, Layers (`PhotoEditorScreen.kt:501`). Tapping the photo doesn't help: Position, Opacity, Delete and Remove BG come before Crop there too (`:646`). The bar has no sign that it scrolls except a cut-off sixth tool.

**F-06 · Trim has no name · Observed (missing word), Hypothesis (harm)**
The first video tool is "Edit" with scissors; it selects the clip under the playhead (`VideoEditorViewModel.kt:989`). Trimming is then a drag on the white handles. No label, hint or first-time help says so. People who know CapCut will manage; a first-time editor may tap Edit and see nothing they recognize.

**F-07 · Every video starts 9:16, and the shape control has no name · Observed; by design for memes**
`CreateVideoProjectUseCase.kt:41`. A wide video gets black bars, which memes use for captions (P1-11). For a plain trim it is the wrong result, and there is no "same as my video" choice. The control is a pill reading "9:16"; its panel is titled Canvas, and two error messages say "change the shape in Canvas", a word that is not on the screen at that moment. InShot uses the same word, but prints it under the first tool in the bar (`strings.xml:134,136`).

**F-08 · A photo is saved smaller than it came in · Observed**
Size offers 1080 and 2160 px for the shorter side and starts at 1080 (`PhotoExportCatalog.kt`). A 4000 × 3000 photo is saved as 1440 × 1080 unless the user picks 2160 (Memix remembers that), and never in its own size. Fine for a chat meme, a loss for a photo someone wants to keep.

### Navigation and coming back

**F-03 · Home forgets what you were making · Observed · serious for return use**
Recent drafts appear on Home only when the meme hub is open (`App.kt:873`), and the hub is off in the first release. The section already exists (`HomeDraftsSection.kt`). Someone returning sees "Make a meme" and nothing of their own.

**F-04 · Drafts can look broken · Observed**
BUG-006: tapping a damaged draft does nothing. BUG-007: a meme started from Drafts is hidden above the list on return.

**F-09 · "+" on a sound means two things · Observed**
In the editor it adds the sound at the playhead. On Home and in the Sounds tab the same blue block opens the gallery to start a new video (`SoundsScreen.kt:383-385`). A screen reader hears the difference; the eye doesn't.

**F-10 · The bottom bar changes with a switch · Observed, later**
When the hub opens, "Memes" takes the place of "Drafts" (`App.kt:1502`). People who learned where Drafts is will lose it. Decide this before the hub opens, not now.

Otherwise the structure is sound: five places, one Create button, back always leads out, and Create stays reachable from every tab. Home's two cards and the first two rows of Create are the same actions; that is repetition, not a problem.

### Words

**F-11 · The two editors name the same thing differently · Observed**

| Same job | Video | Photo |
| --- | --- | --- |
| Filters and color | Color | Edit photo |
| Crop | Frame ▸ Crop | Crop |
| Shape of the picture | the "9:16" pill | the "4:3" pill |
| "Formats" | React, Talk, Chat (hidden in the store build) | Classic, Caption bar, Panels |

**F-12 · Every door says meme · Observed; a product decision**
"Make a meme", "Video meme", "Photo meme", "Untitled photo meme". That is the identity in the PRD and it should stay. It also means that nobody who wants to trim a video is told Memix can do it.

**F-13 · Sound rows show license codes · Observed**
"0:02 · CC0" (`docs/ux/reviews/L-before-launch/home.png`). A credit for CC BY sounds is required and must stay. "CC0" tells a user nothing and is already explained in the details sheet.

**F-14 · "Go make something unhinged." · Preference**
The empty Drafts line suits memes. It would sound odd to someone who came to trim a video.

### Export

**F-15 · The mark on every free export · Observed; harm is a Hypothesis**
Small "Memix" top left; one ad removes it for one export (T-342 pass). Meme Generator and Canva both promise no watermark ([benchmark](COMPETITOR_BENCHMARK.md)). For everyday photos and videos the mark matters more than on a joke. P6-11 already asks this question.

**F-16 · "Make a thumbnail" comes before sharing · Observed (order), Hypothesis (harm)**
On the finished video screen a full-width button sits above the share buttons (`ExportScreen.kt:351`). The reason is written there: apps ask for a cover while you post. Most memes sent to a chat need no cover.

The rest is good: one choice ("Best for posting"), a size and time estimate, a warning before space runs out, export goes on when you leave, and clear ways out of each failure.

### Visual system

- **Strong.** Colors, type, spacing and sizes come from one set of tokens; one blue action per screen; white means selected. Consistent in every picture I looked at.
- **Contrast is good** (computed): secondary text on the tool bar 7.1:1, muted text on fields 4.6:1, dark text on blue 7.9:1. The rule is 4.5:1.
- **Empty, loading, error and offline states** exist for sounds, templates, drafts, import and export, and say what to do next.
- **Dark only**, by decision, so there is no light theme to compare.
- **Home looks half empty** without server content (`home-empty.png`). F-03 would also fix that for returning users.
- **Preference:** tool labels are 11 sp. Readable, but small. Look at it in the large-text check.
- **Preference:** Add photo, Add and Create share the plus icon; Formats, Top & bottom and Captions look alike.

### Accessibility

- **Observed in code:** targets of 48 dp, spoken names on tools, buttons that replace dragging (Trim to playhead, Reorder, crop edges), focus rings, reduced motion, layouts for 200% text.
- **Unverified:** all of it in use. The large-text, screen-reader and speed sections of the test list (18 checks) were not started. T-329 (five languages) passed with parts open.
- **F-17 · Moving between tools depends on a sideways swipe nobody mentions · Hypothesis.** The store video bar has 13 tools, a selected clip about 18. L-72 already names the clip bar as next.

### Saving

**F-18 · Nothing says your work is kept · Hypothesis**
Autosave works (T-084), but the editor closes without a word, and "Changes saved" is spoken only, after a failed save. Some people may fear the X. Watch for it before adding anything.

**F-19 · Drafts take up space nobody can see · Observed (no size shown), Hypothesis (harm)**
Memix copies every photo and video into its draft. That is what makes drafts safe, and leftovers are cleaned at each start (`LeftoverMediaCleaner.kt`). But Drafts never says how big a draft is, so someone with a full phone can't tell what to delete. One reviewer left CapCut partly for this ([benchmark](COMPETITOR_BENCHMARK.md)).

## What is already better than it needs to be

Keep these; no change should cost them.

- Any sound in two taps, at the playhead.
- Undo in both editors, with the name of what was undone.
- Media is copied in, so deleting a gallery video doesn't break a draft. CapCut and InShot users complain about exactly that ([benchmark](COMPETITOR_BENCHMARK.md)).
- Tools explain why they can't act instead of being gray.
- Nothing is locked behind payment, and no ad appears while editing.

## Does today's interface support the broader positioning?

**Partly.** The tools, speed and visual calm do. The defaults, words and Home don't: they assume every project is a new meme. That can be fixed without a new tool and without weakening the meme path. The owner settled the positioning on 31 Dec 2026: memes first, everyday edits work well, no new tool for them (backlog, decision 1; `docs/PRD.md`).

## Still unverified

1. Everything on a real phone (P6-01a).
2. The saved file after a crop, turn or mirror (T-042).
3. Whether sounds land on the moment by ear (P6-10).
4. Large text and screen reader.
5. A clean first install (T-002).
6. Whether F-05, F-06, F-07 and F-15 to F-19 trouble real people. P6-11's five sessions can answer all of them if one everyday task is added.
