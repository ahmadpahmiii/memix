package app.memix.core.model.project

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.serialization.Serializable

/**
 * What one slider of the Face tool changes (L-17 funny faces, L-60 retouch): from -1 (smaller, narrower, a sad mouth) to 1, or from 0 to 1 for the
 * last three, which change the face's colors and not its shape. The sliders go far past natural on purpose.
 */
@Serializable
enum class FacePart(val range: ClosedFloatingPointRange<Float> = -1f..1f) {
    HEAD, WIDTH, LENGTH, FOREHEAD, JAW, EYES, NOSE, MOUTH, SMILE, SMOOTH(0f..1f), EYE_LIGHT(0f..1f), TEETH(0f..1f);

    /** True when it moves the picture, false when it only colors it. */
    val movesPicture: Boolean get() = this < SMOOTH
}

/** The ready-made funny faces (L-17), as tiles in this order: each is the shape sliders at once. Their ids are saved nowhere, only logged. */
enum class FunnyFace(val id: String, vararg amounts: Pair<FacePart, Float>) {
    BIG_EYES("big_eyes", FacePart.EYES to 1f),
    BIG_HEAD("big_head", FacePart.HEAD to 1f),
    TINY_HEAD("tiny_head", FacePart.HEAD to -1f),
    BIG_MOUTH("big_mouth", FacePart.MOUTH to 1f, FacePart.JAW to 0.4f),
    BIG_NOSE("big_nose", FacePart.NOSE to 1f),
    LONG("long", FacePart.LENGTH to 1f, FacePart.WIDTH to -0.3f),
    FLAT("flat", FacePart.LENGTH to -0.9f, FacePart.WIDTH to 0.5f),
    BIG_BRAIN("big_brain", FacePart.FOREHEAD to 1f, FacePart.HEAD to 0.3f, FacePart.JAW to -0.5f),
    BIG_JAW("big_jaw", FacePart.JAW to 1f, FacePart.EYES to -0.4f, FacePart.FOREHEAD to -0.3f, FacePart.LENGTH to 0.3f),
    ALIEN("alien", FacePart.EYES to 1f, FacePart.JAW to -1f, FacePart.FOREHEAD to 0.8f, FacePart.MOUTH to -0.8f, FacePart.NOSE to -0.8f),
    BABY("baby", FacePart.EYES to 0.7f, FacePart.FOREHEAD to 0.6f, FacePart.NOSE to -0.6f, FacePart.MOUTH to -0.4f, FacePart.LENGTH to -0.4f, FacePart.WIDTH to 0.3f),
    TINY_FACE("tiny_face", FacePart.EYES to -0.9f, FacePart.NOSE to -0.7f, FacePart.MOUTH to -0.9f, FacePart.WIDTH to 0.4f),
    SMILE("smile", FacePart.SMILE to 1f, FacePart.EYES to 0.2f),
    SAD("sad", FacePart.SMILE to -1f, FacePart.EYES to 0.5f),
    ;

    val amounts: Map<FacePart, Float> = mapOf(*amounts)
}

/**
 * The lines of a face in a photo, as the phone found them. Every list is x, y, x, y... in shares of the width and height of the photo's file, so crop,
 * turns, mirrors and straighten need no change here ([ImageEdit.toShown]). They say where a face is, not whose, and stay in the draft on the phone.
 */
@Serializable
data class FaceShape(
    /** All around the face, the forehead too. */
    val outline: List<Float>,
    /** Around each of the two eyes. */
    val eyes: List<List<Float>>,
    /** Around, or along, each of the two eyebrows. */
    val brows: List<List<Float>>,
    /** Around the lips. */
    val lips: List<Float>,
    /** Around what the lips leave open. */
    val mouth: List<Float>,
    /** One side of the nose, its tip, its other side. */
    val nose: List<Float>,
)

/** One changed face of a photo; [amounts] has the parts that aren't 0. */
@Serializable
data class FaceEdit(val shape: FaceShape, val amounts: Map<FacePart, Float> = emptyMap()) {
    fun amountOf(part: FacePart): Float = amounts[part] ?: 0f
}

/**
 * The [points] (x, y, x, y... in shares of the file's sides) in pixels of the picture this edit shows, drawn [width] x [height]: turned, mirrored,
 * straightened and cropped as `drawPictureWithEdit` draws it. A point outside the crop lands outside the picture.
 */
fun ImageEdit.toShown(points: List<Float>, width: Int, height: Int): FloatArray {
    val frameWidth = width / crop.width
    val frameHeight = height / crop.height
    val isOnItsSide = quarterTurns % 2 != 0
    val fileWidth = if (isOnItsSide) frameHeight else frameWidth
    val fileHeight = if (isOnItsSide) frameWidth else frameHeight
    val zoom = if (straighten != 0f) straightenScale(straighten, frameWidth / frameHeight) else 1f
    val angle = straighten * PI.toFloat() / 180f
    val cosine = cos(angle) * zoom
    val sine = sin(angle) * zoom
    return FloatArray(points.size).also { shown ->
        for (at in 0 until points.size - 1 step 2) {
            var x = (points[at] - 0.5f) * fileWidth
            var y = (points[at + 1] - 0.5f) * fileHeight
            repeat(quarterTurns) { x = -y.also { y = x } }
            if (flipH) x = -x
            if (flipV) y = -y
            shown[at] = x * cosine - y * sine + (0.5f - crop.left) * frameWidth
            shown[at + 1] = x * sine + y * cosine + (0.5f - crop.top) * frameHeight
        }
    }
}
