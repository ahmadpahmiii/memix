# P4-13b desktop renders

Rendered on the desktop (Compose `ImageComposeScene`, density 3, the real `CutOutPanel` from `:feature:video-editor` on the stage color, 360 x 640, 360 x 800 or 360 x 915 dp; the ToolPanel fills the box here, on a phone it sits under the stage), not on a phone. Scenes: the working panel with the bar and Cancel (40%), cooling down, the Edges tab (640, 800, 915) and the Brush tab (640, 800), Spanish and Hindi at 200% font for working, Edges and Brush. The refine itself is in `docs/qa/references/P4-13b-cutout-video/`.

Not rendered (needs a phone or emulator, taken at phase-end QA): the real stage with the pill, the live brush path and the cut on the checkerboard, the chip percent on the timeline, the Free up space toast, the Export sheet note.

Flags for the designer:
1. **No pinch zoom or Fit button in the Brush tab.** The preview is a SurfaceView, which Compose can't scale. The five sizes include Thin and Fine; say if zoom is worth an engine-side crop of the preview (a bigger ticket).
2. **Order:** the tabs are pinned above the View choice (as Speed's tabs), the spec lists View first, then the tabs. Say if View should move above the tabs.
3. The live brush path is a translucent white (`selection` at 50%) for Erase and Restore alike; the spec names no color for it.
4. Cancel is a full-width Secondary button under the bar; the hint stays under it.
5. The pill is its own element at the stage's top; a toast is pushed under it while both show.
6. The Edge size readout is "+2" and "−3" with a true minus.
