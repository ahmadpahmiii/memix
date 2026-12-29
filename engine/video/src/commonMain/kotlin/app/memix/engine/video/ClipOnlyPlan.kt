package app.memix.engine.video

import app.memix.core.model.project.FrameFit
import app.memix.core.model.project.Transform

/**
 * This plan showing only clip [itemId] over a checkerboard, at its own time (P4-13, spec → View: Checkerboard): every other clip, the overlays, captions, stickers,
 * effects, transitions and sounds are left out, and the transparent places of the cut show the pattern. A main clip stays where it is; an overlay is drawn as a
 * main clip (Fit, centered) so the pattern can go behind it. Returns this plan when no video clip has that id.
 */
internal fun CompositionPlan.withOnlyClip(itemId: String): CompositionPlan {
    val main = mainVideo.filterIsInstance<VisualClip>().firstOrNull { it.itemId == itemId }
    val shown: List<MainVideoSegment> = when {
        main != null -> mainVideo.map { segment -> if (segment is VisualClip && segment.itemId == itemId) segment.copy(transitions = emptyList(), movable = false) else Gap(segment.durationUs) }
        else -> overlayAsMain(itemId) ?: return this
    }
    return copy(
        background = PlanBackground.Checkerboard,
        mainVideo = shown,
        overlays = emptyList(),
        audioLanes = emptyList(),
        captions = emptyList(),
        stickers = emptyList(),
        effects = emptyList(),
        transitionLayer = null,
    )
}

// The overlay as the one main clip, after a gap up to where it starts in its layer and one after it up to the video's end.
private fun CompositionPlan.overlayAsMain(itemId: String): List<MainVideoSegment>? {
    for (layer in overlays) {
        var startUs = 0L
        for (segment in layer.segments) {
            if (segment is OverlayClip && segment.itemId == itemId) {
                val clip = VisualClip(
                    itemId = segment.itemId,
                    source = segment.source,
                    trimInUs = segment.trimInUs,
                    trimOutUs = segment.trimOutUs,
                    fit = FrameFit.FIT,
                    pixelSize = segment.pixelSize,
                    playsOwnAudio = false,
                    volume = 1f,
                    geometry = segment.geometry,
                    transform = Transform(),
                    chromaKey = segment.chromaKey,
                    mask = segment.mask,
                    look = segment.look,
                    cutOut = segment.cutOut,
                    censors = segment.censors,
                    steady = segment.steady,
                    eyes = segment.eyes,
                    speed = segment.speed,
                    speedCurve = segment.speedCurve,
                    reversed = segment.reversed,
                    smoothSlow = segment.smoothSlow,
                )
                val rest = (durationUs - startUs - clip.durationUs).coerceAtLeast(0)
                return listOfNotNull(Gap(startUs).takeIf { startUs > 0 }, clip, Gap(rest).takeIf { rest > 0 })
            }
            startUs += segment.durationUs
        }
    }
    return null
}
