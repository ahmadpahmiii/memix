package app.memix.engine.video

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLES30
import android.util.Pair
import androidx.annotation.OptIn
import androidx.media3.common.OverlaySettings
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import app.memix.core.model.project.ClipBlend

/**
 * One layer's place in Media3's compositor, with how it mixes with the layers beneath it (P4-03a; spec docs/ux/specs/P4-03a-blend.md).
 *
 * Media3's compositor has one fixed blend, but it asks each layer for its [getAlphaScale] on its GL thread right before it draws that layer
 * (`DefaultCompositorGlProgram.blendOntoFocusedTexture`, read in 1.11.1 and 1.12.0-beta01), so that is where the blend of this one draw is set. The preview and the export share that
 * code. When a project mixes a layer, every layer is wrapped, the plain ones too: each sets its own blend, so none inherits the last one's.
 *
 * shortcut: leans on the order of calls inside Media3 1.11.1; with every Media3 update check the first phone check of the spec (if the order changes, a mixed overlay covers what is beneath).
 */
@OptIn(UnstableApi::class)
internal class LayerBlend(private val place: OverlaySettings, private val blend: ClipBlend = ClipBlend.NORMAL) : OverlaySettings {
    override fun getAlphaScale(): Float {
        blend.applyToGl()
        // A mixed layer's opacity is already in its picture (BlendEffect): here it would only fade the alpha, which its blend doesn't read.
        return if (blend == ClipBlend.NORMAL) place.alphaScale else 1f
    }

    // Written out: Kotlin's `by` leaves a Java interface's default methods to the interface.
    override fun getBackgroundFrameAnchor(): Pair<Float, Float> = place.backgroundFrameAnchor
    override fun getOverlayFrameAnchor(): Pair<Float, Float> = place.overlayFrameAnchor
    override fun getScale(): Pair<Float, Float> = place.scale
    override fun getRotationDegrees(): Float = place.rotationDegrees
    override fun getHdrLuminanceMultiplier(): Float = place.hdrLuminanceMultiplier
}

/** `ClipBlend`'s recipe as the GPU's fixed blend: source is the overlay faded towards the blend's rest, destination what is beneath. The frame's own alpha is left as it is. */
private fun ClipBlend.applyToGl() {
    if (this == ClipBlend.NORMAL) {
        GLES20.glBlendEquation(GLES20.GL_FUNC_ADD)
        GLES20.glBlendFuncSeparate(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA, GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        return
    }
    GLES20.glBlendEquation(GLES20.GL_FUNC_ADD)
    val blend = when (this) {
        ClipBlend.LIGHTEN -> if (picks(GLES30.GL_MAX)) this else ClipBlend.SCREEN
        ClipBlend.DARKEN -> if (picks(GLES30.GL_MIN)) this else ClipBlend.MULTIPLY
        else -> this
    }
    val (source, beneath) = when (blend) {
        ClipBlend.SCREEN -> GLES20.GL_ONE to GLES20.GL_ONE_MINUS_SRC_COLOR
        ClipBlend.MULTIPLY -> GLES20.GL_ZERO to GLES20.GL_SRC_COLOR
        ClipBlend.TEXTURE -> GLES20.GL_DST_COLOR to GLES20.GL_SRC_COLOR
        ClipBlend.EXCLUSION -> GLES20.GL_ONE_MINUS_DST_COLOR to GLES20.GL_ONE_MINUS_SRC_COLOR
        // The two that pick one don't read the factors.
        ClipBlend.ADD, ClipBlend.LIGHTEN, ClipBlend.DARKEN, ClipBlend.NORMAL -> GLES20.GL_ONE to GLES20.GL_ONE
    }
    GLES20.glBlendFuncSeparate(source, beneath, GLES20.GL_ZERO, GLES20.GL_ONE)
}

// Picking the lighter or the darker needs OpenGL ES 3. Where a graphics driver refuses it, its error is taken here, or Media3's own check would stop the preview and the export.
private fun picks(equation: Int): Boolean {
    GLES20.glBlendEquationSeparate(equation, GLES20.GL_FUNC_ADD)
    return GLES20.glGetError() == GLES20.GL_NO_ERROR
}

/**
 * The last pass of an overlay that mixes with what is beneath it: every pixel fades towards [ClipBlend.rest], the value that changes nothing, by its own alpha (the key, the
 * cut and the mask) times the overlay's opacity at the frame's time ([opacityAt], in the clip's time from [startUs] on). [LayerBlend] then mixes it.
 */
@OptIn(UnstableApi::class)
internal class BlendEffect(private val blend: ClipBlend, private val startUs: Long, private val opacityAt: (relativeUs: Long) -> Float) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): BaseGlShaderProgram = BlendProgram(blend, startUs, opacityAt, useHdr)
}

@OptIn(UnstableApi::class)
private class BlendProgram(blend: ClipBlend, private val startUs: Long, private val opacityAt: (Long) -> Float, useHdr: Boolean) : BaseGlShaderProgram(useHdr, 1) {
    private val program = GlProgram(EffectShaders.VERTEX, FADE).also {
        it.setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE)
        it.setFloatUniform("uRest", blend.rest)
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size = Size(inputWidth, inputHeight)

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            program.setFloatUniform("uOpacity", opacityAt(presentationTimeUs - startUs))
            program.bindAttributesAndUniforms()
            GLES20.glDisable(GLES20.GL_BLEND)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, VERTEX_COUNT)
            GlUtil.checkGlError()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun release() {
        super.release()
        try {
            program.delete()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    private companion object {
        const val VERTEX_COUNT = 4

        const val FADE = EffectShaders.HEADER + """
uniform float uRest;
uniform float uOpacity;
void main() {
  vec4 c = texture2D(uTexSampler, vTexSamplingCoord);
  gl_FragColor = vec4(mix(vec3(uRest), c.rgb, c.a * uOpacity), 1.0);
}
"""
    }
}
