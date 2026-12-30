package app.memix.engine.video

import app.memix.core.model.project.BodyEffect
import app.memix.core.model.project.BodyEffectCatalog
import app.memix.core.model.project.CutOutField
import app.memix.core.model.project.CutOutVideoCatalog
import app.memix.core.model.project.VideoCutOut
import kotlin.math.min

/**
 * What the shaders of a body effect (L-54, `engine/video/kernels/shared_body_*.cikernel`) are given for one frame, the same on both phones: [effect] on a clip cut with
 * [settings] by a mask of [maskWidth] x [maskHeight] pixels. The mask's field ends [CutOutVideoCatalog.FIELD_FAR_TEXELS] away from the person, so the light ends just before it.
 */
internal class BodyNumbers(effect: BodyEffect, settings: VideoCutOut, maskWidth: Int, maskHeight: Int) {
    private val shape = BodyEffectCatalog.shapeOf(effect)
    private val reach = min(
        shape.reach,
        (CutOutVideoCatalog.FIELD_FAR_TEXELS - 1f) * CutOutField.texelShareOf(maskWidth, maskHeight) - CutOutVideoCatalog.edgeShiftShareOf(settings.edgeSize),
    )

    /** From, to, soft edge, how white. */
    val line = floatArrayOf(shape.lineFrom, shape.lineTo, BodyEffectCatalog.LINE_SOFTNESS, shape.lineWhite)

    /** Reach, strength, flame, how hot. */
    val glow = floatArrayOf(reach, shape.glow, shape.flame, shape.hot)

    /** How far below a point the light of a flame is looked up. */
    val lift: Float = reach * BodyEffectCatalog.FLAME_LIFT * shape.flame

    val tint = FloatArray(3) { channel -> ((effect.color shr (16 - 8 * channel)).toInt() and 0xFF) / 255f }

    /** The step as a share of the shorter side (0 without copies), how opaque the near and the far ones are, how much of the one color they take. */
    val copies = floatArrayOf(shape.copyStep, shape.copyNear, shape.copyFar, shape.copyTint)
    val hasCopies: Boolean = shape.hasCopies
    val gray: Float = shape.gray
    val dark: Float = shape.dark

    companion object {
        /** A frame [offsetUs] into its clip, in the seconds flames burn by. */
        fun secondsOf(offsetUs: Long): Float = offsetUs / 1_000_000f
    }
}
