package app.memix.core.domain.project

import app.memix.core.model.project.EffectItem
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.Project
import app.memix.core.model.project.ReplayCatalog
import app.memix.core.model.project.SpeedCatalog
import app.memix.core.model.project.TrackKind

/** What a Replay at the playhead shows again: the [lengthUs] of main clip [clipId] that end at [endUs]. */
data class ReplayPlan(val clipId: String, val endUs: Long, val lengthUs: Long)

/** Why there is nothing to replay. */
enum class ReplayRefusal {
    /** The playhead is on a photo or a held frame: nothing moves in it. */
    NO_VIDEO,

    /** Less than [ReplayCatalog.SHORTEST_US] of the clip has played at the playhead. */
    TOO_EARLY,
}

/** What [addReplay] made: the clip that plays again from [startUs] to [endUs], and the zoom over it, null when three effects are there already. */
class ReplayLanding(val project: Project, val clipId: String, val zoomId: String?, val startUs: Long, val endUs: Long)

/** The replay at the playhead [atUs] (L-37), or null with [replayRefusal] saying why. Right after a cut it is the end of the clip before the cut. */
fun Project.replayPlan(atUs: Long): ReplayPlan? {
    val clip = mainClipAtOrLast(atUs) ?: return null
    val before = mainVideoClips().firstOrNull { it.startUs + it.durationUs == clip.startUs }?.takeIf { atUs - clip.startUs < ReplayCatalog.SHORTEST_US }
    return planIn(clip, atUs) ?: before?.let { planIn(it, clip.startUs) }
}

private fun Project.planIn(clip: MediaClip, atUs: Long): ReplayPlan? {
    if (!clip.isPlayedVideo) return null
    val clipEndUs = clip.startUs + clip.durationUs
    // Too close to an edge for a cut: the clip's own end.
    val endUs = if (canSplit(clip.id, atUs)) atUs else clipEndUs.takeIf { atUs * 2 > clip.startUs + clipEndUs } ?: return null
    return ReplayPlan(clip.id, endUs, minOf(ReplayCatalog.LENGTH_US, endUs - clip.startUs)).takeIf { it.lengthUs >= ReplayCatalog.SHORTEST_US }
}

fun Project.replayRefusal(atUs: Long): ReplayRefusal? = when {
    replayPlan(atUs) != null -> null
    mainClipAtOrLast(atUs)?.isPlayedVideo == true -> ReplayRefusal.TOO_EARLY
    else -> ReplayRefusal.NO_VIDEO
}

/**
 * Plays the last two seconds before the playhead [atUs] again right there, at half their speed and slowly closer (L-37): the clip is cut at the playhead, a copy of its end goes in
 * between, and a zoom lies over the copy. The clips after it move on, as after a held frame. Null when there is nothing to replay.
 */
fun Project.addReplay(atUs: Long, newId: () -> String): ReplayLanding? {
    val plan = replayPlan(atUs) ?: return null
    val replayId = newId()
    val withCopy = splitItem(plan.clipId, plan.endUs, newId())
    // The copy is cut from a scratch project, so the clip itself gets no second cut.
    val startUs = plan.endUs - plan.lengthUs
    val tailId = if (withCopy.canSplit(plan.clipId, startUs)) newId() else plan.clipId
    val tail = (if (tailId == plan.clipId) withCopy else withCopy.splitItem(plan.clipId, startUs, tailId)).mainMediaClip(tailId) ?: return null
    val copied = withCopy.withCopyAfter(plan.clipId, tail, replayId)
    val slowed = copied.setClipSpeed(replayId, (if (tail.speedCurve == null) SpeedCatalog.speedOf(tail) else SpeedCatalog.NORMAL) * ReplayCatalog.SPEED_SHARE, newTrackId = newId())
    val replay = slowed.mainMediaClip(replayId) ?: return null
    val zoom = EffectItem(newId(), replay.startUs, replay.durationUs, ReplayCatalog.ZOOM_EFFECT_ID, intensity = 1f)
    val zoomed = slowed.withItemOnFreeLane(zoom, TrackKind.EFFECT, slowed.tracks().filter { it.kind == TrackKind.EFFECT }, newId())
    val hasZoom = effectRefusal(slowed, zoomed) == null
    return ReplayLanding(if (hasZoom) zoomed else slowed, replayId, zoom.id.takeIf { hasZoom }, replay.startUs, replay.startUs + replay.durationUs)
}

private val MediaClip.isPlayedVideo: Boolean get() = source.kind == MediaKind.VIDEO && freeze == null

// [tail] as clip [copyId] right after clip [clipId]. A transition and an Out animation lead into the next clip, so they go with the copy; it doesn't arrive a second time.
private fun Project.withCopyAfter(clipId: String, tail: MediaClip, copyId: String): Project {
    val track = mainTrack() ?: return this
    val items = mainClipsInOrder(track).flatMap { if (it.id == clipId && it is MediaClip) listOf(it.copy(transitionOut = null).withoutAnimationOut(), tail.copy(id = copyId, transitionOut = it.transitionOut).withoutAnimationIn(loopedBy = 0)) else listOf(it) }
    return replaceTrack(track.copy(items = repacked(items)))
}
