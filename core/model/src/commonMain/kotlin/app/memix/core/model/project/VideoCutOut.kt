package app.memix.core.model.project

import kotlinx.serialization.Serializable

/**
 * A video clip's removed background (P4-13, spec docs/ux/specs/P4-13-video-background-removal.md → Model needs): only the settings. The cut
 * itself (one mask per source frame) lives in the app cache, never in the project, and is rebuilt when the cache is gone. Null on a
 * [MediaClip] means no cut-out. Video clips only, main clips and overlays alike. A body effect (L-54) needs the same cut, with or without the background.
 */
@Serializable
data class VideoCutOut(
    /** The feather of the cut edge, 0 to 1 ([CutOutVideoCatalog.rampOf]). */
    val softness: Float = CutOutVideoCatalog.DEFAULT_SOFTNESS,
    /** Shrinks (negative) or grows (positive) the cut, in steps of [CutOutVideoCatalog.EDGE_STEP_SHARE] of the shorter side. */
    val edgeSize: Int = 0,
    /** How many neighboring frames the cut is averaged over, 0 to 1 (P4-13b). */
    val steady: Float = CutOutVideoCatalog.DEFAULT_STEADY,
    /** Brush strokes for the whole clip (P4-13b): [StrokeMode.ERASE] hides more, [StrokeMode.DRAW] restores; points are thousandths of the picture's longer side. */
    val strokes: List<Stroke> = emptyList(),
    /** The model that made the cached masks; a newer app version with another model rebuilds the cache instead of reading old masks. */
    val modelVersion: Int = CutOutVideoCatalog.MODEL_VERSION,
    /** What is drawn around the person (L-54), or null for nothing. */
    val body: BodyEffect? = null,
    /** The person is only found, for [body]: the background stays. */
    val keepsBackground: Boolean = false,
)
