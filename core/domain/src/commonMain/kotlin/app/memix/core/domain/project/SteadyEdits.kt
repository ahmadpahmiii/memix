package app.memix.core.domain.project

import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.model.project.ShakePath
import app.memix.core.model.project.SteadyLevel
import app.memix.core.model.project.SteadyMoves
import app.memix.core.model.project.SteadyVideo
import app.memix.core.model.project.geometry
import kotlin.math.hypot
import kotlin.math.max

/*
 * Steady video (L-58, spec docs/ux/specs/L-58-steady-video.md): the camera's shake is measured once in the file and taken out while the clip is drawn. It is done on the file's own picture, after
 * the censors and the removed background and before the crop, so everything after it works on a picture that stands still. Length-neutral: nothing moves on the timeline.
 */

/** The video clip [itemId], main or overlay, that can be steadied; null for a photo, a frozen frame and anything else. */
fun Project.steadyClip(itemId: String): MediaClip? = speedClip(itemId)

/** The measured shake that covers what [clip] plays, with its id: its own, or that of another clip cut from the same recording. */
fun Project.shakeFor(clip: MediaClip): Pair<String, ShakePath>? {
    val ids = mediaClips().filter { it.source == clip.source }.mapNotNull { it.steady?.shakeId }
    return (listOfNotNull(clip.steady?.shakeId) + ids).firstNotNullOfOrNull { id ->
        shakes[id]?.takeIf { it.fromUs <= clip.trimInUs && it.toUs >= clip.trimOutUs }?.let { id to it }
    }
}

/** The clips that were trimmed longer than the part of their file the shake was measured in: the rest of them plays as filmed. */
fun Project.partlySteadyClips(): Set<String> = mediaClips().filter { it.steady != null && shakeFor(it) == null }.map { it.id }.toSet()

/** Steadies clip [itemId] at [level] by the shake in [path], kept as [shakeId]; unchanged when it can't be. */
fun Project.steadyVideo(itemId: String, level: SteadyLevel, shakeId: String, path: ShakePath): Project {
    if (steadyClip(itemId) == null) return this
    return copy(shakes = shakes + (shakeId to path)).withSteady(itemId, SteadyVideo(level, shakeId))
}

/** Clip [itemId] as it was filmed again. */
fun Project.removeSteady(itemId: String): Project = withSteady(itemId, null)

private fun Project.withSteady(itemId: String, steady: SteadyVideo?): Project {
    val (track, item) = findItem(itemId) ?: return this
    if (item !is MediaClip || item.steady == steady) return this
    return replaceTrack(track.copy(items = track.items.map { if (it.id == itemId) item.copy(steady = steady) else it }))
}

/** The project without the measured shake (L-58) and eyes (L-68) that no clip goes by any more. */
internal fun Project.withoutUnusedMeasures(): Project {
    if (shakes.isEmpty() && eyes.isEmpty()) return this
    val clips = mediaClips()
    val usedShakes = clips.mapNotNull { it.steady?.shakeId }.toSet()
    val usedEyes = clips.mapNotNull { it.eyeContact?.eyesId }.toSet()
    return copy(shakes = shakes.filterKeys { it in usedShakes }, eyes = eyes.filterKeys { it in usedEyes })
}

internal fun Project.mediaClips(): List<MediaClip> = video?.tracks.orEmpty().flatMap { it.items }.filterIsInstance<MediaClip>()

/** What is done to each picture of [clip] to keep it steady; null when it plays as filmed. */
fun Project.steadyMovesOf(clip: MediaClip): SteadyMoves? = clip.steady?.let { shakes[it.shakeId]?.steadied(it.level) }

/** Where a point of the picture [clip] draws at [atUs] was filmed, and back: both count in the picture after the clip's crop, turns and mirrors, as the spots do. */
internal class SteadyPlace private constructor(private val clip: MediaClip, private val file: PixelSize, private val numbers: FloatArray) {
    private val longSide = max(file.widthPx, file.heightPx).toFloat()

    /** How much larger something filmed is drawn. */
    val growth: Float = 1f / hypot(numbers[0], numbers[1])

    fun toFilmed(drawn: PicturePoint): PicturePoint = mapped(drawn) { u, v -> numbers[0] * u - numbers[1] * v + numbers[2] to numbers[1] * u + numbers[0] * v + numbers[3] }

    fun toDrawn(filmed: PicturePoint): PicturePoint = mapped(filmed) { u, v ->
        val x = u - numbers[2]
        val y = v - numbers[3]
        val size = numbers[0] * numbers[0] + numbers[1] * numbers[1]
        (numbers[0] * x + numbers[1] * y) / size to (-numbers[1] * x + numbers[0] * y) / size
    }

    // The picture is steadied as the file has it, so the point goes there and back; [move] gets it from the middle, in shares of the longer side.
    private inline fun mapped(point: PicturePoint, move: (Float, Float) -> Pair<Float, Float>): PicturePoint {
        val own = clip.geometry.toSourcePoint(point)
        val (u, v) = move((own.u - HALF) * file.widthPx / longSide, (own.v - HALF) * file.heightPx / longSide)
        return clip.geometry.toShownPoint(PicturePoint(u * longSide / file.widthPx + HALF, v * longSide / file.heightPx + HALF))
    }

    companion object {
        private const val HALF = 0.5f

        /** Null when [clip] plays as filmed. */
        fun of(project: Project, clip: MediaClip, atUs: Long): SteadyPlace? {
            val moves = project.steadyMovesOf(clip) ?: return null
            val file = clip.source.pixelSize?.takeIf { it.widthPx > 0 && it.heightPx > 0 } ?: return null
            return SteadyPlace(clip, file, FloatArray(SteadyMoves.SIZE).also { moves.at(clip.freeze?.sourceTimeUs ?: sourceTimeOf(clip, atUs), it) })
        }
    }
}
