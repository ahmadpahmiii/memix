package app.memix.core.model.project

/** How a countdown (L-40, spec docs/ux/specs/L-40-countdown.md) looks. Everything in it is an ordinary caption. */
object CountdownCatalog {
    const val MIN_CLIPS = 3

    /** The list needs a text lane for each clip, and the title one more. */
    const val MAX_CLIPS = 5

    const val MAX_TITLE = 40
    const val MAX_NAME = 24

    /** A number still to come, and the title. */
    val waiting: CaptionStyle = CaptionCatalog.defaultStyle

    /** A number whose clip has started: yellow from the caption palette. */
    val shown: CaptionStyle = CaptionCatalog.defaultStyle.copy(color = CaptionCatalog.palette[2])

    const val TITLE_SCALE = 1.4f
    const val LIST_SCALE = 0.9f

    /** Fractions of the canvas's height: where the title begins, where the list begins, and where it ends at the latest. */
    const val TOP = 0.10f
    const val LIST_TOP = 0.24f
    const val BOTTOM = 0.80f

    /** Between two lines and at the side, as fractions of the canvas's shorter side. */
    const val GAP = 0.025f
    const val MARGIN = 0.05f

    const val POP_IN_US = 250_000L
}
