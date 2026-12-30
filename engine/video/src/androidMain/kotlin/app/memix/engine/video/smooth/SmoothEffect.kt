package app.memix.engine.video.smooth

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLES30
import androidx.annotation.OptIn
import androidx.media3.common.GlObjectsProvider
import androidx.media3.common.GlTextureInfo
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import app.memix.engine.video.EffectShaders
import app.memix.engine.video.Target
import app.memix.engine.video.copies.SmoothSlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executor

/**
 * Draws the pictures of a smooth copy (L-59; spec docs/ux/specs/L-59-smooth-slow-motion.md): the file's pictures go in, and out come the ones filmed at [filmedUs] (µs from the first
 * picture's place in the clipped file), evenly spaced at the usual rate. `CopyMaker` gives them their places in the file afterwards.
 */
@OptIn(UnstableApi::class)
internal class SmoothEffect(private val filmedUs: LongArray) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram = SmoothProgram(filmedUs)

    override fun getDurationAfterEffectApplied(durationUs: Long): Long = filmedUs.size * SmoothSlow.PICTURE_US
}

/**
 * One picture in, any number out, which `BaseGlShaderProgram` can't do: each picture is copied into one of two textures of its own and handed back at once, and the pictures between the two
 * go out one after the other, each when the last one has been used. Only then is the next one asked for.
 */
@OptIn(UnstableApi::class)
private class SmoothProgram(private val filmedUs: LongArray) : GlShaderProgram {
    private var inputListener: GlShaderProgram.InputListener = object : GlShaderProgram.InputListener {}
    private var outputListener: GlShaderProgram.OutputListener = object : GlShaderProgram.OutputListener {}
    private var errorListener = GlShaderProgram.ErrorListener { }
    private var errorExecutor = Executor { it.run() }

    private var steps = SmoothSteps(filmedUs)
    private var isLast = false
    private var isEnded = false
    private var hasAskedForInput = false
    private var isOutputUsed = false

    private var surfaces: Surfaces? = null

    override fun setInputListener(inputListener: GlShaderProgram.InputListener) {
        this.inputListener = inputListener
        hasAskedForInput = true
        inputListener.onReadyToAcceptInputFrame()
    }

    override fun setOutputListener(outputListener: GlShaderProgram.OutputListener) {
        this.outputListener = outputListener
    }

    override fun setErrorListener(executor: Executor, errorListener: GlShaderProgram.ErrorListener) {
        errorExecutor = executor
        this.errorListener = errorListener
    }

    override fun queueInputFrame(glObjectsProvider: GlObjectsProvider, inputTexture: GlTextureInfo, presentationTimeUs: Long) = reportingErrors {
        hasAskedForInput = false
        val surfaces = surfaces ?: Surfaces(inputTexture.width, inputTexture.height).also { surfaces = it }
        surfaces.take(inputTexture.texId)
        inputListener.onInputFrameProcessed(inputTexture)
        steps.onPicture(presentationTimeUs)
        moveOn()
    }

    override fun releaseOutputFrame(outputTexture: GlTextureInfo) = reportingErrors {
        isOutputUsed = false
        moveOn()
    }

    override fun signalEndOfCurrentInputStream() = reportingErrors {
        isLast = true
        moveOn()
    }

    // The next picture if one is due, else the next input (or the end).
    private fun moveOn() {
        if (isOutputUsed) return
        val step = steps.take(isLast)
        if (step != null) {
            val output = checkNotNull(surfaces).draw(step)
            isOutputUsed = true
            outputListener.onOutputFrameAvailable(output, step.index * MICROS_PER_SECOND / SmoothSlow.PICTURES_PER_SECOND)
        } else if (isLast) {
            if (!isEnded) outputListener.onCurrentOutputStreamEnded()
            isEnded = true
        } else if (!hasAskedForInput) {
            hasAskedForInput = true
            inputListener.onReadyToAcceptInputFrame()
        }
    }

    override fun flush() {
        steps = SmoothSteps(filmedUs)
        isLast = false
        isEnded = false
        isOutputUsed = false
        inputListener.onFlush()
        hasAskedForInput = true
        inputListener.onReadyToAcceptInputFrame()
    }

    override fun release() {
        try {
            surfaces?.release()
            surfaces = null
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    private inline fun reportingErrors(work: () -> Unit) {
        try {
            work()
        } catch (e: GlUtil.GlException) {
            errorExecutor.execute { errorListener.onError(VideoFrameProcessingException.from(e)) }
        }
    }

    private companion object {
        const val MICROS_PER_SECOND = 1_000_000L
    }
}

/** The textures and passes for pictures of [width] x [height]: the file's last two pictures, a small gray one to read back, how things moved between them, and the one that goes out. */
@OptIn(UnstableApi::class)
private class Surfaces(private val width: Int, private val height: Int) {
    private var before = Target(width, height)
    private var after = Target(width, height)
    private val output = Target(width, height)
    private val outputInfo = GlTextureInfo(output.texture, output.framebuffer, /* rboId= */ androidx.media3.common.C.INDEX_UNSET, width, height)

    private val moves = SmoothShading.smallSizeOf(width, height).let { (w, h) -> PictureMoves(w, h) }
    private val small = Target(moves.width, moves.height)
    private val smallPixels = ByteBuffer.allocateDirect(moves.width * moves.height * RGBA_BYTES)
    private val movesTexture = GlUtil.generateTexture()
    private val movesValues = ByteBuffer.allocateDirect(moves.width * moves.height * RGBA_BYTES * Float.SIZE_BYTES).order(ByteOrder.nativeOrder()).asFloatBuffer()

    // Whether the movement between the two pictures is known, and whether they are one scene at all.
    private var isMeasured = false
    private var isOneScene = false

    private val copy = compiled(EffectShaders.PASSTHROUGH)
    private val shrink = compiled(SmoothShaders.SHRINK)
    private val between = compiled(SmoothShaders.BETWEEN)

    /** Keeps the file's next picture. */
    fun take(texture: Int) {
        before = after.also { after = before }
        copyInto(after, texture)
        moves.onPicture()
        isMeasured = false
    }

    fun draw(step: SmoothSteps.Step): GlTextureInfo {
        if (step.isInBetween) measure()
        when {
            step.share == 1f -> copyInto(output, after.texture)
            // Across a cut the last picture before it stays.
            !step.isInBetween || !isOneScene -> copyInto(output, before.texture)
            else -> {
                between.use()
                between.setSamplerTexIdUniform("uTexSampler", before.texture, 0)
                between.setSamplerTexIdUniform("uAfter", after.texture, 1)
                between.setSamplerTexIdUniform("uMoves", movesTexture, 2)
                between.setFloatUniform("uShare", step.share)
                between.setFloatsUniform("uSmall", floatArrayOf(moves.width.toFloat(), moves.height.toFloat()))
                draw(between, output)
            }
        }
        return outputInfo
    }

    private fun measure() {
        if (isMeasured) return
        isMeasured = true
        val found = moves.find({ grayOf(before) }, { grayOf(after) })
        isOneScene = found != null
        if (found == null) return
        movesValues.clear()
        movesValues.put(found).flip()
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GlUtil.bindTexture(GLES20.GL_TEXTURE_2D, movesTexture, GLES20.GL_LINEAR)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES30.GL_RGBA16F, moves.width, moves.height, 0, GLES20.GL_RGBA, GLES20.GL_FLOAT, movesValues)
        GlUtil.checkGlError()
    }

    // The rows come bottom up, as GL counts them, and the movement goes back up the same way, so nothing has to be turned around.
    private fun grayOf(picture: Target): FloatArray {
        shrink.use()
        shrink.setSamplerTexIdUniform("uTexSampler", picture.texture, 0)
        shrink.setFloatsUniform("uTexel", floatArrayOf(1f / moves.width, 1f / moves.height))
        draw(shrink, small)
        smallPixels.clear()
        GLES20.glReadPixels(0, 0, small.width, small.height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, smallPixels)
        GlUtil.checkGlError()
        return FloatArray(small.width * small.height) { (smallPixels.get(it * RGBA_BYTES).toInt() and 0xFF).toFloat() }
    }

    private fun copyInto(target: Target, texture: Int) {
        copy.use()
        copy.setSamplerTexIdUniform("uTexSampler", texture, 0)
        draw(copy, target)
    }

    private fun draw(program: GlProgram, target: Target) {
        GlUtil.focusFramebufferUsingCurrentContext(target.framebuffer, target.width, target.height)
        // Every pass writes the whole picture: a blend state left on by an earlier effect would mix it with what the target held.
        GLES20.glDisable(GLES20.GL_BLEND)
        program.bindAttributesAndUniforms()
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, VERTEX_COUNT)
        GlUtil.checkGlError()
    }

    private fun compiled(fragment: String): GlProgram = GlProgram(EffectShaders.VERTEX, fragment).also {
        it.setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE)
    }

    fun release() {
        listOf(copy, shrink, between).forEach { it.delete() }
        listOf(before, after, output, small).forEach { it.release() }
        GlUtil.deleteTexture(movesTexture)
    }

    private companion object {
        const val VERTEX_COUNT = 4
        const val RGBA_BYTES = 4
    }
}

/** The passes of [SmoothEffect]; the iPhone's kernel `smooth_between.cikernel` is the second one line by line. */
internal object SmoothShaders {
    /** A small gray copy: each pixel is the mean of 16 places in the square it stands for. */
    val SHRINK = EffectShaders.HEADER + """
uniform vec2 uTexel;
void main() {
  vec3 sum = vec3(0.0);
  for (int j = 0; j < 4; j++) {
    for (int i = 0; i < 4; i++) {
      sum += texture2D(uTexSampler, vTexSamplingCoord + ((vec2(float(i), float(j)) + 0.5) / 4.0 - 0.5) * uTexel).rgb;
    }
  }
  gl_FragColor = vec4(vec3(dot(sum / 16.0, LUMA)), 1.0);
}
"""

    /**
     * The picture uShare of the way from uTexSampler to uAfter: each pixel looks up where it was in the one and where it will be in the other (found by walking back along the movement three
     * times), and takes more of the one whose movement there and back ends where it began; where something is hidden in one of them, it doesn't.
     */
    val BETWEEN = EffectShaders.HEADER + """
uniform sampler2D uAfter;
uniform sampler2D uMoves;
uniform float uShare;
uniform vec2 uSmall;
float trust(vec2 there, vec2 back) {
  float off = length((there + back) * uSmall) / (${SmoothShading.NEAR_PX} + ${SmoothShading.NEAR_SHARE} * length(there * uSmall));
  return exp(-off * off) + 0.001;
}
void main() {
  vec2 a = vTexSamplingCoord;
  vec2 b = vTexSamplingCoord;
  for (int i = 0; i < 3; i++) {
    a = vTexSamplingCoord - uShare * texture2D(uMoves, a).xy;
    b = vTexSamplingCoord - (1.0 - uShare) * texture2D(uMoves, b).zw;
  }
  vec2 there = texture2D(uMoves, a).xy;
  vec2 back = texture2D(uMoves, b).zw;
  float fromA = (1.0 - uShare) * trust(there, texture2D(uMoves, a + there).zw);
  float fromB = uShare * trust(back, texture2D(uMoves, b + back).xy);
  gl_FragColor = vec4((texture2D(uTexSampler, a).rgb * fromA + texture2D(uAfter, b).rgb * fromB) / (fromA + fromB), 1.0);
}
"""
}
