package app.memix.engine.video.compositor

import app.memix.core.domain.cutout.CutOutMask
import app.memix.engine.video.ClipCutOut

/** The masks a frame needs: those of the [radius] frames each side of source frame [centreIndex] ([app.memix.core.model.project.CutOutVideoCatalog.indexAt]) of [clip]'s file. */
internal class CutOutNeed(val clip: ClipCutOut, val centreIndex: Int, val radius: Int)

/**
 * Where the compositor reads the cut of a removed background from (P4-13), the twin of Android's `CutOutMaskReader`: the cache folder `:engine:segmentation` writes, laid out by
 * `CutOutCacheLayout` and `CutOutMaskCodec` in `:core:domain`, so the two modules never depend on each other.
 *
 * The render queue never waits for a disk or for Vision (P7-07a): [maskAt] is a lookup in memory and nothing else. The files are read ahead of the frame, off the render queue:
 * the compositor's entry point (on AVFoundation's own thread) calls [ensure] first and queues the frame for drawing when [ensure] says the masks are in memory, so a frame is
 * never drawn whole only because its mask was still on disk, and a paused redraw, a seek and the export all draw what playback does.
 */
internal interface CutOutMaskSource {
    /** The mask of source frame [frameIndex] of [clip]'s file, or null when it isn't in memory (not cut yet, or not read yet). A memory lookup: safe on the render queue. */
    fun maskAt(clip: ClipCutOut, frameIndex: Int): CutOutMask?

    /**
     * Makes sure the masks [needs] ask for are in memory (the ones that exist), then calls [ready], on the caller's thread when they already are and on the source's own
     * queue after reading them otherwise. Also reads a little ahead of the frame in the clip's playing direction, so the next frames are there when asked for.
     */
    fun ensure(needs: List<CutOutNeed>, ready: () -> Unit)

    /** Drops the masks of [clips]' files from memory (a composition was closed, or the app was short of memory); they are read again when asked for. */
    fun release(clips: Collection<ClipCutOut>)
}

/** No cut-out source (tests of the stage, an engine built without one): every frame is drawn whole, which is also what Android draws for a frame that has not been cut. */
internal object NoCutOutMasks : CutOutMaskSource {
    override fun maskAt(clip: ClipCutOut, frameIndex: Int): CutOutMask? = null

    override fun ensure(needs: List<CutOutNeed>, ready: () -> Unit) = ready()

    override fun release(clips: Collection<ClipCutOut>) = Unit
}
