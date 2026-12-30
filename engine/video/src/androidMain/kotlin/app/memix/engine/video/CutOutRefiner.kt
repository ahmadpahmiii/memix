package app.memix.engine.video

import app.memix.core.model.project.CutOutField
import app.memix.core.model.project.Stroke
import app.memix.core.model.project.StrokeMask
import java.nio.ByteBuffer

/**
 * Turns the cached masks around a frame into the distance field the cut-out shader samples (P4-13b, [CutOutField]): the masks of the neighboring frames are averaged
 * (Steady edges), then measured. The arrays are made once and reused, so a frame costs no allocation once the first one is done. GL thread only.
 *
 * One answer is kept: asking again for the same frame and radius costs nothing, which is what a paused redraw or a second pass over a frame does.
 */
internal class CutOutRefiner(private val reader: CutOutMaskReader) {
    private var frames = arrayOfNulls<ByteArray>(1)
    private var averaged = ByteArray(0)
    private var distances = FloatArray(0)
    private var encoded = ByteArray(0)
    private var shownIndex = NONE
    private var shownRadius = NONE
    private var shownNeighbors = 0
    private var shownWide = false
    private var strokeMask: StrokeMask? = null

    /** The field's bytes, one per mask pixel in [CutOutField] encoding: valid after [prepare] answered true, rewritten by the next [prepare]. Direct, positioned at 0. */
    var bytes: ByteBuffer = ByteBuffer.allocateDirect(0)
        private set

    /** The mask's size, valid after [prepare] answered true. */
    var width = 0
        private set
    var height = 0
        private set

    /** Counts the fields made: the shader's texture is uploaded again when this has moved. */
    var version = 0
        private set

    /**
     * Makes the field of frame [index] averaged over [radius] frames each side; false when frame [index] itself hasn't been cut. A [wide] one is for a body effect, which
     * goes around the brush's [strokes], too.
     */
    fun prepare(index: Int, radius: Int, wide: Boolean, strokes: List<Stroke>): Boolean {
        if (index == shownIndex && radius == shownRadius && wide == shownWide && !neighborsArrived(index, radius)) return true
        val center = reader.maskAt(index) ?: return false
        resize(center.width, center.height, radius)
        for (k in -radius..radius) {
            val mask = if (k == 0) center else reader.maskAt(index + k)?.takeIf { it.width == width && it.height == height }
            frames[k + radius] = mask?.alpha
        }
        shownNeighbors = frames.count { it != null }
        CutOutField.average(frames, averaged)
        if (wide && strokes.isNotEmpty()) strokeMaskOf(strokes).applyTo(averaged)
        CutOutField.distanceField(averaged, width, height, encoded, distances, wide)
        bytes.clear()
        bytes.put(encoded)
        bytes.flip()
        shownIndex = index
        shownRadius = radius
        shownWide = wide
        version++
        return true
    }

    private fun strokeMaskOf(strokes: List<Stroke>): StrokeMask =
        strokeMask?.takeIf { it.strokes === strokes && it.width == width && it.height == height } ?: StrokeMask(strokes, width, height).also { strokeMask = it }

    // Neighbors the cut was still missing when the field was made may have been written since (the work is running): the field is made again then, not before.
    private fun neighborsArrived(index: Int, radius: Int): Boolean {
        if (shownNeighbors >= 2 * radius + 1) return false
        var present = 0
        for (k in -radius..radius) if (reader.maskAt(index + k) != null) present++
        return present > shownNeighbors
    }

    private fun resize(newWidth: Int, newHeight: Int, radius: Int) {
        if (frames.size != 2 * radius + 1) frames = arrayOfNulls(2 * radius + 1)
        width = newWidth
        height = newHeight
        val count = newWidth * newHeight
        if (averaged.size == count) return
        averaged = ByteArray(count)
        distances = FloatArray(count)
        encoded = ByteArray(count)
        bytes = ByteBuffer.allocateDirect(count)
        shownIndex = NONE
    }

    private companion object {
        const val NONE = Int.MIN_VALUE
    }
}
