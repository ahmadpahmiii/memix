package app.memix.core.domain.eyes

import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.domain.steady.FilmPicture
import app.memix.core.domain.steady.FilmPictures
import app.memix.core.domain.steady.through
import app.memix.core.model.project.EyePair
import app.memix.core.model.project.EyePath
import app.memix.core.model.project.MediaClip
import kotlin.math.abs
import kotlin.math.hypot
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Finds the eyes and the irises of the faces in a video on the device (L-68). `:engine:segmentation` implements it: MediaPipe on Android, Vision on iOS. Nothing leaves the phone. */
interface EyeFinder {
    /** Looks through one video, from one thread, picture after picture; closed at the end. Null when this phone can't. */
    fun watcher(): EyeWatcher?
}

interface EyeWatcher : AutoCloseable {
    /** The eyes of the faces in [picture], in any order; empty when there are none. */
    fun eyesIn(picture: FilmPicture): List<EyePair>
}

/** Follows the eyes of one person through the part of its file that a clip plays (L-68), and a little on either side. [AppError.NotFound] when there is hardly a face, or only small ones. */
class ReadEyesUseCase(private val pictures: FilmPictures, private val finder: EyeFinder, private val dispatcher: CoroutineDispatcher) {
    suspend operator fun invoke(clip: MediaClip, onProgress: (Float) -> Unit): Outcome<EyePath> = withContext(dispatcher) {
        val watcher = finder.watcher() ?: return@withContext Outcome.Failure(AppError.Unexpected(IllegalStateException("No eye finder on this phone")))
        val eyes = mutableListOf<EyePair?>()
        var last: EyePair? = null
        val gone = watcher.use {
            pictures.through(clip, LONG_SIDE_PX, onProgress) { picture ->
                val leastHalfWidth = LEAST_HALF_WIDTH_PX / maxOf(picture.width, picture.height)
                val found = watcher.eyesIn(picture).filter { minOf(it.left.halfWidth, it.right.halfWidth) >= leastHalfWidth }
                // The same person as before when they are still there, or else whoever is nearest to the camera.
                val same = last?.let { before -> found.filter { it.apartFrom(before) < before.width }.minByOrNull { it.apartFrom(before) } } ?: found.maxByOrNull { it.width }
                eyes += same
                if (same != null) last = same
            }
        }
        when {
            gone is Outcome.Failure -> gone
            eyes.count { it != null } < eyes.size * LEAST_SEEN -> Outcome.Failure(AppError.NotFound)
            gone is Outcome.Success -> gone.value.let { Outcome.Success(EyePath.of(it.fromUs, it.toUs, it.timesUs, eyes, it.hasEveryPicture)) }
            else -> Outcome.Failure(AppError.NotFound)
        }
    }

    /** Works out where the person looks in each picture, so that the first frame drawn with it doesn't have to. */
    suspend fun prepare(path: EyePath) {
        withContext(dispatcher) { path.looks }
    }

    // How far apart the eyes are.
    private val EyePair.width: Float get() = hypot(right.leftX - left.rightX, right.leftY - left.rightY) + left.halfWidth + right.halfWidth

    // How far the eyes moved, and grew or shrank, from [other].
    private fun EyePair.apartFrom(other: EyePair): Float =
        hypot(left.leftX + right.rightX - other.left.leftX - other.right.rightX, left.leftY + right.rightY - other.left.leftY - other.right.rightY) / 2 + abs(width - other.width)

    private companion object {
        /** How big the pictures are looked at: a head and shoulders then has a face about 300 pixels wide. */
        const val LONG_SIDE_PX = 960

        /** Half an eye's width in such a picture under which the iris is a few pixels and its place a guess: a face about 60 pixels wide. */
        const val LEAST_HALF_WIDTH_PX = 6f

        /** With eyes in fewer of its pictures than this, a clip has nobody to look at the camera. */
        const val LEAST_SEEN = 0.05f
    }
}
