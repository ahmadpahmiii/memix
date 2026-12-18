package app.memix.engine.video.compositor

import app.memix.core.domain.text.CaptionBlockSize
import app.memix.core.domain.text.CaptionMeasurer
import app.memix.core.model.project.CaptionLook
import app.memix.core.model.project.CaptionStyle

/**
 * The editors' measure of a caption (selection frame, hit test, keeping a caption inside the frame), laid out with the same [CoreTextCaptionLayout] the compositor
 * draws with, so the frame fits the drawn words exactly (the twin of `AndroidCaptionRenderer.measure`). Before [prepare] has finished it measures with the system's
 * bold face. Made per call and let go: laying out a caption is a few milliseconds, which a keystroke can afford; no layout is shared with the render queue.
 */
internal class CoreTextCaptionMeasurer(val typefaces: CaptionTypefaces) : CaptionMeasurer {
    override suspend fun prepare() = typefaces.prepare()

    override fun measure(text: String, style: CaptionStyle, canvasWidthPx: Int, canvasHeightPx: Int, look: CaptionLook): CaptionBlockSize {
        val layout = CoreTextCaptionLayout.make(text, style, canvasWidthPx, canvasHeightPx, look, typefaces) ?: return CaptionBlockSize(0f, 0f)
        try {
            return CaptionBlockSize(layout.blockWidthPx, layout.blockHeightPx)
        } finally {
            layout.close()
        }
    }
}
