# Whole-app audit with the outside skills (23 Dec 2026)

Asked by the owner: review the project with Ponytail, Unslop and Impeccable for better design, clearer UX, cleaner code, null safety and fewer crashes. The look itself (`docs/DESIGN_SYSTEM.md`) was not up for change.

**Read from code only.** The cloud session has no emulator and no iPhone, so nothing below was seen running. The checks at the end are for the owner's phone.

## Fixed

### Crashes

| What could happen | Where | Now |
| --- | --- | --- |
| A photo in a panel cell could crash the photo editor while it was moved or zoomed out to 100%. Rounding put the lower limit a hair above the upper one, and `coerceIn` throws on that. The same formula in a small simulation gave reversed limits in 33 of 2,535 photo and cell sizes, for example 4032 x 3024 in a 1080 x 956 cell. | `PanelLayouts.kt` | `coerceInRounded` takes the middle when the limits cross |
| The same rounding risk on a panel divider or a speed-curve point squeezed between its neighbors, and on the crop frame (the crop case never appeared in the simulation; guarded anyway) | `PanelLayouts.kt`, `PanelsUi.kt`, `SpeedEdits.kt`, `CropFrames.kt` | The same guard |
| A slider or a layer handle drawn in a space smaller than itself | `Slider.kt`, `LayerGestures.kt` | Guarded |
| A failed read of the phone's database (damaged file, full disk) while Sounds, Templates, Favorites or My sounds was open ended the app | `core/data`, `GuardedRead.kt` | Logged; what was already read stays on screen. The drafts list still reports the error, so Drafts can offer "Try again". |
| Deleting, undoing or adding one of My sounds when the database refused | `DeleteMySoundUseCase.kt`, `MySoundUseCases.kt` | Ends as a failure the screen can show |
| An unexpected error in the steps before an export writes its file; an encoder that describes itself wrongly; the gallery refusing a new picture; a picture too large for memory while making a timeline tile | `Media3VideoEngine.kt`, `ExportCapabilityScanner.kt`, `AndroidPhotoRenderer.kt`, `MediaThumbnailReader.kt` | Failure message, next encoder, or an empty tile |
| Stopping the export service before it reached the foreground (Android ends an app for that) | `AndroidExportForeground.kt` | Stops only after `startForeground`. From Android's documented rule, not reproduced. |
| The last three `!!` in shared code, and a TalkBack description that failed on an unknown filter | `PanelLayouts.kt`, `CensorUi.kt`, `SoundPickerSheet.kt`, `TimelineSemantics.kt` | Handled without `!!` |

### Design and UX

- **Bottom navigation labels were cut at larger fonts.** "Borradores" is 58.7 dp wide at normal size and 76.3 dp at 1.3, in a 64 dp item. The five items now share the width, and a label shrinks to fit, never below its normal size.
- **Four controls showed nothing when pressed or focused:** the Credits row, the notice rows, the photo format's empty slot and the panel photo tile. They now have the press fill and focus ring every other control has.
- **Drags depended on the screen's density.** Closing a sheet, the gap between a layer's handles and auto-scroll in the layers list were in raw pixels, so a sharper screen needed less finger travel. They are in dp now, matched to how they felt on the Pixel 9 emulator.
- **Sizes typed into screens are now tokens:** `icon-large`, `entry-row-height`, `curve-graph-height`, `curve-point-size`, `curve-point-size-selected`. Empty-state icons used a spacing token as their size.
- **TalkBack** announces a draft row and a panel tile as buttons.
- **Website:** the menu links were 20 px tall and are now 51 px (footer links 17 to 31 px).

### Clean code

- 59 unused imports and 10 unused parameters or members removed.

## Looked at and left

- The visual identity: none of the usual signs of generic design (gradients, glows, glass, cards inside cards, emoji in chrome).
- Component-internal sizes inside `:core:designsystem`, and layout thresholds with a name.
- 26 functions Detekt calls complex. Most are renderers or gesture code nobody has run on a device yet; splitting them now adds risk and changes nothing for the user.
- `design/system/tokens.json` lacks three tokens that `design/tokens.json` has (`edge-handle-length`, `edge-handle-thickness`, `sound-add-size`). Older drift; `design/tokens.json` is the one the app follows.
- The site's support address, privacy URL and legal-name placeholders: the owner's step, P6-04b.

## Check on a phone

1. Spanish, font size 1.3 and then the largest: the five navigation labels are whole, on one line, and Create still stands out.
2. Close any sheet by dragging and by a quick flick: it feels as before; a short drag springs back.
3. Photo editor, Panels: drag and zoom a 4:3 photo in several layouts, out to 100%; push a divider hard against its neighbor.
4. Speed curve: push a middle point against the one beside it.
5. Layers: a very small layer still has reachable handles; dragging a layer to the edge of a long list scrolls at a comfortable speed.
6. Export a video, cancel at once, export again: no crash, and the notification goes away.
7. Press and hold the Credits row in About, an empty photo slot and a panel tile: each shows the press fill.
