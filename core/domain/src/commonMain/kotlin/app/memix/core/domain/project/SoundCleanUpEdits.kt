package app.memix.core.domain.project

import app.memix.core.model.project.AudioClip
import app.memix.core.model.project.KeptSound
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.Project
import app.memix.core.model.project.SoundCleanUp
import app.memix.core.model.project.TimelineItem

/*
 * The Clean up panel's edits (specs docs/ux/specs/L-53-clean-up-sound.md and L-61-only-the-voice.md): on an added sound, and on the own sound of a video clip or overlay. The files are never
 * touched: what is taken away is saved in the clip.
 */

/** How the sound of [itemId] is cleaned up; null when it plays as recorded. */
fun Project.cleanUpOf(itemId: String): SoundCleanUp? = findItem(itemId)?.item?.cleanUp

/** Cleans up the sound of each of [itemIds] by [cleanUp]; one that takes nothing away puts the sound back as recorded. Items without a sound of their own stay as they are. */
fun Project.setCleanUp(itemIds: Set<String>, cleanUp: SoundCleanUp): Project {
    val kept = cleanUp.takeUnless { it.isOff }
    return withTracks(tracks().map { track -> track.copy(items = track.items.map { if (it.id in itemIds) it.cleanedBy(kept) else it }) })
}

/** Which part of [itemId]'s sound plays (L-61); null when all of it does. */
fun Project.keptSoundOf(itemId: String): KeptSound? = findItem(itemId)?.item?.keptSound

/** Whether only a part of some item's sound plays (L-61). */
fun Project.keepsPartOfSound(): Boolean = tracks().any { track -> track.items.any { it.keptSound != null } }

/** Plays only [kept] of the sound of each of [itemIds], or all of it when null. Items without a sound of their own stay as they are. */
fun Project.setKeptSound(itemIds: Set<String>, kept: KeptSound?): Project =
    withTracks(tracks().map { track -> track.copy(items = track.items.map { if (it.id in itemIds) it.keeping(kept) else it }) })

/** [itemId] and everything else that plays from the same file: the parts one recording was cut into. */
fun Project.partsOfRecording(itemId: String): Set<String> {
    val path = soundFileOf(itemId)?.cachedCopyPath ?: return setOf(itemId)
    return tracks().flatMap { it.items }.filter { soundFileOf(it.id)?.cachedCopyPath == path && (it is AudioClip || originalSoundOf(it.id) == OriginalSound.PLAYS) }.mapTo(mutableSetOf()) { it.id }
}

private val TimelineItem.cleanUp: SoundCleanUp?
    get() = when (this) {
        is AudioClip -> cleanUp
        is MediaClip -> cleanUp
        else -> null
    }

private fun TimelineItem.cleanedBy(cleanUp: SoundCleanUp?): TimelineItem = when (this) {
    is AudioClip -> copy(cleanUp = cleanUp)
    is MediaClip -> if (source.hasAudio == false) this else copy(cleanUp = cleanUp)
    else -> this
}

private val TimelineItem.keptSound: KeptSound?
    get() = when (this) {
        is AudioClip -> keptSound
        is MediaClip -> keptSound
        else -> null
    }

private fun TimelineItem.keeping(kept: KeptSound?): TimelineItem = when (this) {
    is AudioClip -> copy(keptSound = kept)
    is MediaClip -> if (source.hasAudio != false) copy(keptSound = kept) else this
    else -> this
}
