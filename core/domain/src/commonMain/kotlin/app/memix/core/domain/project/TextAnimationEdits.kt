package app.memix.core.domain.project

import app.memix.core.model.project.AudioClip
import app.memix.core.model.project.CaptionStyle
import app.memix.core.model.project.EffectItem
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.Project
import app.memix.core.model.project.StickerItem
import app.memix.core.model.project.TextAnim
import app.memix.core.model.project.TextAnimKind
import app.memix.core.model.project.TextAnimationCatalog
import app.memix.core.model.project.TextAnimationSet
import app.memix.core.model.project.TextItem
import app.memix.core.model.project.TextLook
import app.memix.core.model.project.TimelineItem
import app.memix.core.model.project.animations

/*
 * Animation edits of captions, and since L-43 of clips, overlays and stickers (P4-11; spec docs/ux/specs/P4-11-text-animations-and-looks.md). Like every edit, each returns a new Project, or this one unchanged
 * when it can't apply, and each is one undo step. They change only the animation fields (and a look, the style): the words, place, timing and keyframes stay.
 */

/** The animations of [this] item, or null for one that can't have any (a sound, an effect). */
fun TimelineItem.animationSet(): TextAnimationSet? = when (this) {
    is TextItem -> TextAnimationSet(animIn, animOut, animLoop, loopOffsetUs)
    is MediaClip -> animation ?: TextAnimationSet.None
    is StickerItem -> animation ?: TextAnimationSet.None
    is AudioClip, is EffectItem -> null
}

internal fun TimelineItem.withAnimationSet(set: TextAnimationSet): TimelineItem = when (this) {
    is TextItem -> copy(animIn = set.animIn, animOut = set.animOut, animLoop = set.animLoop, loopOffsetUs = set.loopOffsetUs)
    is MediaClip -> copy(animation = set.takeUnless { it.isEmpty })
    is StickerItem -> copy(animation = set.takeUnless { it.isEmpty })
    is AudioClip, is EffectItem -> this
}

/** Item [itemId] when it can be animated: a caption, a clip, an overlay or a sticker. */
fun Project.animatedItem(itemId: String): TimelineItem? = findItem(itemId)?.item?.takeIf { it.animationSet() != null }

/**
 * The longest In or Out [kind] can be on item [itemId], µs: the most the slider allows, `min(2 s, length - the other animation)` rounded down to 0.1 s.
 * Under [TextAnimationCatalog.MIN_DURATION_US] means the item has no room for it ([setAnimation] then changes nothing). 0 for a Loop or an unknown item.
 */
fun Project.maxAnimationUs(itemId: String, kind: TextAnimKind): Long = animatedItem(itemId)?.maxAnimationUs(kind) ?: 0L

private fun TimelineItem.maxAnimationUs(kind: TextAnimKind): Long {
    val set = animationSet() ?: return 0L
    val other = when (kind) {
        TextAnimKind.IN -> set.animOut
        TextAnimKind.OUT -> set.animIn
        TextAnimKind.LOOP -> return 0L
    }
    val room = (durationUs - (other?.durationUs ?: 0L)).coerceAtLeast(0L)
    val step = TextAnimationCatalog.DURATION_STEP_US
    return minOf(TextAnimationCatalog.MAX_DURATION_US, room / step * step)
}

/**
 * Sets item [itemId]'s [kind] animation to [animId] (null clears it) at its default length: 0.5 s, one cycle at Normal, or 0.04 s a character for Typewriter
 * and Erase, each cut to what fits next to the other animation. An In or Out with no room (see [maxAnimationUs]) is refused, and a Loop is always
 * allowed. A kept animation of the same id changes nothing here (use [setAnimationLength]); an id this build can't draw is refused, as is one that shows letter by letter on a picture.
 */
fun Project.setAnimation(itemId: String, kind: TextAnimKind, animId: String?): Project {
    val item = animatedItem(itemId) ?: return this
    if (animId == null) return withAnimation(item, kind, null)
    if (!TextAnimationCatalog.isKnown(kind, animId) || (item !is TextItem && TextAnimationCatalog.revealsLetters(animId))) return this
    val current = item.animationOf(kind)
    if (current?.id == animId) return this
    val default = TextAnimationCatalog.defaultOf(kind, animId, (item as? TextItem)?.text.orEmpty())
    val length = if (kind == TextAnimKind.LOOP) {
        // A loop picked after another keeps the speed the user chose (spec: Speed belongs to the tab).
        current?.durationUs ?: default.durationUs
    } else {
        val room = item.maxAnimationUs(kind)
        if (room < TextAnimationCatalog.MIN_DURATION_US) return this
        minOf(default.durationUs, room)
    }
    return withAnimation(item, kind, TextAnim(animId, length))
}

/** Sets the length of item [itemId]'s In or Out to [durationUs], on the 0.1 s grid and within [maxAnimationUs]. No change when the slot is empty. */
fun Project.setAnimationLength(itemId: String, kind: TextAnimKind, durationUs: Long): Project {
    if (kind == TextAnimKind.LOOP) return this
    val item = animatedItem(itemId) ?: return this
    val current = item.animationOf(kind) ?: return this
    val step = TextAnimationCatalog.DURATION_STEP_US
    val snapped = ((durationUs + step / 2) / step) * step
    val max = item.maxAnimationUs(kind).coerceAtLeast(TextAnimationCatalog.MIN_DURATION_US)
    val clamped = snapped.coerceIn(TextAnimationCatalog.MIN_DURATION_US, max)
    return if (clamped == current.durationUs) this else withAnimation(item, kind, current.copy(durationUs = clamped))
}

/** Sets the cycle of item [itemId]'s Loop to [cycleUs] (one of [TextAnimationCatalog.cycles]); no change when it has no loop or the value isn't a speed. */
fun Project.setAnimationSpeed(itemId: String, cycleUs: Long): Project {
    val item = animatedItem(itemId) ?: return this
    val loop = item.animationOf(TextAnimKind.LOOP) ?: return this
    if (cycleUs !in TextAnimationCatalog.cycles || cycleUs == loop.durationUs) return this
    return withAnimation(item, TextAnimKind.LOOP, loop.copy(durationUs = cycleUs))
}

/** Removes all three animations of item [itemId]; the loop's phase goes back to 0. */
fun Project.clearAnimations(itemId: String): Project {
    val item = animatedItem(itemId)?.takeUnless { it.animationSet()?.isEmpty == true } ?: return this
    return replaceItem(item.withAnimationSet(TextAnimationSet.None))
}

/**
 * Applies [look] to caption [itemId]: its font, colors, shadow and box and its three animations replace the caption's, whatever they were; the words, transform,
 * timing and keyframes are untouched. The lengths are cut to fit the caption (a 1.5 s fade in a 1 s caption). A tapped word (L-41) takes its sentence along. One step.
 */
fun Project.applyTextLook(itemId: String, look: TextLook): Project {
    val item = textItem(itemId) ?: return this
    val applied = sentenceOf(item).fold(this) { project, word ->
        val animations = look.animationsFor(word)
        project.replaceText(word.copy(style = look.style, animIn = animations.animIn, animOut = animations.animOut, animLoop = animations.animLoop))
    }
    return if (applied == this) this else applied
}

/** The look's animations with Typewriter's by-text length filled in and In plus Out cut to fit [item]'s length. */
fun TextLook.animationsFor(item: TextItem): TextAnimationSet {
    val animIn = animIn?.let { TextAnimationCatalog.resolved(it, item.text) }
    val animOut = animOut?.let { TextAnimationCatalog.resolved(it, item.text) }
    val fitted = fitToLength(animIn, animOut, item.durationUs)
    return TextAnimationSet(fitted.first, fitted.second, animLoop)
}

// In and Out both cut by the same share when together they are longer than the caption, on the 0.1 s grid (the math would cut them anyway, but the slider's maximum counts stored values).
internal fun fitToLength(animIn: TextAnim?, animOut: TextAnim?, lengthUs: Long): Pair<TextAnim?, TextAnim?> {
    val total = (animIn?.durationUs ?: 0L) + (animOut?.durationUs ?: 0L)
    if (total <= lengthUs) return animIn to animOut
    val step = TextAnimationCatalog.DURATION_STEP_US
    fun cut(anim: TextAnim?): TextAnim? = anim?.copy(durationUs = (anim.durationUs.toDouble() * lengthUs / total).toLong() / step * step)?.takeIf { it.durationUs >= TextAnimationCatalog.MIN_DURATION_US }
    return cut(animIn) to cut(animOut)
}

/** The look in [looks] that caption [item] has: its style and animations all equal (a Typewriter's or Erase's length is by the words, so it is not compared); null when edited by hand. */
fun TextItem.currentLookIn(looks: List<TextLook>): TextLook? = looks.firstOrNull { it.matches(this) }

/** Whether [item] has exactly this look: all five style fields and all three animations. */
fun TextLook.matches(item: TextItem): Boolean {
    if (item.style != style) return false
    val wanted = animationsFor(item)
    return item.animIn.sameAnimation(wanted.animIn) && item.animOut.sameAnimation(wanted.animOut) && item.animLoop.sameAnimation(wanted.animLoop)
}

private fun TextAnim?.sameAnimation(other: TextAnim?): Boolean {
    if (this == null || other == null) return this == other
    if (id != other.id) return false
    return TextAnimationCatalog.revealsLetters(id) || durationUs == other.durationUs
}

/** The animation of [this] item in [kind]'s slot, or null. */
fun TimelineItem.animationOf(kind: TextAnimKind): TextAnim? = animationSet()?.let {
    when (kind) {
        TextAnimKind.IN -> it.animIn
        TextAnimKind.OUT -> it.animOut
        TextAnimKind.LOOP -> it.animLoop
    }
}

private fun Project.withAnimation(item: TimelineItem, kind: TextAnimKind, anim: TextAnim?): Project {
    val set = item.animationSet() ?: return this
    val changed = when (kind) {
        TextAnimKind.IN -> set.copy(animIn = anim)
        TextAnimKind.OUT -> set.copy(animOut = anim)
        TextAnimKind.LOOP -> set.copy(animLoop = anim, loopOffsetUs = if (anim == null) 0L else set.loopOffsetUs)
    }
    return replaceItem(item.withAnimationSet(changed))
}

private fun Project.replaceItem(item: TimelineItem): Project {
    val (track, _) = findItem(item.id) ?: return this
    return replaceTrack(track.copy(items = track.items.map { if (it.id == item.id) item else it }))
}

/** The "last style used" of a visit: a new caption takes the style and the three animations (spec P4-11 → Entry and exit, question 2). */
data class LastTextStyle(val style: CaptionStyle, val animations: TextAnimationSet = TextAnimationSet.None)

/** [animations] of the remembered style with Typewriter's and Erase's by-text lengths set for [text] when they were never set by hand (length 0). */
fun TextAnimationSet.resolvedFor(text: String): TextAnimationSet =
    TextAnimationSet(animIn?.let { TextAnimationCatalog.resolved(it, text) }, animOut?.let { TextAnimationCatalog.resolved(it, text) }, animLoop)

/** Whether this set has an animation. */
val TextAnimationSet.isAnimated: Boolean get() = !isEmpty

/** Caption [item]'s animations with nothing else (convenience for the memory). */
fun TextItem.lastStyle(): LastTextStyle = LastTextStyle(style, animations)
