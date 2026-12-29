package app.memix.feature.photoeditor

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import app.memix.core.model.project.CutOutCatalog
import app.memix.core.model.project.DrawCatalog
import app.memix.core.model.project.Stroke
import app.memix.core.model.project.StrokeMode

/**
 * What the Erase object screen has done so far (L-16, spec docs/ux/specs/L-16-erase-object.md): the paint on the picture, the places already filled, and the screen's
 * own undo and redo over both. Undoing an Erase brings its paint back, so more can be painted and tried again. Nothing here is in the project until Apply.
 */
@Stable
internal class EraserEdits(picture: ImageBitmap, private val bitmapOf: suspend (IntArray, Int, Int) -> ImageBitmap?) {
    private sealed interface Step {
        class Painted(val stroke: Stroke) : Step

        class Erased(val patch: PicturePatch, val strokes: List<Stroke>) : Step
    }

    /** The picture as it is now. */
    var picture by mutableStateOf(picture)
        private set
    var strokes by mutableStateOf(emptyList<Stroke>())
        private set

    /** Filling or putting back a place: the brush and the buttons wait. */
    var isBusy by mutableStateOf(false)
        private set

    private val pixels = IntArray(picture.width * picture.height).also { picture.readPixels(it, 0, 0, picture.width, picture.height, 0, picture.width) }
    // ArrayDeque and not ArrayList: taking the last or first one out of an ArrayList needs Android 15.
    private val done = ArrayDeque<Step>()
    private val undone = ArrayDeque<Step>()
    private var erasedAndForgotten = false

    // Counted so the buttons recompose when a step is taken.
    private var steps by mutableIntStateOf(0)

    val canUndo: Boolean get() = steps.let { !isBusy && done.isNotEmpty() }
    val canRedo: Boolean get() = steps.let { !isBusy && undone.isNotEmpty() }
    var hasErased by mutableStateOf(false)
        private set

    /** One step: a finished finger path, as on the cut-out screen ([CutOutEdits.addPath]). */
    fun addPath(sizeIndex: Int, xs: FloatArray, ys: FloatArray, count: Int): Boolean {
        val room = CutOutCatalog.MAX_POINTS - strokes.sumOf { it.pointCount }
        val stroke = DrawCatalog.strokeOf(StrokeMode.ERASE, null, CutOutCatalog.BRUSH_SIZES[sizeIndex], DrawCatalog.simplify(xs, ys, count), room.coerceAtLeast(0))
        if (stroke.pointCount == 0) return false
        strokes = strokes + stroke
        take(Step.Painted(stroke))
        return true
    }

    /** Fills what is painted over, as one step; false when the paint leaves too little of the picture to fill it from. */
    suspend fun erase(): Boolean = whileBusy {
        val painted = strokes
        val patch = erasedPatch(pixels, picture.width, picture.height, painted) ?: return@whileBusy false
        val step = Step.Erased(patch, painted)
        if (!swap(step)) return@whileBusy false
        strokes = emptyList()
        take(step)
        letGoOfOldest()
        true
    }

    suspend fun undo() = whileBusy {
        val step = done.lastOrNull() ?: return@whileBusy
        when (step) {
            is Step.Painted -> strokes = strokes.dropLast(1)
            is Step.Erased -> if (swap(step)) strokes = step.strokes else return@whileBusy
        }
        undone.add(done.removeLast())
        counted()
    }

    suspend fun redo() = whileBusy {
        val step = undone.lastOrNull() ?: return@whileBusy
        when (step) {
            is Step.Painted -> strokes = strokes + step.stroke
            is Step.Erased -> if (swap(step)) strokes = emptyList() else return@whileBusy
        }
        done.add(undone.removeLast())
        counted()
    }

    // The patch goes into the pixels, or the old ones back; a phone that can't make the picture keeps the one it has.
    private suspend fun swap(step: Step.Erased): Boolean {
        step.patch.swapWith(pixels, picture.width)
        val changed = bitmapOf(pixels, picture.width, picture.height)
        if (changed != null) picture = changed else step.patch.swapWith(pixels, picture.width)
        return changed != null
    }

    private fun take(step: Step) {
        done.add(step)
        undone.clear()
        counted()
    }

    private fun counted() {
        hasErased = erasedAndForgotten || done.any { it is Step.Erased }
        steps++
    }

    // The patches of many big erases would fill the memory: the oldest steps can't be undone any more.
    private fun letGoOfOldest() {
        while (done.sumOf { (it as? Step.Erased)?.patch?.pixelCount ?: 0 } > MOST_KEPT_PIXELS && done.size > 1) {
            if (done.removeFirst() is Step.Erased) erasedAndForgotten = true
        }
    }

    private suspend inline fun <T> whileBusy(work: () -> T): T {
        isBusy = true
        try {
            return work()
        } finally {
            isBusy = false
        }
    }

    private companion object {
        const val MOST_KEPT_PIXELS = 8_000_000
    }
}
