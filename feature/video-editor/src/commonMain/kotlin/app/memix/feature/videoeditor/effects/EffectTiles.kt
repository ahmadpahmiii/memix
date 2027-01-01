package app.memix.feature.videoeditor.effects

import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import app.memix.core.domain.image.EffectMath
import app.memix.core.model.project.EffectDef
import app.memix.core.ui.scene.ImageToolRenderer
import app.memix.core.ui.scene.SceneBitmap
import app.memix.core.ui.trace.traceWork
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The Effects sheet's tile pictures (spec docs/ux/specs/P4-06-video-effects.md → The grid): the user's frame with each effect at its peak (100%
 * intensity, at the effect's reference time). Each sheet frame owns one cache across tabs. Keep the original
 * one-at-a-time CPU budget even when the grid composes several rows at once.
 */
@Stable
internal class EffectTiles(private val tools: ImageToolRenderer, private val picture: SceneBitmap) {
    private val made = mutableStateMapOf<String, ImageBitmap>()
    private val worker = Mutex()

    fun tileOf(id: String): ImageBitmap? = made[id]

    /** Called from the item's LaunchedEffect. A cancelled item cannot publish a result after the background work. */
    suspend fun load(def: EffectDef) {
        if (!tools.isSupported || made.containsKey(def.id)) return
        worker.withLock {
            if (made.containsKey(def.id)) return
            val tile = withContext(Dispatchers.Default) {
                traceWork("Memix.effectTile") { render(def) }
            } ?: return
            made[def.id] = tile
        }
    }

    private suspend fun render(def: EffectDef): ImageBitmap? {
        val scale = TILE_LONG_SIDE_PX.toFloat() / max(picture.image.width, picture.image.height)
        val width = max(1, (picture.image.width * scale).roundToInt())
        val height = max(1, (picture.image.height * scale).roundToInt())
        val small = ImageBitmap(width, height)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(small), Size(width.toFloat(), height.toFloat())) {
            drawImage(picture.image, dstSize = IntSize(width, height))
        }
        val pixels = IntArray(width * height)
        small.readPixels(pixels)
        EffectMath.apply(def.id, 1f, def.refTimeUs, pixels, width, height)
        return tools.bitmapOf(pixels, width, height)
    }

    private companion object {
        /** The tiles are 104 dp wide; this is sharp on the densest phones and cheap to make. */
        const val TILE_LONG_SIDE_PX = 288
    }
}
