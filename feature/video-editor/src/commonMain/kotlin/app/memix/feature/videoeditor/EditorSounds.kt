package app.memix.feature.videoeditor

import app.memix.core.domain.catalog.LoadSoundTitlesUseCase
import app.memix.core.domain.moment.PrepareMomentUseCase
import app.memix.core.domain.project.FindBeatsUseCase
import app.memix.core.domain.sound.LoadStarterSoundsUseCase
import app.memix.core.domain.sound.LogSoundEventsUseCase
import app.memix.core.domain.sound.PlaceSoundInProjectUseCase
import app.memix.core.domain.sound.PrepareSoundUseCase
import app.memix.core.domain.sound.RecordRecentSoundUseCase
import app.memix.core.domain.video.ReadWaveformUseCase

/**
 * The meme sound use cases the video editor needs (P1-08, P3-05, the meme moments of L-31, the chat story of L-39), handed over together so its constructor stays readable.
 * The picker's own playing and downloading live in `:feature:sounds`; the editor only lands what it hands over.
 */
class EditorSounds(
    val loadStarterSounds: LoadStarterSoundsUseCase,
    val loadTitles: LoadSoundTitlesUseCase,
    val placeInProject: PlaceSoundInProjectUseCase,
    val logEvents: LogSoundEventsUseCase,
    val recordRecent: RecordRecentSoundUseCase,
    val readWaveform: ReadWaveformUseCase,
    val findBeats: FindBeatsUseCase,
    val prepareMoment: PrepareMomentUseCase,
    val prepareSound: PrepareSoundUseCase,
)
