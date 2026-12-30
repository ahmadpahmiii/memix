package app.memix.core.domain.project

import app.memix.core.model.project.ClipGeometry
import app.memix.core.model.project.ClipLook
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.Project
import app.memix.core.model.project.TextAnimationSet
import app.memix.core.model.project.Transform
import app.memix.core.model.project.geometry
import app.memix.core.model.project.hasFramingKeyframes
import app.memix.core.model.project.isFramed
import app.memix.core.model.project.look
import app.memix.core.model.project.withGeometry
import app.memix.core.model.project.withLook

/*
 * Copy look (L-50; spec docs/ux/specs/L-50-copy-look.md): one main clip's colors, frame and animation on every other main clip, as one step.
 * What belongs to one picture alone (mask, green screen, cut-out, censor) and what isn't its look (sound, speed, transitions, keyframes) stays.
 */

/** What [copyLook] can take along; [eventValue] is its word in `tool_use`. */
enum class LookPart(val eventValue: String) {
    /** The filter and the color tools. */
    COLOR("color"),

    /** Crop, turns and mirrors, Fit or Fill, place and size. */
    FRAME("frame"),
    ANIMATION("animation"),
}

/** The parts main clip [itemId] has something of: what the sheet starts with, so a clip without an animation doesn't take the others' away. */
fun Project.lookPartsOf(itemId: String): Set<LookPart> {
    val clip = mainClip(itemId) ?: return emptySet()
    return buildSet {
        if (clip.look != ClipLook.NONE) add(LookPart.COLOR)
        if (clip.geometry != ClipGeometry.NONE || clip.isFramed || mainLookClips().any { it.fit != clip.fit }) add(LookPart.FRAME)
        if (clip.animation != null) add(LookPart.ANIMATION)
    }
}

/**
 * [parts] of main clip [itemId] on every other main clip. A keyed clip gives the place it has at [atUs], and a clip whose keyframes move it
 * takes the crop but keeps its Fit or Fill and its moves. An animation is cut to fit a shorter clip. Unchanged when nothing changes.
 */
fun Project.copyLook(itemId: String, parts: Set<LookPart>, atUs: Long): Project {
    val source = mainClip(itemId) ?: return this
    val track = mainTrack() ?: return this
    val place = source.lookAt(atUs).transform
    val items = track.items.map { item ->
        if (item !is MediaClip || item.id == itemId) return@map item
        var clip: MediaClip = item
        if (LookPart.COLOR in parts) clip = clip.withLook(source.look)
        if (LookPart.FRAME in parts) clip = clip.withGeometry(source.geometry).framedAs(source, place)
        if (LookPart.ANIMATION in parts) clip = clip.copy(animation = source.animation?.fittedTo(clip.durationUs))
        clip
    }
    return if (items == track.items) this else replaceTrack(track.copy(items = items))
}

private fun MediaClip.framedAs(source: MediaClip, place: Transform): MediaClip {
    if (hasFramingKeyframes) return this
    // Keys that only carry the volume hold the place too, so they take the new one along.
    return copy(fit = source.fit, transform = place, keyframes = keyframes.withTransformsKept { place })
}

private fun TextAnimationSet.fittedTo(lengthUs: Long): TextAnimationSet? {
    val (animIn, animOut) = fitToLength(animIn, animOut, lengthUs)
    return TextAnimationSet(animIn, animOut, animLoop).takeUnless { it.isEmpty }
}
