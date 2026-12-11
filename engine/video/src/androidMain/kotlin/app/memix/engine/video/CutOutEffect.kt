package app.memix.engine.video

import android.content.Context
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import app.memix.core.model.project.CutOutVideoCatalog
import app.memix.core.model.project.Retime
import java.nio.ByteBuffer

/**
 * The removed background of a clip (P4-13) as one fragment pass over the file's own picture, first in the clip's chain, so the crop, turns and mirrors that
 * follow move picture and cut together. It multiplies the picture's alpha by the cached person mask of the frame being drawn; a frame with no mask yet
 * (the cut is still running, or the cache was cleared) is drawn whole, so "frames not done yet show the original".
 *
 * Frame times reach the effect as composition times ([clipStartUs] is where the clip starts); [cutOut] and [retime] turn them into the original file's time,
 * which picks the mask frame. The mask is the model's 256-pixel answer, sampled bilinearly: this is the low-resolution mask (13a); the export reads the same
 * frames until P4-13b refines them at the output size.
 */
@OptIn(UnstableApi::class)
internal class CutOutEffect(
    private val cutOut: ClipCutOut,
    private val retime: Retime,
    private val clipStartUs: Long,
    private val masks: CutOutMaskReader,
) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): BaseGlShaderProgram = CutOutProgram(cutOut, retime, clipStartUs, masks, useHdr)
}

@OptIn(UnstableApi::class)
private class CutOutProgram(
    private val cutOut: ClipCutOut,
    private val retime: Retime,
    private val clipStartUs: Long,
    private val masks: CutOutMaskReader,
    useHdr: Boolean,
) : BaseGlShaderProgram(useHdr, 1) {
    private val program = GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
    private var maskTexture = 0
    private var uploadedIndex = NONE
    private var uploadedSize = 0
    private var upload: ByteBuffer? = null
    private val edge = floatArrayOf(CutOutVideoCatalog.thresholdOf(cutOut.settings.edgeSize), CutOutVideoCatalog.halfRampOf(cutOut.settings.softness))

    init {
        program.setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE)
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size = Size(inputWidth, inputHeight)

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        val index = CutOutVideoCatalog.indexAt(cutOut.sourceTimeAt(retime, presentationTimeUs - clipStartUs))
        val shown = if (bindMask(index)) 1f else 0f
        try {
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            // With no mask the second sampler still needs a texture bound; the shader ignores it.
            program.setSamplerTexIdUniform("uMaskSampler", if (maskTexture != 0) maskTexture else inputTexId, 1)
            program.setFloatUniform("uMaskOn", shown)
            program.setFloatsUniform("uEdge", edge)
            program.bindAttributesAndUniforms()
            // The pass writes the alpha itself: a blend state left on by an earlier effect would mix it with the old texture contents.
            GLES20.glDisable(GLES20.GL_BLEND)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, VERTEX_COUNT)
            GlUtil.checkGlError()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    // Puts frame [index]'s mask in the mask texture (once per frame index); false when it hasn't been cut.
    private fun bindMask(index: Int): Boolean {
        val mask = masks.maskAt(index) ?: return false
        if (maskTexture == 0) maskTexture = createMaskTexture()
        if (uploadedIndex == index) return true
        val size = mask.alpha.size
        val buffer = upload?.takeIf { uploadedSize == size } ?: ByteBuffer.allocateDirect(size).also { upload = it; uploadedSize = size }
        buffer.clear()
        buffer.put(mask.alpha)
        buffer.flip()
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + MASK_UNIT)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, maskTexture)
        // Rows of one byte: a width that isn't a multiple of 4 would otherwise skew each row.
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE, mask.width, mask.height, 0, GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, buffer)
        // Back to the default, so no later upload (Media3's own) reads its rows with this one's alignment.
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, DEFAULT_UNPACK_ALIGNMENT)
        uploadedIndex = index
        return true
    }

    private fun createMaskTexture(): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + MASK_UNIT)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        return ids[0]
    }

    override fun release() {
        super.release()
        try {
            program.delete()
            if (maskTexture != 0) GLES20.glDeleteTextures(1, intArrayOf(maskTexture), 0)
            maskTexture = 0
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    private companion object {
        const val VERTEX_COUNT = 4
        const val MASK_UNIT = 1
        const val NONE = -1
        const val DEFAULT_UNPACK_ALIGNMENT = 4

        const val VERTEX_SHADER = """
attribute vec4 aFramePosition;
varying vec2 vTexSamplingCoord;
void main() {
  gl_Position = aFramePosition;
  vTexSamplingCoord = aFramePosition.xy * 0.5 + 0.5;
}
"""

        // The mask's first row is the picture's top, a texture's first row is its bottom: sampled upside down.
        const val FRAGMENT_SHADER = """
precision highp float;
uniform sampler2D uTexSampler;
uniform sampler2D uMaskSampler;
uniform float uMaskOn;
uniform vec2 uEdge;
varying vec2 vTexSamplingCoord;
void main() {
  vec4 src = texture2D(uTexSampler, vTexSamplingCoord);
  float person = texture2D(uMaskSampler, vec2(vTexSamplingCoord.x, 1.0 - vTexSamplingCoord.y)).r;
  float kept = mix(1.0, smoothstep(uEdge.x - uEdge.y, uEdge.x + uEdge.y, person), uMaskOn);
  gl_FragColor = vec4(src.rgb, src.a * kept);
}
"""
    }
}
