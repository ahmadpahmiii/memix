package app.memix.core.domain.steady

import app.memix.core.domain.Outcome
import app.memix.core.model.project.CameraMove
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.ShakePath
import app.memix.core.model.project.SteadyLevel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Measures how the camera shook in the part of its file that a clip plays (L-58), and a little on either side. */
class ReadShakeUseCase(private val pictures: FilmPictures, private val dispatcher: CoroutineDispatcher) {
    suspend operator fun invoke(clip: MediaClip, onProgress: (Float) -> Unit): Outcome<ShakePath> = withContext(dispatcher) {
        val moves = mutableListOf<CameraMove>()
        var meter: ShakeMeter? = null
        var aspect = 1f
        val gone = pictures.through(clip, ShakeMeter.LONG_SIDE_PX, onProgress) { picture ->
            val eye = meter ?: ShakeMeter(picture.width, picture.height).also { meter = it }
            aspect = picture.width.toFloat() / picture.height
            // Nothing to hold on to between two pictures (a cut, a dark moment): the camera counts as still there.
            moves += eye.next(picture.levels()) ?: CameraMove.NONE
        }
        when (gone) {
            is Outcome.Failure -> gone
            is Outcome.Success -> gone.value.let { Outcome.Success(ShakePath.of(it.fromUs, it.toUs, it.timesUs, moves, aspect, it.hasEveryPicture)) }
        }
    }

    /** Works out what is done to each picture at [level], so that the first frame drawn with it doesn't have to. */
    suspend fun prepare(path: ShakePath, level: SteadyLevel) {
        withContext(dispatcher) { path.steadied(level) }
    }
}
