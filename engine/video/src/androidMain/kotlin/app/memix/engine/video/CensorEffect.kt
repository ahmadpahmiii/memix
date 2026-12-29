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
import app.memix.core.model.project.CensorMode
import app.memix.core.model.project.Retime

/**
 * A clip's censors (L-46), the first pass of its chain after the eyes (L-68), so nothing that follows (cut-out, crop, key, look, blurred background, transition) ever sees what is hidden. The picture is copied,
 * then each square is drawn over it as [CensorPatch] says: its small averaged picture, softened for Blur, enlarged; Bar is black. A frame's time is the composition's; [clipStartUs] is where
 * the clip starts in it.
 */
@OptIn(UnstableApi::class)
internal class CensorEffect(private val censors: ClipCensors, private val retime: Retime, private val clipStartUs: Long) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): BaseGlShaderProgram = CensorProgram(censors, retime, clipStartUs, useHdr)
}

@OptIn(UnstableApi::class)
private class CensorProgram(private val censors: ClipCensors, private val retime: Retime, private val clipStartUs: Long, useHdr: Boolean) : BaseGlShaderProgram(useHdr, 1) {
    private val copy = compiled(EffectShaders.PASSTHROUGH)
    private val average = compiled(CensorShaders.AVERAGE)
    private val blur = compiled(EffectShaders.gaussianBlur(CensorPatch.BLUR_REACH_CELLS))
    private val enlarge = compiled(CensorShaders.ENLARGE)
    private var small: Target? = null
    private var softer: Target? = null
    private var width = 0
    private var height = 0

    // Reused every frame.
    private val size = FloatArray(2)
    private val origin = FloatArray(2)
    private val cell = FloatArray(2)
    private val step = FloatArray(2)
    private val outputFramebuffer = IntArray(1)

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        width = inputWidth
        height = inputHeight
        size[0] = inputWidth.toFloat()
        size[1] = inputHeight.toFloat()
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING, outputFramebuffer, 0)
            // Every pass writes all of its channels: a blend state left on by an earlier effect would mix it with what the target held.
            GLES20.glDisable(GLES20.GL_BLEND)
            copy.use()
            copy.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            draw(copy, outputFramebuffer[0], width, height)
            censors.forEachAt(retime, presentationTimeUs - clipStartUs, width, height) { patch -> cover(patch, inputTexId) }
            GlUtil.checkGlError()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    private fun cover(patch: CensorPatch, picture: Int) {
        val hidden = if (patch.mode == CensorMode.BAR) null else hiddenPicture(patch, picture)
        GlUtil.focusFramebufferUsingCurrentContext(outputFramebuffer[0], width, height)
        GLES20.glEnable(GLES20.GL_SCISSOR_TEST)
        // GL counts rows from the bottom.
        GLES20.glScissor(patch.left, height - patch.bottom, patch.right - patch.left, patch.bottom - patch.top)
        if (hidden == null) {
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        } else {
            cell[1] = if (patch.mode == CensorMode.PIXELATE) 1f else 0f
            enlarge.use()
            enlarge.setSamplerTexIdUniform("uTexSampler", hidden.texture, 0)
            enlarge.setFloatsUniform("uSize", size)
            enlarge.setFloatsUniform("uOrigin", origin)
            enlarge.setFloatsUniform("uCell", cell)
            draw(enlarge, outputFramebuffer[0], width, height)
        }
        GLES20.glDisable(GLES20.GL_SCISSOR_TEST)
    }

    // The averaged cells of [patch], softened when it blurs; fills [origin] and the size half of [cell].
    private fun hiddenPicture(patch: CensorPatch, picture: Int): Target {
        val first = small ?: newTarget().also { small = it }
        origin[0] = patch.originX
        origin[1] = patch.originY
        cell[0] = patch.cellPx
        cell[1] = patch.cells.toFloat()
        average.use()
        average.setSamplerTexIdUniform("uTexSampler", picture, 0)
        average.setFloatsUniform("uSize", size)
        average.setFloatsUniform("uOrigin", origin)
        average.setFloatsUniform("uCell", cell)
        draw(average, first.framebuffer, patch.cells, patch.cells)
        if (patch.blurSigmaCells <= 0f) return first
        val second = softer ?: newTarget().also { softer = it }
        soften(patch, first, second, alongX = true)
        soften(patch, second, first, alongX = false)
        return first
    }

    private fun soften(patch: CensorPatch, from: Target, into: Target, alongX: Boolean) {
        step[0] = if (alongX) 1f / CensorPatch.MAX_CELLS else 0f
        step[1] = if (alongX) 0f else 1f / CensorPatch.MAX_CELLS
        blur.use()
        blur.setSamplerTexIdUniform("uTexSampler", from.texture, 0)
        blur.setFloatUniform("uSigma", patch.blurSigmaCells)
        blur.setFloatsUniform("uStep", step)
        draw(blur, into.framebuffer, into.width, into.height)
    }

    private fun draw(program: GlProgram, framebuffer: Int, viewportWidth: Int, viewportHeight: Int) {
        GlUtil.focusFramebufferUsingCurrentContext(framebuffer, viewportWidth, viewportHeight)
        program.bindAttributesAndUniforms()
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, VERTEX_COUNT)
    }

    private fun newTarget() = Target(CensorPatch.MAX_CELLS, CensorPatch.MAX_CELLS)

    private fun compiled(fragment: String): GlProgram = GlProgram(EffectShaders.VERTEX, fragment).also {
        it.setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE)
    }

    override fun release() {
        super.release()
        try {
            listOf(copy, average, blur, enlarge).forEach { it.delete() }
            small?.release()
            softer?.release()
            small = null
            softer = null
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    private companion object {
        const val VERTEX_COUNT = 4
    }
}

/** The censors' own two passes; the small picture's first row is the top one. */
internal object CensorShaders {
    /** Each cell is the mean of its square of the picture. uCell = (its side in pixels, how many a side). */
    val AVERAGE = EffectShaders.HEADER + """
uniform vec2 uSize;
uniform vec2 uOrigin;
uniform vec2 uCell;
void main() {
  vec2 corner = uOrigin + floor(vTexSamplingCoord * uCell.y) * uCell.x;
  vec3 sum = vec3(0.0);
  for (int j = 0; j < ${CensorPatch.TAPS}; j++) {
    for (int i = 0; i < ${CensorPatch.TAPS}; i++) {
      vec2 p = corner + (vec2(float(i), float(j)) + 0.5) * uCell.x / ${CensorPatch.TAPS}.0;
      sum += texture2D(uTexSampler, vec2(p.x / uSize.x, 1.0 - p.y / uSize.y)).rgb;
    }
  }
  gl_FragColor = vec4(sum / ${CensorPatch.TAPS * CensorPatch.TAPS}.0, 1.0);
}
"""

    /** The cells over the picture, as squares or smooth. uCell = (a cell's side in pixels, 1 for squares). */
    val ENLARGE = EffectShaders.HEADER + """
uniform vec2 uSize;
uniform vec2 uOrigin;
uniform vec2 uCell;
void main() {
  vec2 p = vec2(vTexSamplingCoord.x, 1.0 - vTexSamplingCoord.y) * uSize;
  vec2 q = (p - uOrigin) / uCell.x;
  q = mix(q, floor(q) + 0.5, uCell.y);
  gl_FragColor = vec4(texture2D(uTexSampler, q / ${CensorPatch.MAX_CELLS}.0).rgb, 1.0);
}
"""
}
