package app.memix.core.domain.project

import app.memix.core.model.project.AudioClip
import app.memix.core.model.project.CaptionStyle
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.MemeShortcutCatalog
import app.memix.core.model.project.Project
import app.memix.core.model.project.TextAnimationSet
import app.memix.core.model.project.TextItem
import app.memix.core.model.project.TrackKind
import app.memix.core.model.project.Transform

/*
 * The composite edits of the meme shortcuts (spec docs/ux/specs/P4-14-meme-shortcuts.md). Each is built from the ordinary landing code, so every item it
 * makes is a normal sound, effect or caption; the editor commits one of them as one undo step.
 */

/** The ids a Sound + zoom landing needs: one new lane id each for the sound and the zoom, in case none is free. */
class SoundZoomIds(val clipId: String, val zoomId: String, val soundTrackId: String, val effectTrackId: String)

/**
 * [addSound] plus a zoom punch that starts where the sound hits ([hitUs] in its file, L-24; its own start when that is 0), with the effect's default length and
 * intensity and the effect landing rules. Returns this project unchanged when the sound can't land. The caller checks [effectRefusal] on the
 * result: a zoom that would be a fourth overlapping effect is refused as a whole, and the caller then commits the sound alone.
 */
fun Project.addSoundWithZoom(sound: MediaRef, ids: SoundZoomIds, atUs: Long, hitUs: Long = 0L): Project {
    val withSound = addSound(sound, ids.clipId, atUs, ids.soundTrackId, hitUs)
    val landed = withSound.findItem(ids.clipId)?.item as? AudioClip ?: return this
    return withSound.addEffect(MemeShortcutCatalog.ZOOM_EFFECT_ID, landed.startUs + (hitUs - landed.trimInUs).coerceAtLeast(0L), ids.zoomId, ids.effectTrackId)
}

/** What a Top & bottom commit adds: the words (null or blank: that line is skipped) and the ids of its two captions and their possible new lanes. */
class QuickCaptionRequest(
    val top: String?,
    val bottom: String?,
    val style: CaptionStyle,
    val animations: TextAnimationSet,
    val topId: String,
    val bottomId: String,
    val topTrackId: String,
    val bottomTrackId: String,
)

/**
 * Adds the top line at [MemeShortcutCatalog.TOP_CAPTION_CENTER_Y] and the bottom line at [MemeShortcutCatalog.BOTTOM_CAPTION_CENTER_Y], both centered, at
 * 100% and 0°, spanning the main clip under [atUs] (the last clip at or past the end), each on the first text lane free for the whole span, so the second
 * goes on another lane. A blank line adds nothing; both blank changes nothing.
 */
fun Project.addTopAndBottomText(request: QuickCaptionRequest, atUs: Long): Project {
    val clip = mainClipAtOrLast(atUs) ?: return this
    var edited = this
    request.top?.takeIf { it.isNotBlank() }?.let { edited = edited.withCaptionOnClip(it, request, request.topId, request.topTrackId, MemeShortcutCatalog.TOP_CAPTION_CENTER_Y, clip.startUs, clip.durationUs) }
    request.bottom?.takeIf { it.isNotBlank() }?.let { edited = edited.withCaptionOnClip(it, request, request.bottomId, request.bottomTrackId, MemeShortcutCatalog.BOTTOM_CAPTION_CENTER_Y, clip.startUs, clip.durationUs) }
    return edited
}

private fun Project.withCaptionOnClip(text: String, request: QuickCaptionRequest, itemId: String, trackId: String, centerY: Float, startUs: Long, durationUs: Long): Project {
    val kept = request.animations.resolvedFor(text)
    val item = TextItem(
        itemId, startUs, durationUs, text, request.style, Transform(centerX = 0.5f, centerY = centerY),
        animIn = kept.animIn, animOut = kept.animOut, animLoop = kept.animLoop,
    )
    return withItemOnFreeLane(item, TrackKind.TEXT, tracks().filter { it.kind == TrackKind.TEXT }, trackId)
}
