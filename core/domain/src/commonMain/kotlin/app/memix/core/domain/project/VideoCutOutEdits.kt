package app.memix.core.domain.project

import app.memix.core.model.project.CutOutVideoCatalog
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.Project
import app.memix.core.model.project.VideoCutOut

/*
 * Video background removal edits (P4-13, spec docs/ux/specs/P4-13-video-background-removal.md → Model needs). Pure; the editor records each returned
 * project as one undo step. The project keeps only the settings: the cut itself is cached per source frame outside it. Length-neutral: nothing moves.
 */

/** The video clip [itemId] on the main track or an overlay layer that can have its background removed; null for a photo, a freeze frame and anything else. */
fun Project.cutOutClip(itemId: String): MediaClip? = speedClip(itemId)

/** Why a cut-out can't start. */
enum class CutOutRefusal {
    /** The trimmed source is over [CutOutVideoCatalog.MAX_SOURCE_US]: "Background removal works on up to 60 seconds. Trim the clip first." */
    TOO_LONG,
}

/** What stops a cut-out from starting on clip [itemId]; null when it can. */
fun Project.cutOutRefusal(itemId: String): CutOutRefusal? {
    val clip = cutOutClip(itemId) ?: return null
    return if (clip.cutOut == null && clip.sourceSpanUs > CutOutVideoCatalog.MAX_SOURCE_US) CutOutRefusal.TOO_LONG else null
}

/** Gives clip [itemId] a cut-out at the defaults; this project when the clip can't have one, has one already or is too long. */
fun Project.startClipCutOut(itemId: String): Project {
    val clip = cutOutClip(itemId) ?: return this
    if (clip.cutOut != null || cutOutRefusal(itemId) != null) return this
    return replaceCutOutClip(itemId) { it.copy(cutOut = VideoCutOut()) }
}

/** Takes the cut-out off clip [itemId]; this project when it has none. The picture is whole again; the cached cut stays for a later try. */
fun Project.removeClipCutOut(itemId: String): Project {
    if (cutOutClip(itemId)?.cutOut == null) return this
    return replaceCutOutClip(itemId) { it.copy(cutOut = null) }
}

/** Sets the edge settings of clip [itemId]'s cut-out (held to their ranges); this project when there is no cut-out or nothing changes. */
fun Project.setClipCutOutEdges(itemId: String, softness: Float, edgeSize: Int, steady: Float): Project {
    val current = cutOutClip(itemId)?.cutOut ?: return this
    val next = CutOutVideoCatalog.clean(current.copy(softness = softness, edgeSize = edgeSize, steady = steady))
    if (next == current) return this
    return replaceCutOutClip(itemId) { it.copy(cutOut = next) }
}

/** Every video clip, main and overlay, that has a cut-out. */
fun Project.cutOutClips(): List<MediaClip> =
    video?.tracks.orEmpty().flatMap { track -> track.items.filterIsInstance<MediaClip>() }.filter { it.cutOut != null && it.freeze == null }

private fun Project.replaceCutOutClip(itemId: String, change: (MediaClip) -> MediaClip): Project {
    val (track, _) = findItem(itemId) ?: return this
    return replaceTrack(track.copy(items = track.items.map { if (it.id == itemId && it is MediaClip) change(it) else it }))
}
