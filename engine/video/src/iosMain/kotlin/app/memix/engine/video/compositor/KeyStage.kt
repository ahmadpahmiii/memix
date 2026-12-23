package app.memix.engine.video.compositor

import app.memix.core.domain.project.ChromaKeyMath
import app.memix.core.model.project.ChromaKey
import app.memix.core.model.project.ChromaKeyCatalog
import kotlin.math.sqrt
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreImage.CIImage

/**
 * The green screen of a clip (P4-04): the picture's alpha goes to zero where its colour is near the key's, with a soft edge, and the key's spill is taken out of
 * what is left. The kernel is `ChromaKeyEffect`'s shader ([PictureKernels.chromaKey]); this class turns a [ChromaKey] into its three numbers, once per key (a
 * slider changes the key, a frame doesn't). Render queue only.
 *
 * Android's shader works on the GL texture's values, which are the decoder's RGB; the compositor's pictures are the decoder's BGRA values with no colour
 * management (`SharedCoreImage`), so the same numbers go in and the same come out.
 */
@OptIn(ExperimentalForeignApi::class)
internal class KeyStage(private val once: OnceLog) {
    private var lastKey: ChromaKey? = null
    private var arguments: Array<Any?> = emptyArray()
    private val keyChroma = FloatArray(2)

    /** [picture] with [key] removed, or [picture] as it is when the kernel can't be made. */
    fun apply(picture: CIImage, key: ChromaKey): CIImage {
        val kernel = PictureKernels.chromaKey
        if (kernel == null) {
            once.say("key-kernel", "The green screen kernel was refused: clips are drawn unkeyed")
            return picture
        }
        if (key !== lastKey) {
            lastKey = key
            arguments = argumentsOf(key)
        }
        return kernel.applied(once, "chromaKey", picture, *arguments) ?: picture
    }

    private fun argumentsOf(key: ChromaKey): Array<Any?> {
        ChromaKeyMath.chromaInto(key.colorArgb, keyChroma)
        val length = sqrt(keyChroma[0] * keyChroma[0] + keyChroma[1] * keyChroma[1])
        // A gray key has no direction, so there is no spill to take out.
        val directionX = if (length > MIN_KEY_CHROMA) keyChroma[0] / length else 0f
        val directionY = if (length > MIN_KEY_CHROMA) keyChroma[1] / length else 0f
        return arrayOf(
            vector2(keyChroma[0], keyChroma[1]),
            vector2(directionX, directionY),
            vector2(ChromaKeyCatalog.toleranceOf(key.strength), ChromaKeyCatalog.featherOf(key.strength, key.softness)),
        )
    }

    private companion object {
        const val MIN_KEY_CHROMA = 1e-4f
    }
}
