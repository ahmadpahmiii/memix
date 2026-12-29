package app.memix.core.model.project

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.serialization.Serializable

/** One lamp in front of a photo (L-66). [x] and [y] are shares of the width and height of the photo's file, like a [FaceShape]'s points; it may be a little beside the photo. */
@Serializable
data class Lamp(val x: Float, val y: Float, val color: ArgbColor)

/**
 * New light on a photo (L-66), begun with the [LightLook] named [id]. All from 0 to 1: how bright the [lamps] are, how far they reach, and how dark it gets where they don't. [faces] are the lines of the faces in the photo, so the
 * light has a nose and cheeks to fall on; without one it falls on a flat picture.
 */
@Serializable
data class PhotoLight(
    val id: String,
    val lamps: List<Lamp>,
    val strength: Float,
    val reach: Float,
    val dark: Float,
    val faces: List<FaceShape> = emptyList(),
)

/**
 * The ready-made lights, as tiles in this order. Lamps are placed from the middle of the biggest face, in half face heights to the right and down as the photo is shown.
 */
enum class LightLook(val id: String, val strength: Float, val reach: Float, val dark: Float, vararg val lamps: LampPlace) {
    SOFT("soft", 0.5f, 0.6f, 0.1f, LampPlace(-1.1f, -1.2f, 0xFFFFF1E0)),
    WINDOW("window", 0.65f, 0.55f, 0.4f, LampPlace(-2f, -0.4f, 0xFFE3EFFF)),
    SUNSET("sunset", 0.7f, 0.7f, 0.35f, LampPlace(2f, -0.3f, 0xFFFF9500)),
    SCARY("scary", 0.7f, 0.35f, 0.8f, LampPlace(0f, 1.7f, 0xFFFFE2B0)),
    STAGE("stage", 0.8f, 0.4f, 0.85f, LampPlace(0f, -1.3f, 0xFFFFFFFF)),
    NEON("neon", 0.75f, 0.6f, 0.65f, LampPlace(-1.9f, -0.2f, 0xFFFF3D9A), LampPlace(1.9f, -0.2f, 0xFF18C8FF)),
    POLICE("police", 0.85f, 0.6f, 0.7f, LampPlace(-1.9f, 0f, 0xFFFF3B30), LampPlace(1.9f, 0f, 0xFF0A84FF)),
    ;

    class LampPlace(val right: Float, val down: Float, val color: Long)
}

/** The way back from [toShown]: which share of the file's sides the point ([x], [y]) of the picture this edit shows, drawn [width] x [height], is. */
fun ImageEdit.toFile(x: Float, y: Float, width: Int, height: Int): Pair<Float, Float> {
    val frameWidth = width / crop.width
    val frameHeight = height / crop.height
    val isOnItsSide = quarterTurns % 2 != 0
    val zoom = if (straighten != 0f) straightenScale(straighten, frameWidth / frameHeight) else 1f
    val angle = straighten * PI.toFloat() / 180f
    val dx = (x - (0.5f - crop.left) * frameWidth) / zoom
    val dy = (y - (0.5f - crop.top) * frameHeight) / zoom
    var fileX = dx * cos(angle) + dy * sin(angle)
    var fileY = dy * cos(angle) - dx * sin(angle)
    if (flipV) fileY = -fileY
    if (flipH) fileX = -fileX
    repeat(quarterTurns) { fileX = fileY.also { fileY = -fileX } }
    return fileX / (if (isOnItsSide) frameHeight else frameWidth) + 0.5f to fileY / (if (isOnItsSide) frameWidth else frameHeight) + 0.5f
}
