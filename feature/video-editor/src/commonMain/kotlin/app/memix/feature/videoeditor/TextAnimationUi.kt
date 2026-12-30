package app.memix.feature.videoeditor

import androidx.compose.runtime.Immutable
import app.memix.core.model.project.TextAnim
import app.memix.core.model.project.TextAnimKind
import app.memix.core.model.project.TextAnimationCatalog
import app.memix.core.ui.scene.SceneBitmap

/**
 * The Animate panel of item [itemId], a caption or since L-43 a clip, an overlay or a sticker (spec docs/ux/specs/P4-11-text-animations-and-looks.md → The Animate panel): the open [tab], its three animations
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
    /** A caption, whose letters can also show one by one. */
    val hasLetters: Boolean,
    /** A transition plays at the clip's start or end, so its own In or Out doesn't (L-43). */
    val transitionIn: Boolean = false,
    val transitionOut: Boolean = false,
) {
    /** The animations of the open tab, in tile order. */
    val choices: List<String> get() = TextAnimationCatalog.idsOf(tab).filter { hasLetters || !TextAnimationCatalog.revealsLetters(it) }

    /** Whether the open tab's animation gives way to a transition. */
    val waitsForTransition: Boolean get() = (tab == TextAnimKind.IN && transitionIn) || (tab == TextAnimKind.OUT && transitionOut)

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
