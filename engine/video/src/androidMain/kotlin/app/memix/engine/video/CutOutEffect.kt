package app.memix.engine.video

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLUtils
import androidx.annotation.OptIn
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import app.memix.core.model.project.CutOutField
import app.memix.core.model.project.CutOutVideoCatalog
import app.memix.core.model.project.Retime
import kotlin.math.min

/**
 * The removed background of a clip (P4-13) as one fragment pass over the file's own picture, first in the clip's chain, so the crop, turns and mirrors that
 * follow move picture and cut together. It multiplies the picture's alpha by the person's cut at the frame being drawn; a frame with no mask yet (the cut is still
 * running, or the cache was cleared) is drawn whole, so "frames not done yet show the original".
 *
 * The cut is a signed distance field made from the cached masks of the frames around it ([CutOutRefiner], [CutOutField]): the shader reads the distance to the edge at
 * every output pixel, so the alpha ramp (Edge softness), the shift (Edge size) and the brush strokes are all measured on the picture being drawn, not on the model's
 * 256-pixel answer, and the preview and the export draw the same edge. The export alone adds the guided step ([CutOutMaskSource.guided]): the edge is nudged,
 * by at most 0.3% of the shorter side, toward the colors of the full-resolution frame on either side of it.
 *
 * Frame times reach the effect as composition times ([clipStartUs] is where the clip starts); [cutOut] and [retime] turn them into the original file's time,
 * which picks the mask frame. The settings are the plan's, or the live ones while a slider moves ([CutOutMaskSource.settingsOf]). With a body effect (L-54) a second program
 * draws the person with it, on their own background or on nothing.
 */
@OptIn(UnstableApi::class)
internal class CutOutEffect(
    private val cutOut: ClipCutOut,
    private val retime: Retime,
    private val clipStartUs: Long,
    private val masks: CutOutMaskReader,
    private val source: CutOutMaskSource,
) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): BaseGlShaderProgram = CutOutProgram(cutOut, retime, clipStartUs, CutOutRefiner(masks), source, useHdr)
}

@OptIn(UnstableApi::class)
private class CutOutProgram(
    private val cutOut: ClipCutOut,
    private val retime: Retime,
    private val clipStartUs: Long,
    private val refiner: CutOutRefiner,
    private val source: CutOutMaskSource,
    useHdr: Boolean,
) : BaseGlShaderProgram(useHdr, 1) {
    private val plain = programOf(CutOutShaders.CUT_OUT)
    private var withBody: GlProgram? = null
    private var pictureWidth = 0
    private var pictureHeight = 0
    private var fieldTexture = 0
    private var uploadedVersion = NONE
    private var fieldWidth = 0
    private var fieldHeight = 0
    private var strokeTexture = 0
    private var strokesTried = false
    private val ramp = FloatArray(RAMP_VALUES)
    private val texel = FloatArray(2)

    private fun programOf(fragment: String): GlProgram = GlProgram(CutOutShaders.VERTEX, fragment).apply {
        setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE)
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        pictureWidth = inputWidth
        pictureHeight = inputHeight
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        val settings = source.settingsOf(cutOut.itemId, cutOut.settings)
        val offsetUs = presentationTimeUs - clipStartUs
        val index = CutOutVideoCatalog.indexAt(cutOut.sourceTimeAt(retime, offsetUs))
        val shown = prepareField(index, CutOutVideoCatalog.steadyRadiusOf(settings.steady), wide = settings.body != null)
        val body = settings.body?.takeIf { shown }
        val strokes = shown && prepareStrokes()
        try {
            val program = if (body == null) plain else withBody ?: programOf(CutOutShaders.BODY).also { withBody = it }
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            // With no cut the other samplers still need a texture bound; the shader ignores them.
            program.setSamplerTexIdUniform("uFieldSampler", if (shown) fieldTexture else inputTexId, 1)
            program.setSamplerTexIdUniform("uStrokeSampler", if (strokes) strokeTexture else inputTexId, 2)
            program.setFloatUniform("uStrokesOn", if (strokes) 1f else 0f)
            program.setFloatUniform("uGuided", if (source.guided) 1f else 0f)
            ramp[0] = CutOutVideoCatalog.halfRampShareOf(settings.softness)
            ramp[1] = CutOutVideoCatalog.edgeShiftShareOf(settings.edgeSize)
            ramp[2] = if (shown) CutOutField.texelShareOf(refiner.width, refiner.height) else 0f
            ramp[3] = CutOutField.nearSlopeOf(wide = body != null)
            program.setFloatsUniform("uRamp", ramp)
            program.setFloatUniform("uGuideShift", CutOutVideoCatalog.guideShiftShareOf(settings.softness))
            texel[0] = if (shown) 1f / refiner.width else 0f
            texel[1] = if (shown) 1f / refiner.height else 0f
            program.setFloatsUniform("uTexel", texel)
            if (body == null) program.setFloatUniform("uMaskOn", if (shown) 1f else 0f) else setBody(program, BodyNumbers(body, settings, refiner.width, refiner.height), settings.keepsBackground, offsetUs)
            program.bindAttributesAndUniforms()
            // The pass writes the alpha itself: a blend state left on by an earlier effect would mix it with the old texture contents.
            GLES20.glDisable(GLES20.GL_BLEND)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, VERTEX_COUNT)
            GlUtil.checkGlError()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    private fun setBody(program: GlProgram, body: BodyNumbers, keepsBackground: Boolean, offsetUs: Long) {
        val shorter = min(pictureWidth, pictureHeight).toFloat()
        program.setFloatsUniform("uField", floatArrayOf(CutOutField.FAR_SLOPE, body.lift))
        program.setFloatsUniform("uUnits", floatArrayOf(pictureWidth / shorter, pictureHeight / shorter))
        program.setFloatsUniform("uLine", body.line)
        program.setFloatsUniform("uGlow", body.glow)
        program.setFloatsUniform("uTint", body.tint)
        program.setFloatsUniform("uCopies", body.copies)
        program.setFloatsUniform("uBack", floatArrayOf(if (keepsBackground) 1f else 0f, body.gray, body.dark, BodyNumbers.secondsOf(offsetUs)))
    }

    // Puts frame [index]'s distance field in its texture (once per frame and radius); false when the frame hasn't been cut.
    private fun prepareField(index: Int, radius: Int, wide: Boolean): Boolean {
        if (!refiner.prepare(index, radius, wide, cutOut.settings.strokes)) return false
        if (fieldTexture == 0) fieldTexture = createTexture(FIELD_UNIT)
        if (uploadedVersion == refiner.version) return true
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + FIELD_UNIT)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, fieldTexture)
        // Rows of one byte: a width that isn't a multiple of 4 would otherwise skew each row.
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)
        // The first upload (or a mask of another size) makes the storage; the rest only write into it.
        if (refiner.width == fieldWidth && refiner.height == fieldHeight) {
            GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, refiner.width, refiner.height, GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, refiner.bytes)
        } else {
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE, refiner.width, refiner.height, 0, GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, refiner.bytes)
            fieldWidth = refiner.width
            fieldHeight = refiner.height
        }
        // Back to the default, so no later upload (Media3's own) reads its rows with this one's alignment.
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, DEFAULT_UNPACK_ALIGNMENT)
        uploadedVersion = refiner.version
        return true
    }

    // The brush strokes' picture, drawn and uploaded once; false when the clip has none (or its picture size is unknown).
    private fun prepareStrokes(): Boolean {
        if (strokeTexture != 0) return true
        val picture = cutOut.pictureSize
        if (strokesTried || picture == null || cutOut.settings.strokes.isEmpty()) return false
        strokesTried = true
        val bitmap = CutOutStrokes.draw(cutOut.settings.strokes, picture)
        try {
            strokeTexture = createTexture(STROKE_UNIT)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + STROKE_UNIT)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, strokeTexture)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        } finally {
            bitmap.recycle()
        }
        return true
    }

    private fun createTexture(unit: Int): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit)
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
            plain.delete()
            withBody?.delete()
            withBody = null
            GLES20.glDeleteTextures(2, intArrayOf(fieldTexture, strokeTexture), 0)
            fieldTexture = 0
            strokeTexture = 0
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    private companion object {
        const val VERTEX_COUNT = 4
        const val FIELD_UNIT = 1
        const val STROKE_UNIT = 2
        const val NONE = -1
        const val RAMP_VALUES = 4
        const val DEFAULT_UNPACK_ALIGNMENT = 4
    }
}
