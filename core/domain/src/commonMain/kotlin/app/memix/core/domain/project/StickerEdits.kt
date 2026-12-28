package app.memix.core.domain.project

import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.MouthCatalog
import app.memix.core.model.project.Project
import app.memix.core.model.project.StickerAnimationCatalog
import app.memix.core.model.project.StickerItem
import app.memix.core.model.project.TrackKind
import app.memix.core.model.project.Transform
import app.memix.core.model.project.PhotoCatalog
import app.memix.core.model.project.normalizedDegrees
import kotlin.math.abs

/*
 * Sticker edits in the video (spec docs/ux/specs/P4-12-stickers-in-video.md → Landing a sticker, Interactions). Like every edit, each returns a new Project, or this one
 * unchanged when it can't apply. A sticker keeps its own times, like every item off the main track; move, trim, split, duplicate and delete are the shared edits
 * (TimelineEdits, MoveEdits), which keep its loop phase ([StickerItem.trimInUs]) in step. The four-moving-at-once rule is checked where every edit commits.
 */

/**
 * Where a new sticker of [lengthUs] goes in time when the playhead is at [atUs] in a video [videoLengthUs] long: from the playhead for its whole length or to the end of
 * the video, whichever comes first; with less than [StickerAnimationCatalog.MIN_LANDING_US] left it ends at the end instead (start = the larger of 0 and end - length).
 * Returns (start, length) in µs.
 */
fun stickerLandingSpan(atUs: Long, lengthUs: Long, videoLengthUs: Long): Pair<Long, Long> {
    if (videoLengthUs <= 0) return 0L to lengthUs
    val startUs = atUs.coerceIn(0, videoLengthUs)
    if (videoLengthUs - startUs >= StickerAnimationCatalog.MIN_LANDING_US) return startUs to minOf(lengthUs, videoLengthUs - startUs)
    val shownUs = minOf(lengthUs, videoLengthUs)
    return (videoLengthUs - shownUs).coerceAtLeast(0) to shownUs
}

/**
 * Adds [media] as sticker [itemId] at the playhead [atUs]: a still for [StickerAnimationCatalog.LANDING_TARGET_US], an animation for a whole number of its loops
 * ([StickerAnimationCatalog.landingLengthUs]), centered at scale 1 in the first free slot, on the first sticker lane free for its whole span, else a new lane [newTrackId]
 * in front of the others. The loop starts at frame 0 at the sticker's start.
 */
fun Project.addStickerItem(media: MediaRef, atUs: Long, itemId: String, newTrackId: String): Project {
    if (video == null) return this
    val (startUs, lengthUs) = stickerLandingSpan(atUs, StickerAnimationCatalog.landingLengthUs(media.animation?.loopDurationUs), videoLengthUs())
    if (lengthUs <= 0) return this
    val (centerX, centerY) = stickerLandingSlot(atUs)
    val item = StickerItem(itemId, startUs, lengthUs, media, Transform(centerX = centerX, centerY = centerY))
    return withItemOnFreeLane(item, TrackKind.STICKER, tracks().filter { it.kind == TrackKind.STICKER }, newTrackId)
}

// The first slot no sticker or overlay showing at the playhead sits on; the center when all are taken. A sticker stacked exactly on another is invisible and looks like
// a failed tap, which is why this differs from the photo editor (spec → Where on the frame).
private fun Project.stickerLandingSlot(atUs: Long): Pair<Float, Float> {
    val shown = stickersAt(atUs).map { it.lookAt(atUs).transform } + overlaysAt(atUs).map { it.lookAt(atUs, onOverlay = true).transform }
    return StickerAnimationCatalog.LANDING_SLOTS.firstOrNull { (x, y) ->
        shown.none { abs(it.centerX - x) < StickerAnimationCatalog.SLOT_TAKEN_WITHIN && abs(it.centerY - y) < StickerAnimationCatalog.SLOT_TAKEN_WITHIN }
    } ?: StickerAnimationCatalog.LANDING_SLOTS.first()
}

/** Sticker [itemId] as another picture: the same place, length, look and opacity, starting at frame 0 at the item's start (spec → Animated stickers play in sync, Replace). */
fun Project.replaceStickerItem(itemId: String, media: MediaRef): Project {
    val item = stickerItem(itemId) ?: return this
    // Another mouth goes on saying the same (L-38).
    if (item.mouth != null && MouthCatalog.idOf(media) != null) return replaceSticker(item.copy(source = media))
    return replaceSticker(item.copy(source = media, trimInUs = 0L, mouth = null))
}

/** Sticker [itemId]'s place, size and turn, kept inside the limits ([clampedForSticker]). On an item with keyframes use [setLookAt] instead: this sets the fixed look, which a keyed item doesn't use. */
fun Project.setStickerTransform(itemId: String, transform: Transform): Project {
    val item = stickerItem(itemId) ?: return this
    val clamped = transform.clampedForSticker()
    return if (item.transform == clamped) this else replaceSticker(item.copy(transform = clamped))
}

/** Sticker [itemId]'s opacity, within [StickerAnimationCatalog.OPACITY_RANGE]. On an item with keyframes use [setLookAt] instead. */
fun Project.setStickerOpacity(itemId: String, opacity: Float): Project {
    val item = stickerItem(itemId) ?: return this
    val clamped = opacity.coerceIn(StickerAnimationCatalog.OPACITY_RANGE)
    return if (item.opacity == clamped) this else replaceSticker(item.copy(opacity = clamped))
}

/** Sticker [itemId], or null when it isn't one. */
fun Project.stickerItem(itemId: String): StickerItem? = findItem(itemId)?.item as? StickerItem

/** The stickers shown at [atUs], bottom to top: lane by lane from the first, so a later lane is in front. */
fun Project.stickersAt(atUs: Long): List<StickerItem> =
    tracks().filter { it.kind == TrackKind.STICKER }.flatMap { track ->
        track.items.filterIsInstance<StickerItem>().filter { atUs >= it.startUs && atUs < it.startUs + it.durationUs }
    }

/** The center stays on the canvas (or within [centerRange] while keyed), the scale within the sticker range (10% to 500%) and the turn within −180°…180°. */
fun Transform.clampedForSticker(centerRange: ClosedFloatingPointRange<Float> = 0f..1f): Transform = Transform(
    centerX = centerX.coerceIn(centerRange),
    centerY = centerY.coerceIn(centerRange),
    scale = scale.coerceIn(PhotoCatalog.STICKER_SCALE_RANGE),
    rotationDegrees = normalizedDegrees(rotationDegrees),
)

/**
 * True when more than [StickerAnimationCatalog.MAX_MOVING_AT_ONCE] animated stickers share any moment: the edit that made it is refused (spec → Limits). A still sticker
 * costs nothing and is never counted.
 */
fun Project.exceedsMovingStickers(): Boolean {
    val moving = tracks().filter { it.kind == TrackKind.STICKER }.flatMap { it.items }.filterIsInstance<StickerItem>().filter { it.isAnimated && it.durationUs > 0 }
    if (moving.size <= StickerAnimationCatalog.MAX_MOVING_AT_ONCE) return false
    // An item ends where the next may start: ends sort before starts at the same time.
    val events = moving.flatMap { listOf(it.startUs to 1, it.startUs + it.durationUs to -1) }.sortedWith(compareBy({ it.first }, { it.second }))
    var open = 0
    for ((_, change) in events) {
        open += change
        if (open > StickerAnimationCatalog.MAX_MOVING_AT_ONCE) return true
    }
    return false
}

/** How many animated stickers are shown at [atUs]; the landing check says "fifth" before adding one when this is already the limit. */
fun Project.movingStickersAt(atUs: Long): Int = stickersAt(atUs).count { it.isAnimated }

private fun Project.replaceSticker(item: StickerItem): Project {
    val (track, _) = findItem(item.id) ?: return this
    return replaceTrack(track.copy(items = track.items.map { if (it.id == item.id) item else it }))
}

