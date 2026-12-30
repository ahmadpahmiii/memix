package app.memix.core.domain.project

import app.memix.core.model.project.EyeContact
import app.memix.core.model.project.EyeMoves
import app.memix.core.model.project.EyePath
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.Project

/*
 * Eye contact (L-68, spec docs/ux/specs/L-68-eye-contact.md): where a person looks is measured once in the file and their eyes are turned to the camera while the clip is drawn. It is done on the
 * file's own picture, before everything else. Length-neutral: nothing moves on the timeline.
 */

/** The video clip [itemId], main or overlay, whose person can look at the camera; null for a photo, a frozen frame and anything else. */
fun Project.eyeContactClip(itemId: String): MediaClip? = speedClip(itemId)

/** The measured eyes that cover what [clip] plays, with their id: its own, or those of another clip cut from the same recording. */
fun Project.eyesFor(clip: MediaClip): Pair<String, EyePath>? {
    val ids = mediaClips().filter { it.source == clip.source }.mapNotNull { it.eyeContact?.eyesId }
    return (listOfNotNull(clip.eyeContact?.eyesId) + ids).firstNotNullOfOrNull { id ->
        eyes[id]?.takeIf { it.fromUs <= clip.trimInUs && it.toUs >= clip.trimOutUs }?.let { id to it }
    }
}

/** The clips that were trimmed longer than the part of their file the eyes were measured in: the rest of them plays as filmed. */
fun Project.partlyEyeContactClips(): Set<String> = mediaClips().filter { it.eyeContact != null && eyesFor(it) == null }.map { it.id }.toSet()

/** Turns the eyes in clip [itemId] to the camera by [path], kept under the id [contact] names; unchanged when it can't be. */
fun Project.withEyeContact(itemId: String, contact: EyeContact, path: EyePath): Project {
    if (eyeContactClip(itemId) == null) return this
    return copy(eyes = eyes + (contact.eyesId to path)).withEyes(itemId, contact)
}

/** Moves the look of clip [itemId] on by a few degrees. */
fun Project.movedEyeContact(itemId: String, sideways: Int, up: Int): Project {
    val contact = eyeContactClip(itemId)?.eyeContact ?: return this
    return withEyes(itemId, contact.copy(sideways = sideways.coerceIn(-EyeContact.MOST, EyeContact.MOST), up = up.coerceIn(-EyeContact.MOST, EyeContact.MOST)))
}

/** The eyes in clip [itemId] as they were filmed again. */
fun Project.removeEyeContact(itemId: String): Project = withEyes(itemId, null)

private fun Project.withEyes(itemId: String, contact: EyeContact?): Project {
    val (track, item) = findItem(itemId) ?: return this
    if (item !is MediaClip || item.eyeContact == contact) return this
    return replaceTrack(track.copy(items = track.items.map { if (it.id == itemId) item.copy(eyeContact = contact) else it }))
}

/** What is done to the eyes in each picture of [clip]; null when it plays as filmed. */
fun Project.eyeMovesOf(clip: MediaClip): EyeMoves? = clip.eyeContact?.let { contact -> eyes[contact.eyesId]?.let { EyeMoves(it, contact.sideways, contact.up) } }
