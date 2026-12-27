package app.memix.core.domain.moment

import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.domain.sound.LoadStarterSoundsUseCase
import app.memix.core.domain.sound.PrepareSoundUseCase
import app.memix.core.domain.sticker.CatalogStickerPlacement
import app.memix.core.domain.sticker.PlaceCatalogStickerUseCase
import app.memix.core.model.catalog.CatalogSound
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.MemeMoment

/** A moment's sound and sticker, ready to land in a project. */
class PreparedMoment(val sound: CatalogSound, val soundFile: MediaRef, val sticker: MediaRef)

/** Gets the sound and the sticker of a meme moment (L-31). Both come with the app, so it only fails when the phone is full ([AppError.StorageFull]) or a file is broken. */
class PrepareMomentUseCase(
    private val starterSounds: LoadStarterSoundsUseCase,
    private val prepareSound: PrepareSoundUseCase,
    private val placeSticker: PlaceCatalogStickerUseCase,
) {
    suspend operator fun invoke(projectId: String, moment: MemeMoment): Outcome<PreparedMoment> {
        val sound = starterSounds().firstOrNull { it.id == moment.soundId } ?: return Outcome.Failure(AppError.NotFound)
        val soundFile = when (val prepared = prepareSound(sound)) {
            is Outcome.Success -> prepared.value.media
            is Outcome.Failure -> return prepared
        }
        return when (val sticker = placeSticker(projectId, moment.sticker.packId, moment.sticker.stickerId)) {
            is CatalogStickerPlacement.Placed -> Outcome.Success(PreparedMoment(sound, soundFile, sticker.media))
            // A bundled file is never offline: it can't be written.
            CatalogStickerPlacement.Failed, CatalogStickerPlacement.Offline -> Outcome.Failure(AppError.StorageFull)
        }
    }
}
