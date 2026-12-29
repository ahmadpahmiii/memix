package app.memix.engine.segmentation

import app.memix.core.model.project.FaceShape
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.get
import platform.CoreGraphics.CGSizeMake
import platform.Vision.VNFaceLandmarkRegion2D
import platform.Vision.VNFaceLandmarks2D

/** The lines Memix keeps of a face, from Vision's: as shares of the photo's sides, from the upper left corner. Null when Vision left one out. */
@OptIn(ExperimentalForeignApi::class)
internal fun faceShapeOf(face: VNFaceLandmarks2D): FaceShape? {
    val chin = lineOf(face.faceContour).takeIf { it.size >= 6 } ?: return null
    val eyes = listOf(lineOf(face.leftEye), lineOf(face.rightEye))
    val brows = listOf(lineOf(face.leftEyebrow), lineOf(face.rightEyebrow))
    val lips = lineOf(face.outerLips)
    val nose = lineOf(face.nose).chunked(2)
    if (eyes.any { it.isEmpty() } || brows.any { it.isEmpty() } || lips.isEmpty() || nose.isEmpty()) return null
    return FaceShape(chin + foreheadOf(chin, brows.flatten()), eyes, brows, lips, lineOf(face.innerLips), nose.minBy { it[0] } + nose.maxBy { it[0] })
}

/** The x and y of a [region]'s points, as shares of the picture's sides, from the upper left corner. */
@OptIn(ExperimentalForeignApi::class)
internal fun lineOf(region: VNFaceLandmarkRegion2D?): List<Float> {
    val points = region?.pointsInImageOfSize(CGSizeMake(1.0, 1.0)) ?: return emptyList()
    return (0 until region.pointCount.toInt()).flatMap { listOf(points[it].x.toFloat(), (1 - points[it].y).toFloat()) }
}

/**
 * The upper half of a face, which Vision's outline doesn't have ([chin] runs from ear to ear): half an oval over it, as high over the middle of the [brows] as the
 * brows are over the middle between them and the chin. The three parts of a face, hair to brows, brows to nose and nose to chin, are about as high as each other.
 */
private fun foreheadOf(chin: List<Float>, brows: List<Float>): List<Float> {
    val fromX = chin[chin.size - 2]
    val fromY = chin[chin.size - 1]
    val middleX = (chin[0] + fromX) / 2
    val middleY = (chin[1] + fromY) / 2
    val browX = brows.filterIndexed { at, _ -> at % 2 == 0 }.average().toFloat()
    val browY = brows.filterIndexed { at, _ -> at % 2 != 0 }.average().toFloat()
    val lowest = chin.size / 4 * 2
    val topX = browX + (browX - chin[lowest]) / 2
    val topY = browY + (browY - chin[lowest + 1]) / 2
    return (1 until FOREHEAD_POINTS).flatMap { point ->
        val angle = PI.toFloat() * point / FOREHEAD_POINTS
        listOf(middleX + (fromX - middleX) * cos(angle) + (topX - middleX) * sin(angle), middleY + (fromY - middleY) * cos(angle) + (topY - middleY) * sin(angle))
    }
}

private const val FOREHEAD_POINTS = 8
