# P4-13a desktop renders

Rendered on the desktop (Compose `ImageComposeScene`, density 3, the real `CutOutPanel` from `:feature:video-editor` inside a stage-colored box, 360 x 640 or 360 x 800 dp), not on a phone: the Remove background panel working (40%), cooling down, ready (View: Checkerboard and In video), and the four failure cards (nothing found, can't remove, offline, memory); Spanish and Hindi at 200% font for each; the stage banner "Removing background 40%" and the pill "Showing this clip only" as the Toast component draws them. Not rendered here (needs a phone or emulator, taken at phase-end QA): the real stage with the cut on the checkerboard, the tool in the three bars (and its on look), the clip's cut-out chip, the toasts over the stage, the Export busy toast.

Flags for the designer:
1. **Fixed after review:** the shared `ToolPanel` header now wraps its actions and Done in a right-aligned `FlowRow`, and `Button` labels are one line (`ready-es-200.png`, `ready-hi-200.png` re-rendered: "Listo" whole under "Quitar recorte"). The Green screen panel (Turn off) uses the same header path; it was not re-rendered here (no render scene), check it at phase-end QA. Spanish Checkerboard is now "Cuadros".
2. The pill "Showing this clip only" and the banner use the Toast component in the stage's one message slot (lowest priority, under every other message); the spec asks for a `surface-raised` `radius-full` pill at the stage's top. A real pill needs its own component and place.
3. The View choice's Checkerboard segment is a word, as the spec writes it; the Spanish draft "Tablero" (from the spec's table) is short but not the word editors use ("Cuadros" or "Transparencia" may read better).
4. The panel has no Cancel in 13a (the spec puts it in 13b); Undo cancels.
