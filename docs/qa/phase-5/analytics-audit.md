# Analytics audit (P5-04)

What QA checks in Firebase DebugView. Source of truth: `docs/PRD.md` -> Metrics and analytics. Code: `AnalyticsEvent` and `EditorTool` in `core/domain/.../Analytics.kt`; every event goes through a use case or a session in `:core:domain` except the few ViewModel calls marked "VM". Audited 13 Dec 2026 against head `f979e0c` plus P5-04.

Result: **17 of the 18 PRD events fire at the PRD's moment with the PRD's parameters (already right, no code change needed); 0 events added, 0 mismatches fixed in code.** One gap, owned by another ticket: the `tool_use` id `blend` (P4-03a, deferred). `watermark_removed` was the second; P5-02 (14 Dec) added it. Three places where the PRD is stale or loose (below). What P5-04 changed is the consent path (the carry-over): `onboarding_complete` now reaches Firebase inside the consent regions after an accepted form.

DebugView steps are in `docs/qa/phase-5/engineer-hand-checks.md` -> P5-04.

## Events

"Fires today" is read from the code at the call site, not run on a device (cloud session, no emulator): QA's DebugView pass is the proof.

| Event | Params (PRD) | Fires where | Fires today |
| --- | --- | --- | --- |
| `onboarding_complete` | language, region | `ConfirmRegionUseCase` (first confirm of the Region sheet) through `ConsentGate.logWhenRegionKnown`; held until the region is known and, in a consent region, answered | Yes. **Changed in P5-04:** now also sent in the consent regions after an accepted form; dropped after a declined one |
| `project_create` | editor, source, template_id (template only) | `SaveGalleryProjectUseCase` (video, gallery), `SaveGalleryPhotoProjectUseCase` (photo, gallery), `ProjectEditSession.logProjectCreateOnFirstContent` (photo `blank`), `OpenTemplateInEditorUseCase` (template, with `template_id`); not for a duplicated draft or Make it a video meme | Yes |
| `template_open` | template_id, type | `LogTemplateOpenUseCase`, from `TemplatesViewModel` on a card tap (VM) | Yes |
| `sound_preview` | sound_id, tab | `LogSoundEventsUseCase.previewed`, from `SoundPreviewController` (once per new sound; `my_sound` for an imported one) | Yes |
| `sound_add` | sound_id, tab, editor | `LogSoundEventsUseCase.added`, from `EditorSoundTools` and from `SaveGalleryProjectUseCase` for a sound carried by Use (P3-15) | Yes |
| `tool_use` | editor, tool, font / filter / value / pack_id / count where the PRD says | `ProjectEditSession.commit` and `logRun` (one event per committed step; `loggedAs` for a step that is several tools); photo-only ones from `PhotoEditorViewModel` through the same session; `delete_sticker`, `make_video`, `make_pack`, `add_to_whatsapp` from their controls (VM) | Yes for every tool id in the PRD **except `blend`** (below) |
| `bg_remove` | editor, success, duration_ms; video: reason on failure, clip_s | photo: `PhotoEditorViewModel` (VM); video: `CutOutControl` (VM) | Yes. Photo sends no `reason`: its spec (P2-07) lists only success and duration_ms, and the PRD's `reason` was added by P4-13 for video (PRD wording is loose, below) |
| `export_start` | video: editor, format, resolution, fps, length_s; photo: editor, format, resolution, action, quality (jpg); GIF: editor, format `gif`, resolution, length_s | `ExportVideoUseCase.start`; `ExportPhotoUseCase` (`PhotoExportStart`) | Yes |
| `export_complete` | editor, format, time_ms, size_mb; GIF: format, resolution, length_s; P6-16: source, sounds (video), edit_s | `ExportVideoUseCase.finishDone`; `ExportPhotoUseCase` (also `save_failed`: iOS Photos save failed after a good render, P7-09a) | Yes |
| `sticker_import` | success, format, reason on failure | `ImportStickerFileUseCase` (success and every refusal) | Yes |
| `export_fail` | editor, error_code | `ExportVideoUseCase.fail`; `RecoverUnfinishedExportUseCase` (`process_death`); `ExportPhotoUseCase` | Yes |
| `export_cancel` | editor, progress | `ExportVideoUseCase.cancel`; `RecoverUnfinishedExportUseCase` (user stopped the last run); `ExportPhotoUseCase` | Yes |
| `watermark_removed` | editor | `AnalyticsEvent.WatermarkRemoved(editor)`, logged by `RemoveWatermarkUseCase` when the SDK grants the reward (once per ad; `editor` = `video` or `photo`). A reward later spent by an export fires nothing more | **Yes (P5-02, 14 Dec; device check in engineer-hand-checks.md -> P5-02)** |
| `share_target` | target | `ShareToTargetUseCase` (all six values, only when the launch worked); `StickerPackViewModel` (`whatsapp`, VM) | Yes |
| `sound_report` | sound_id, reason | `ReportSoundUseCases`, only after a successful insert | Yes |
| `region_change` | language, region | `ConfirmRegionUseCase` (not the first run, only when language or region changed) | Yes |
| `sound_import` | source, success, reason on failure | `ImportMySoundUseCase` (success and every refusal) | Yes |
| `sound_search` | results, offline | `LogSoundEventsUseCase.searched`, from `SoundsViewModel` after the 300 ms pause, two characters or more, never a retry or refresh (VM) | Yes |

## Gaps

| Gap | Owner | Why not fixed here |
| --- | --- | --- |
| `tool_use` `blend` never fires | P4-03a (blend modes), deferred to the owner | The blend feature does not exist. |

## PRD is stale or loose (the code is right; PM to update the PRD)

1. `save_sticker` (`editor`) fires from the photo editor when a cut-out is saved to My stickers (P2-07, PM 5 Nov 2026). It is not in the PRD table.
2. `tool_use` also sends tool ids the PRD points at ("other tool ids live in `EditorTool`") such as `delete_sticker`, `make_pack`, `add_to_whatsapp`, `add_cell_photo`, `censor_*`, `format_*`. Fine as written; listed here so QA does not read them as strays.
3. `bg_remove` "on failure reason": the cell reads as if it applied to photo too. The code sends it for video only, as the P2-07 and P4-13 specs say. If the PM wants photo failures too, the photo segmenter outcomes need mapping to the same seven reasons.

## Parameter check (no personal data, Firebase limits)

Every value comes from a fixed list or a number; none from user input.

| Param | Source | User text possible? |
| --- | --- | --- |
| `sound_id`, `template_id`, `pack_id` | catalog ids; `my_sound` constant for an imported sound | No (never the title, file name or path) |
| `font`, `filter`, effect/transition/look/animation/mask ids in `value` | catalog ids | No |
| `value` for canvas tools, speed, reverse, cut-out edges, quick caption | fixed words or a rounded number (`canvas_ratio` sends `custom`, never the numbers; `canvas_background` never the color) | No |
| `reason`, `error_code`, `format`, `source`, `target`, `type`, `tab` | enums | No |
| `language`, `region` | app language code and ISO region code the person picked | No (a coarse setting, not personal data) |
| `time_ms`, `size_mb`, `length_s`, `duration_ms`, `fps`, `resolution`, `progress`, `count`, `results`, `clip_s`, `sounds`, `edit_s` | numbers | No |
| Typed captions, sound search text, report notes, file names, pack names | never put in a param | n/a |

Firebase limits (40-character names, 100-character values, 25 parameters, names of letters, digits and `_`, no `firebase_`, `google_`, `ga_` prefix): checked by `limitProblems()` (`AnalyticsLimits.kt`) in a throwaway JVM harness (not in the repo) over 363 event shapes: every `EditorTool` value on both editors with worst-case parameters, every enum-backed value and the longest numbers. All pass. 18 distinct event names fire today (19 with `watermark_removed`), far under Firebase's 500. Not covered: the length of a catalog id (`sound_id`, `template_id`, `pack_id`) that arrives from the server; Firebase cuts a value at 100 characters. Debug builds also run it on every event and print a warning with the tag `MemixAnalytics`; a warning there means a new event broke a limit.

## What consent changes for QA

| Where the person is | Before the answer | After |
| --- | --- | --- |
| Outside the consent regions (UMP `NOT_REQUIRED`) | No event until the status is known (a few hundred ms); `onboarding_complete` is held, then sent | On; the About switch turns it off at once |
| EEA, UK, Switzerland (`REQUIRED`) | Nothing is sent. Events are dropped, not queued | Accept (purposes 1, 8 and 10): on, `onboarding_complete` sent. Decline: stays off, `onboarding_complete` dropped |
| US state with a privacy message (GPP keys, no TCF purposes) | Nothing until the status is answered | On while the switch is on (decision 3A); the switch turns it off. If UMP leaves neither TCF nor GPP keys, off (fail closed) |
