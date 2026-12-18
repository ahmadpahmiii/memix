package app.memix.engine.video

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.toComposeImageBitmap
import app.memix.core.domain.text.CaptionMeasurer
import app.memix.core.model.project.CaptionLook
import app.memix.core.model.project.CaptionStyle
import app.memix.core.model.project.Transform
import app.memix.engine.video.compositor.CaptionPainter
import app.memix.engine.video.compositor.CaptionTypefaces
import app.memix.engine.video.compositor.CoreTextCaptionLayout
import app.memix.engine.video.compositor.CoreTextCaptionMeasurer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo

/**
 * The editor's stand-in for the caption being typed or moved (spec P1-10 → Live editing), drawn with the same Core Text layout and painter as the compositor, so the
 * words and their box, shadow and outline are what the export draws. The picture is made off the main thread (after the fonts are loaded, which is why nothing
 * else keys it) when the words, the style or the canvas change, kept while the next one is made, and only moved while a finger drags (`transform` is read in the
 * draw phase). It is made at twice the canvas pixels, which stays sharp on the stage up to a caption scale of about 2.
 */
@Composable
actual fun CaptionStandIn(
    measurer: CaptionMeasurer,
    text: String,
    style: CaptionStyle,
    transform: () -> Transform,
    canvasWidthPx: Int,
    canvasHeightPx: Int,
    modifier: Modifier,
) {
    // Every measurer this engine binds is its Core Text one.
    val typefaces = (measurer as? CoreTextCaptionMeasurer)?.typefaces ?: return
    val standIn by produceState<StandInPicture?>(null, typefaces, text, style, canvasWidthPx, canvasHeightPx) {
        value = withContext(Dispatchers.Default) { typefaces.prepare(); StandInPicture.make(text, style, canvasWidthPx, canvasHeightPx, typefaces) } ?: value
    }
    Spacer(
        modifier.clipToBounds().drawBehind {
            val picture = standIn ?: return@drawBehind
            val place = transform()
            withTransform({
                scale(size.width / canvasWidthPx, size.height / canvasHeightPx, Offset.Zero)
                translate(place.centerX * canvasWidthPx, place.centerY * canvasHeightPx)
                rotate(place.rotationDegrees, Offset.Zero)
                scale(place.scale, place.scale, Offset.Zero)
                translate(-(picture.blockWidthPx / 2f + picture.marginPx), -(picture.blockHeightPx / 2f + picture.marginPx))
                scale(picture.unitsWide / picture.bitmap.width, picture.unitsHigh / picture.bitmap.height, Offset.Zero)
            }) {
                drawImage(picture.bitmap, filterQuality = FilterQuality.Medium)
            }
        },
    )
}

private class StandInPicture(val bitmap: ImageBitmap, val blockWidthPx: Float, val blockHeightPx: Float, val marginPx: Float, val unitsWide: Float, val unitsHigh: Float) {
    companion object {
        private const val SCALE = 2.0

        fun make(text: String, style: CaptionStyle, canvasWidthPx: Int, canvasHeightPx: Int, typefaces: CaptionTypefaces): StandInPicture? {
            val layout = CoreTextCaptionLayout.make(text, style, canvasWidthPx, canvasHeightPx, CaptionLook.Text, typefaces) ?: return null
            try {
                val picture = CaptionPainter.paint(layout, SCALE, keepPixels = true) ?: return null
                val pixels = picture.pixels ?: return null
                val info = ImageInfo(picture.widthPx, picture.heightPx, ColorType.RGBA_8888, ColorAlphaType.PREMUL)
                val bitmap = Image.makeRaster(info, pixels, picture.widthPx * BYTES_PER_PIXEL).toComposeImageBitmap()
                return StandInPicture(bitmap, layout.blockWidthPx, layout.blockHeightPx, picture.marginPx, picture.unitsWide, picture.unitsHigh)
            } finally {
                layout.close()
            }
        }

        private const val BYTES_PER_PIXEL = 4
    }
}
