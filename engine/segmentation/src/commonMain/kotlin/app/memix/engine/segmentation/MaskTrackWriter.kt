package app.memix.engine.segmentation

import app.memix.core.domain.cutout.CutOutMask
import app.memix.core.model.project.CutOutVideoCatalog

/**
 * Turns the model's frame-by-frame answers into the cut that is kept (P4-13; spec → How it is cut → Frames with no person): a frame with a person is written
 * as it is; a run of frames with none that is shorter than [CutOutVideoCatalog.GAP_HOLD_US] between two frames with a person holds the last cut (a missed frame
 * must not flicker); a longer run, or one at the end, is written empty (the person left the shot). A frame the source has no picture for (a 24 fps file on
 * the 30 fps grid) is the previous answer again. Frames are fed in index order. Shared by the Android and iOS cutters (P7-07a), so both keep the same cut.
 */
internal class MaskTrackWriter(private val files: MaskFrameStore) {
    private var lastPerson: CutOutMask? = null
    private var lastAnswer: Pair<CutOutMask, Boolean>? = null
    private var lastIndex = NONE
    private val waiting = ArrayList<Int>()
    private var emptySize: Pair<Int, Int>? = null

    /** Frame [index] was cut: [mask] is the model's answer. */
    fun put(index: Int, mask: CutOutMask, holdsPerson: Boolean) {
        // Indexes the source skipped repeat the previous answer; the first frame has nothing to repeat.
        val previous = lastAnswer
        if (previous != null && lastIndex != NONE) for (skipped in (lastIndex + 1) until index) if (!files.has(skipped)) accept(skipped, previous.first, previous.second)
        accept(index, mask, holdsPerson)
        lastIndex = index
        lastAnswer = mask to holdsPerson
    }

    /**
     * Frame [index] is already in the cache (a resumed run, or a trim outward that re-cuts around frames already cut) and is left as it is. The frames waiting for a
     * person end empty, and nothing carries over the cached block: the first frame after it starts fresh, so no answer is ever copied over a good cached frame.
     */
    fun skipCached(index: Int) {
        finish()
        lastPerson = null
        lastAnswer = null
        lastIndex = NONE
    }

    /** The range is over: frames still waiting for a person to come back are empty. */
    fun finish() {
        waiting.forEach { writeEmpty(it) }
        waiting.clear()
    }

    private fun accept(index: Int, mask: CutOutMask, holdsPerson: Boolean) {
        emptySize = mask.width to mask.height
        if (!holdsPerson) {
            waiting += index
            return
        }
        val held = lastPerson
        val shortGap = waiting.size * CutOutVideoCatalog.FRAME_INTERVAL_US <= CutOutVideoCatalog.GAP_HOLD_US
        for (gap in waiting) if (held != null && shortGap) write(gap, held, true) else writeEmpty(gap)
        waiting.clear()
        write(index, mask, true)
        lastPerson = mask
    }

    private fun writeEmpty(index: Int) {
        val (width, height) = emptySize ?: return
        write(index, CutOutMask(width, height, ByteArray(width * height)), false)
    }

    // A frame that exists is final: it is never rewritten.
    private fun write(index: Int, mask: CutOutMask, holdsPerson: Boolean) {
        if (!files.has(index)) files.write(index, mask, holdsPerson)
    }

    private companion object {
        const val NONE = -1
    }
}
