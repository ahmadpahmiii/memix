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
import app.memix.core.model.project.Retime

/**
 * A clip whose person looks at the camera (L-68): the very first pass of its chain, on the file's own picture, so a censor still covers the eyes. The picture is copied and a square around each
 * eye is drawn over it by the kernel text both phones share. A frame's time is the composition's; [clipStartUs] is where the clip starts in it.
 */
@OptIn(UnstableApi::class)
internal class EyeContactEffect(private val eyes: ClipByPicture, private val retime: Retime, private val clipStartUs: Long) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): BaseGlShaderProgram = EyeContactProgram(EyePatches(eyes, retime), clipStartUs, useHdr)
}

@OptIn(UnstableApi::class)
private class EyeContactProgram(private val patches: EyePatches, private val clipStartUs: Long, useHdr: Boolean) : BaseGlShaderProgram(useHdr, 1) {
    private val copy = compiled(EffectShaders.PASSTHROUGH)
    private val turned = compiled(SharedShaders.EYE_CONTACT)
    private val size = FloatArray(2)
    private var width = 0
    private var height = 0

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        width = inputWidth
        height = inputHeight
        size[0] = inputWidth.toFloat()
        size[1] = inputHeight.toFloat()
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            // Both passes write all of their channels: a blend state left on by an earlier effect would mix them with what the target held.
            GLES20.glDisable(GLES20.GL_BLEND)
            draw(copy, inputTexId)
            GLES20.glEnable(GLES20.GL_SCISSOR_TEST)
            patches.forEachAt(presentationTimeUs - clipStartUs, width, height) { eye ->
                // GL counts rows from the bottom.
                GLES20.glScissor(eye.left, height - eye.bottom, eye.right - eye.left, eye.bottom - eye.top)
                turned.setFloatsUniform("uSize", size)
                turned.setFloatsUniform("uCorners", eye.corners)
                turned.setFloatsUniform("uLids", eye.lids)
                turned.setFloatsUniform("uLook", eye.look)
                draw(turned, inputTexId)
            }
            GLES20.glDisable(GLES20.GL_SCISSOR_TEST)
            GlUtil.checkGlError()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    private fun draw(program: GlProgram, picture: Int) {
        program.use()
        program.setSamplerTexIdUniform("uTexSampler", picture, 0)
        program.bindAttributesAndUniforms()
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, VERTEX_COUNT)
    }

    private fun compiled(fragment: String): GlProgram = GlProgram(EffectShaders.VERTEX, fragment).also {
        it.setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE)
    }

    override fun release() {
        super.release()
        try {
            copy.delete()
            turned.delete()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    private companion object {
        const val VERTEX_COUNT = 4
    }
}
