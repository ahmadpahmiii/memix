# Sheet

A bottom sheet for choices that sit above the current screen: Create, Export, the editor's Meme sounds sheet, sound details, tool settings.

- **Provide:** a title in `title`, rows of settings, and at most one `primary` action at the bottom.
- **Layout:** `surface` with `radius-lg` top corners, `shadow-sheet`, a grabber, over `scrim`; padding `space-4`.
- **Export sheet:** resolution, frame rate, format, an estimate line in `timecode`, the watermark row with **Remove** (watches one rewarded ad), then **Export**.
- **Blocking variant:** for work that must finish or be cancelled (media import), and for a result the user must acknowledge. No grabber and no close button; scrim taps and drags do nothing; system back and Escape run the screen's cancel or continue action. Everything else uses the standard sheet.
- **Long content:** the sheet grows with its content until its top is `space-10` below the status bar; then the middle scrolls while the title and the bottom button stay in place.
- **Drag to close:** a drag of 60 dp or more, or a flick of 450 dp a second, on the grabber or the title row closes the sheet; anything shorter springs back. Both are in dp, so it feels the same on every screen density.
- **Half-height opening** (`opensAtHalfHeight`, first used by the editor's Meme sounds sheet, P1-08): for a long list picked while the screen behind still matters.
  - It opens no taller than half the window, so the top of the screen behind stays visible above the scrim (in the editor, the top of the preview). A shorter content (an empty state) just takes its own height.
  - The list scrolls inside the half-height sheet, so every row is reachable with no extra step, also with TalkBack.
  - A drag up on the grabber or the title row grows it to the full long-content height (200 ms, at once with reduce motion); a drag down closes it as usual. A drag on the list scrolls the list.
  - The last visible row is cut by the sheet's edge, which shows there's more.
  - **Minimum height** (P3-05): when the content has a pinned header (the sound picker's search and tabs), the sheet opens at least tall enough for the header plus three rows (about 436 dp: frame 110 dp, search 56, tabs 48, three rows of about 70 dp, bottom padding 24; a row measures about 70 dp, not its 48 dp target), even if that is more than half the window, so a row is always in reach on a short phone (on 360 × 640 it takes about two thirds of the window). It should also stay at least that tall while open, so a short list or a few search results do not move the tabs under the thumb (P3-05 review). At a font scale of 1.5 or more the picker's search field scrolls with the list (first list item, below the tabs) and only the title and tabs stay pinned; `pinned-bar-max-fraction` is not used for this.
  - **Panes:** a sheet's content may swap between panes (list, details, report, import) with a back arrow and a 200 ms cross-fade. Never a second sheet.
- **Focus:** opening moves focus to the sheet; its title is the pane title. Closing returns focus to the control that opened it, unless the sheet's action moves it somewhere more useful (the editor's sheet after adding a sound: the new sound's first tool).
  - Keyboard focus is trapped inside the sheet only while it's shown, not during its 200 ms exit. Otherwise a return requested as it starts to leave is cancelled when focus sat on one of its buttons (Cancel, Continue), and focus ends nowhere (P1-16 review).
- **What it covers is out of reach** (P1-08 review, F1; built in df57c04): while a sheet is open, the screen behind it has no TalkBack nodes and refuses keyboard focus, as with a modal dialog, so swipes and Tab reach only the sheet (WCAG 2.2 SC 2.4.3, 2.4.11). In Compose, put `Modifier.coveredByModal(open)` (`:core:designsystem` `component/CoveredByModal.kt`) on the root of the content the sheet covers, never on the sheet itself. The scrim stays reachable: it's the sheet's own "Close". Every sheet uses it, including the Create sheet, the import sheet and the editor's Meme sounds sheet.
- **Don't:** stack sheets; open a second one only after the first closes.
