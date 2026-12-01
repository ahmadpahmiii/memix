package app.memix.feature.videoeditor

import androidx.compose.runtime.Immutable
import app.memix.core.model.project.TextAnim
import app.memix.core.model.project.TextAnimKind
import app.memix.core.ui.scene.SceneBitmap

/**
 * The Animate panel of caption [itemId] (spec docs/ux/specs/P4-11-text-animations-and-looks.md → The Animate panel): the open [tab], the caption's three animations
 * ([animIn] and [animOut] carry the length the slider shows, which follows it while it moves), and the longest In and Out it can take now ([maxInUs], [maxOutUs]).
 */
@Immutable
data class AnimatePanelUi(
    val itemId: String,
    val tab: TextAnimKind,
    val animIn: TextAnim?,
    val animOut: TextAnim?,
    val animLoop: TextAnim?,
    val maxInUs: Long,
    val maxOutUs: Long,
) {
    /** The animation of the open tab, or null (None is chosen). */
    val current: TextAnim? get() = animationOf(tab)

    fun animationOf(kind: TextAnimKind): TextAnim? = when (kind) {
        TextAnimKind.IN -> animIn
        TextAnimKind.OUT -> animOut
        TextAnimKind.LOOP -> animLoop
    }

    fun maxUsOf(kind: TextAnimKind): Long = if (kind == TextAnimKind.IN) maxInUs else maxOutUs
}

/**
 * The Looks sheet of caption [itemId] (spec → The Looks sheet): [sample] is the user's own words as the tiles show them (first 14 characters), [currentLookId] the look the
 * caption has now, which is ringed (null when it was edited by hand), and [frame] the picture under the tiles, once it has arrived.
 */
@Immutable
data class LooksSheetUi(
    val itemId: String,
    val sample: String,
    val currentLookId: String?,
    val frame: TextLookFrame? = null,
)

/** The clip's frame at the caption's midpoint, the same for all ten tiles. */
@Immutable
class TextLookFrame(val picture: SceneBitmap)
