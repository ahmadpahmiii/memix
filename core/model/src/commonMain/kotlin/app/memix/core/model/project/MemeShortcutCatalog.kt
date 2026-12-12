package app.memix.core.model.project

/**
 * The numbers of the meme shortcuts (P4-14; spec docs/ux/specs/P4-14-meme-shortcuts.md, design/tokens.json → memeShortcuts). Never read through
 * MemixTheme. Sound + zoom takes the zoom's length and intensity from the effect's own catalog entry, so there is one source for them.
 */
object MemeShortcutCatalog {
    /** The effect Sound + zoom places with a sound: the zoom punch (spec → What a tap on Add does). */
    const val ZOOM_EFFECT_ID = "zoom_punch"

    /** Where the top caption of Top & bottom sits (fraction of the canvas height). */
    const val TOP_CAPTION_CENTER_Y = 0.25f

    /** Where the bottom caption sits. */
    const val BOTTOM_CAPTION_CENTER_Y = 0.75f

    /** A project holds at most this many beat markers (about four minutes at 120 BPM); the next tap explains. */
    const val BEAT_MARKERS_MAX = 500

    /** Two markers are never closer than this: a tap that near an existing one is a double tap and is ignored. */
    const val BEAT_MARKER_MIN_GAP_US = 100_000L

    /**
     * A fixed shift to earlier markers for display and touch latency, µs (spec Question 4: ships at 0; QA measures the median error on the owner's phone and
     * sets it only when it is over 40 ms).
     */
    const val BEAT_TAP_OFFSET_US = 0L

    /** A tap-along session (one undo step) ends this long after the last tap, or sooner when playback pauses or the bar closes. */
    const val BEAT_SESSION_IDLE_MS = 3_000L

    /** The first-time hint in the beat bar stays this long. */
    const val BEAT_HINT_MS = 4_000L
}
