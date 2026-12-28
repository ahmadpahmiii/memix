package app.memix.core.domain.project

import app.memix.core.model.project.BoxSize
import app.memix.core.model.project.ClipFrameCatalog
import app.memix.core.model.project.ClipMask
import app.memix.core.model.project.CropFrames
import app.memix.core.model.project.CropRect
import app.memix.core.model.project.FrameFit
import app.memix.core.model.project.MaskShape
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.model.project.ReactCatalog
import app.memix.core.model.project.ReactLayout
import app.memix.core.model.project.Transform
import app.memix.core.model.project.fittedImageSize
import app.memix.core.model.project.geometry
import app.memix.core.model.project.shownSize
import app.memix.core.model.project.withGeometry
import kotlin.math.max
import kotlin.math.min

/*
 * React (L-36, spec docs/ux/specs/L-36-react.md): a second video or a photo next to the video it answers, in one step. A reaction is an ordinary overlay, so its sound plays, and
 * everything an overlay can do still works on it; a layout only sets places, a crop and a mask. Like every edit, each function returns a new Project, or this one unchanged.
 */

/**
 * Adds [media] as reaction [itemId] to the main clip at the playhead [atUs], in the layout [ReactCatalog.landingOn] names: it starts with that clip, a video for its whole length (or to the
 * end of the main video), a photo for as long as the clip. A video whose length isn't known, and a sound, add nothing.
 */
fun Project.addReaction(media: MediaRef, atUs: Long, itemId: String, newId: () -> String): Project {
    val watched = mainClipAtOrLast(atUs) ?: return this
    val added = addOverlay(media, watched.startUs, itemId, newTrackId = newId(), photoUs = watched.durationUs)
    return if (added === this) this else added.setReactLayout(itemId, ReactCatalog.landingOn(PixelSize(canvas.widthPx, canvas.heightPx)), isWhole = false, newId)
}

/** True when overlay [itemId] moves with keyframes, which a fixed place would undo: its layout can't be set. */
fun Project.isReactLayoutKeyed(itemId: String): Boolean = overlayClip(itemId)?.movesWithKeyframes == true

/**
 * Puts overlay [itemId] and the main clips it plays over in [layout]. In a half layout each side fills its half, or is shown whole in it when [isWhole]; in the others the main
 * clips are back at their standard place. A main clip that goes on after the reaction (or began before it) is cut there, so the rest of it is shown as before. Main clips that move
 * with keyframes are left as they are.
 */
fun Project.setReactLayout(itemId: String, layout: ReactLayout, isWhole: Boolean, newId: () -> String): Project {
    val reaction = overlayClip(itemId)?.takeIf { it.shownSize != null && !it.movesWithKeyframes } ?: return this
    val size = PixelSize(canvas.widthPx, canvas.heightPx)
    val cut = listOf(reaction.startUs, reaction.startUs + reaction.durationUs).fold(this) { project, atUs ->
        project.mainVideoClips().firstOrNull { project.canSplit(it.id, atUs) }?.let { project.splitItem(it.id, atUs, newId()) } ?: project
    }
    val placed = reaction.placedIn(layout, isWhole, size)
    val clips = cut.mainVideoClips().filter { it.sharesHalfWith(reaction) && it.shownSize != null && !it.movesWithKeyframes }.associate { it.id to it.watchedIn(layout, isWhole, size) }
    val laidOut = cut.withTracks(cut.tracks().map { track -> track.copy(items = track.items.map { if (it.id == itemId) placed else clips[it.id] ?: it }) })
    return if (laidOut == this) this else laidOut
}

/** The layout overlay [itemId] is in now and whether its halves show whole pictures; null when it was moved by hand or was never put in one. */
fun Project.reactLayoutOf(itemId: String): Pair<ReactLayout, Boolean>? {
    for (isWhole in listOf(false, true)) {
        ReactLayout.entries.firstOrNull { setReactLayout(itemId, it, isWhole, newId = { "" }) === this }?.let { return it to isWhole }
    }
    return null
}

// A clip that only touches the reaction by less than half of itself (a cut too close to its edge to be made) keeps its own place.
private fun MediaClip.sharesHalfWith(reaction: MediaClip): Boolean =
    (min(startUs + durationUs, reaction.startUs + reaction.durationUs) - max(startUs, reaction.startUs)) * 2 > durationUs

// The reaction's own picture: cut to the shape of its place, so nothing of it covers the other half, or whole inside it.
private fun MediaClip.placedIn(layout: ReactLayout, isWhole: Boolean, canvas: PixelSize): MediaClip {
    val picture = source.pixelSize ?: return this
    val box = layout.reactionBox(canvas)
    val turned = geometry.copy(crop = CropRect.Full).shownSize(picture)
    val showsWhole = isWhole && layout.isHalf
    val crop = if (showsWhole) CropRect.Full else CropFrames.centeredWithAspect(box.width / box.height, turned).fromTop()
    val cropped = withGeometry(geometry.copy(crop = crop))
    val drawn = fittedImageSize(cropped.shownSize ?: turned, canvas)
    val scale = if (showsWhole) min(box.width / drawn.width, box.height / drawn.height) else max(box.width / drawn.width, box.height / drawn.height)
    val (centerX, centerY) = layout.reactionCenter(canvas, box)
    return cropped.copy(mask = layout.mask()).withFixedPlace(Transform(centerX, centerY, scale).clampedForOverlay())
}

// The watched clip fills the other half without a crop: what runs over the middle is under the reaction, so the clip can still be dragged to show another part.
private fun MediaClip.watchedIn(layout: ReactLayout, isWhole: Boolean, canvas: PixelSize): MediaClip {
    if (!layout.isHalf) return withFixedPlace(ClipFrameCatalog.STANDARD)
    val drawn = shownSize?.let { fittedImageSize(it, canvas) } ?: return this
    val box = layout.reactionBox(canvas)
    val scale = if (isWhole) min(box.width / drawn.width, box.height / drawn.height) else max(box.width / drawn.width, box.height / drawn.height)
    val (centerX, centerY) = layout.reactionCenter(canvas, box)
    return copy(fit = FrameFit.FIT).withFixedPlace(Transform(1f - centerX, 1f - centerY, scale).clampedForClip())
}

private val MediaClip.movesWithKeyframes: Boolean
    get() = keyframes.distinctBy { it.look.transform }.size > 1

// Keyframes that only carry the volume or the opacity hold the clip's place too.
private fun MediaClip.withFixedPlace(place: Transform): MediaClip = copy(transform = place, keyframes = keyframes.withTransformsKept { place })

private fun CropRect.fromTop(): CropRect = CropFrames.moved(this, dx = 0f, dy = -top * (1f - 2f * ReactCatalog.CROP_FROM_TOP_SHARE))

private fun ReactLayout.mask(): ClipMask? = when (this) {
    ReactLayout.CORNER -> ClipMask(MaskShape.RECTANGLE, width = 1f, height = 1f, cornerRoundness = ReactCatalog.CORNER_ROUNDNESS)
    ReactLayout.CIRCLE -> ClipMask(MaskShape.CIRCLE, width = 1f, height = 1f)
    else -> null
}

// The size of the reaction's place, in canvas pixels.
private fun ReactLayout.reactionBox(canvas: PixelSize): BoxSize {
    val shortSide = min(canvas.widthPx, canvas.heightPx)
    return when (this) {
        ReactLayout.TOP, ReactLayout.BOTTOM -> BoxSize(canvas.widthPx.toFloat(), canvas.heightPx / 2f)
        ReactLayout.LEFT, ReactLayout.RIGHT -> BoxSize(canvas.widthPx / 2f, canvas.heightPx.toFloat())
        ReactLayout.CORNER -> BoxSize(shortSide * ReactCatalog.CORNER_WIDTH_SHARE, shortSide * ReactCatalog.CORNER_WIDTH_SHARE / ReactCatalog.CORNER_ASPECT)
        ReactLayout.CIRCLE -> BoxSize(shortSide * ReactCatalog.CIRCLE_WIDTH_SHARE, shortSide * ReactCatalog.CIRCLE_WIDTH_SHARE)
    }
}

// Its center, as fractions of the canvas. A small window sits at the lower left: the apps' own buttons are at the right.
private fun ReactLayout.reactionCenter(canvas: PixelSize, box: BoxSize): Pair<Float, Float> = when (this) {
    ReactLayout.TOP -> 0.5f to 0.25f
    ReactLayout.BOTTOM -> 0.5f to 0.75f
    ReactLayout.LEFT -> 0.25f to 0.5f
    ReactLayout.RIGHT -> 0.75f to 0.5f
    ReactLayout.CORNER, ReactLayout.CIRCLE -> {
        val margin = min(canvas.widthPx, canvas.heightPx) * ReactCatalog.MARGIN_SHARE
        val isTall = canvas.widthPx.toFloat() / canvas.heightPx < ReactCatalog.TALL_ASPECT
        val bottom = if (isTall) canvas.heightPx * ReactCatalog.TALL_BOTTOM_SHARE else margin
        (margin + box.width / 2) / canvas.widthPx to 1f - (bottom + box.height / 2) / canvas.heightPx
    }
}
