package app.memix.core.domain.steady

import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.model.project.CameraMove
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.ShakePath
import app.memix.core.model.project.SteadyLevel
import app.memix.core.model.project.SteadyVideo
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Measures how the camera shook in the part of its file that a clip plays (L-58), and a little on either side. */
class ReadShakeUseCase(private val pictures: FilmPictures, private val dispatcher: CoroutineDispatcher) {
    suspend operator fun invoke(clip: MediaClip, onProgress: (Float) -> Unit): Outcome<ShakePath> = withContext(dispatcher) {
        val file = clip.source.cachedCopyPath ?: return@withContext Outcome.Failure(AppError.NotFound)
        val fromUs = (clip.trimInUs - SteadyVideo.MARGIN_US).coerceAtLeast(0)
        val toUs = clip.trimOutUs + SteadyVideo.MARGIN_US
        val times = mutableListOf<Long>()
        val moves = mutableListOf<CameraMove>()
        var meter: ShakeMeter? = null
        var aspect = 1f
        var hasEveryPicture = true
        var percent = 0
        val read = pictures.read(file, fromUs, toUs, ShakeMeter.LONG_SIDE_PX) { picture ->
            if (times.isNotEmpty() && picture.timeUs - times.last() < LEAST_GAP_US) {
                hasEveryPicture = false
                return@read
            }
            val eye = meter ?: ShakeMeter(picture.width, picture.height).also { meter = it }
            aspect = picture.width.toFloat() / picture.height
            // Nothing to hold on to between two pictures (a cut, a dark moment): the camera counts as still there.
            moves += eye.next(picture.levels()) ?: CameraMove.NONE
            times += picture.timeUs
            val now = ((picture.timeUs - fromUs) * PERCENT / (toUs - fromUs)).toInt()
            if (now > percent) {
                percent = now
                onProgress(now / PERCENT.toFloat())
            }
        }
        if (read is Outcome.Failure) return@withContext read
        if (times.size < 2) return@withContext Outcome.Failure(AppError.Unexpected(IllegalStateException("The file has no moving picture there")))
        Outcome.Success(ShakePath.of(fromUs, toUs, times, moves, aspect, hasEveryPicture))
    }

    /** Works out what is done to each picture at [level], so that the first frame drawn with it doesn't have to. */
    suspend fun prepare(path: ShakePath, level: SteadyLevel) {
        withContext(dispatcher) { path.steadied(level) }
    }

    private companion object {
        /** A slow-motion file, with more pictures a second than this, is looked at in part. */
        const val LEAST_GAP_US = 12_000L
        const val PERCENT = 100
    }
}
