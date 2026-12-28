package app.memix.core.domain.project

import app.memix.core.model.project.EffectCatalog
import app.memix.core.model.project.EffectItem
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.MemeMoment
import app.memix.core.model.project.Project
import app.memix.core.model.project.StickerItem
import app.memix.core.model.project.TrackKind

/** The files of a moment, in the project: its [sound] with where it hits in its file, its [sticker], and the [still] picture of the frame it holds (null when none was read). */
class MomentFiles(val sound: MediaRef, val hitUs: Long, val sticker: MediaRef, val still: MediaRef?)

/** What [addMoment] made: the new [project], where the moment starts, the items it added, and whether every part of it is there. */
class MomentLanding(val project: Project, val startUs: Long, val itemIds: List<String>, val stickerId: String?, val isComplete: Boolean)

/**
 * Puts [moment] at the playhead [atUs] (L-31): the frame held for two seconds when the moment asks for it, then its effects, its sound (which hits there) and its sticker,
 * all starting together. Close to the end of the video it starts earlier, like an effect. A part the stacking rules refuse ([effectRefusal]: a fourth effect, a fifth
 * moving sticker) is left out and the rest lands. A photo is still already, so it is never held.
 */
fun Project.addMoment(moment: MemeMoment, files: MomentFiles, atUs: Long, newId: () -> String): MomentLanding {
    val lengthBeforeUs = videoLengthUs()
    if (lengthBeforeUs <= 0L) return MomentLanding(this, atUs, emptyList(), stickerId = null, isComplete = false)
    var made = this
    var isComplete = true
    val itemIds = mutableListOf<String>()
    fun add(itemId: String, change: Project.() -> Project): Boolean {
        val next = made.change()
        val isAdded = next !== made && effectRefusal(made, next) == null
        if (isAdded) {
            made = next
            itemIds += itemId
        } else {
            isComplete = false
        }
        return isAdded
    }

    val plan = if (moment.freezes) mainClipAtOrLast(atUs)?.let { freezePlan(it.id, atUs) } else null
    val freezeId = newId()
    if (plan != null) add(freezeId) { files.still?.let { freezeFrame(plan, it, freezeId, rightPieceId = newId()) } ?: this }
    val startUs = made.mainMediaClip(freezeId)?.startUs ?: effectLandingSpan(atUs, moment.lengthUs, lengthBeforeUs).first
    val leftUs = made.videoLengthUs() - startUs

    moment.effects.forEach { effect ->
        val def = EffectCatalog.of(effect.effectId) ?: return@forEach
        val item = EffectItem(newId(), startUs, minOf(effect.lengthUs, leftUs), def.id, def.defaultIntensity)
        add(item.id) { withItemOnFreeLane(item, TrackKind.EFFECT, tracks().filter { it.kind == TrackKind.EFFECT }, newId()) }
    }
    val soundId = newId()
    add(soundId) { addSound(files.sound, soundId, startUs, newTrackId = newId(), hitUs = files.hitUs) }
    val sticker = StickerItem(newId(), startUs, minOf(moment.lengthUs, leftUs), files.sticker, moment.sticker.transform)
    val hasSticker = add(sticker.id) { withItemOnFreeLane(sticker, TrackKind.STICKER, tracks().filter { it.kind == TrackKind.STICKER }, newId()) }
    return MomentLanding(made, startUs, itemIds, sticker.id.takeIf { hasSticker }, isComplete)
}
