package app.memix.engine.video.compositor

import app.memix.core.domain.Logger
import app.memix.core.domain.media.MediaFiles
import app.memix.core.domain.text.CaptionFontSource
import app.memix.core.model.project.ClipLook
import app.memix.engine.video.CompositionPlan
import app.memix.engine.video.OverlayClip
import app.memix.engine.video.VisualClip

/**
 * What the compositor reads that needs a suspending read to get: the caption fonts, the filters' tables, and where the cut of a removed background comes from. One
 * per app (the Koin graph makes it), shared by every preview and export; loaded before a composition is built ([prepare]), so no frame waits for a file.
 */
internal class CompositorAssets(fonts: CaptionFontSource, files: MediaFiles, logger: Logger, val cutOuts: CutOutMaskSource = NoCutOutMasks) {
    val typefaces = CaptionTypefaces(fonts, logger)
    val luts = LutLibrary(files, logger)

    /** Loads what [plan]'s frames draw with: the caption fonts when it has captions, the tables of the filters its clips use. Off the main thread. */
    suspend fun prepare(plan: CompositionPlan) {
        if (plan.captions.isNotEmpty()) typefaces.prepare()
        luts.load(plan.looks.values.mapNotNull { it.filter?.id }.distinct())
        // The kernels parse their source on first use: do it here, not on the first frame.
        PictureKernels.prepare(plan.chromaKeys.isNotEmpty(), plan.looks.isNotEmpty(), plan.masks.isNotEmpty(), cutOuts = plan.hasCutOuts(), censors = plan.hasCensors(), eyes = plan.hasEyeContact())
        val effectIds = plan.effects.map { it.effectId }.distinct()
        EffectKernels.prepare(effectIds)
        EffectKernels.prepareTables(effectIds)
        TransitionKernels.prepare(plan.mainVideo.filterIsInstance<VisualClip>().flatMap { clip -> clip.transitions.map { it.id } }.distinct())
    }

    private fun CompositionPlan.hasCutOuts(): Boolean =
        mainVideo.filterIsInstance<VisualClip>().any { it.cutOut != null } || overlays.any { layer -> layer.segments.filterIsInstance<OverlayClip>().any { it.cutOut != null } }

    private fun CompositionPlan.hasCensors(): Boolean =
        mainVideo.filterIsInstance<VisualClip>().any { it.censors != null } || overlays.any { layer -> layer.segments.filterIsInstance<OverlayClip>().any { it.censors != null } }

    private fun CompositionPlan.hasEyeContact(): Boolean =
        mainVideo.filterIsInstance<VisualClip>().any { it.eyes != null } || overlays.any { layer -> layer.segments.filterIsInstance<OverlayClip>().any { it.eyes != null } }

    /** Loads the table of [look]'s filter, for the filter strip choosing one the composition wasn't built with. */
    suspend fun prepare(look: ClipLook) = luts.load(listOfNotNull(look.filter?.id))
}
