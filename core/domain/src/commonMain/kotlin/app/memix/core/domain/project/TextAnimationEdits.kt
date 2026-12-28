package app.memix.core.domain.project

import app.memix.core.model.project.CaptionStyle
import app.memix.core.model.project.Project
import app.memix.core.model.project.TextAnim
import app.memix.core.model.project.TextAnimKind
import app.memix.core.model.project.TextAnimationCatalog
import app.memix.core.model.project.TextAnimationSet
import app.memix.core.model.project.TextItem
import app.memix.core.model.project.TextLook
import app.memix.core.model.project.animations

/*
 * Caption animation edits (P4-11; spec docs/ux/specs/P4-11-text-animations-and-looks.md). Like every edit, each returns a new Project, or this one unchanged
 * when it can't apply, and each is one undo step. They change only the animation fields (and a look, the style): the words, place, timing and keyframes stay.
 */

/**
 * The longest In or Out [kind] can be on caption [itemId], µs: the most the slider allows, `min(2 s, length - the other animation)` rounded down to 0.1 s.
 * Under [TextAnimationCatalog.MIN_DURATION_US] means the caption has no room for it ([setTextAnimation] then changes nothing). 0 for a Loop or an unknown caption.
 */
fun Project.maxTextAnimationUs(itemId: String, kind: TextAnimKind): Long {
    val item = textItem(itemId) ?: return 0L
    return item.maxAnimationUs(kind)
}

private fun TextItem.maxAnimationUs(kind: TextAnimKind): Long {
    val other = when (kind) {
        TextAnimKind.IN -> animOut
        TextAnimKind.OUT -> animIn
        TextAnimKind.LOOP -> return 0L
    }
    val room = (durationUs - (other?.durationUs ?: 0L)).coerceAtLeast(0L)
    val step = TextAnimationCatalog.DURATION_STEP_US
    return minOf(TextAnimationCatalog.MAX_DURATION_US, room / step * step)
}

/**
 * Sets caption [itemId]'s [kind] animation to [animId] (null clears it) at its default length: 0.5 s, one cycle at Normal, or 0.04 s a character for Typewriter
 * and Erase, each cut to what fits next to the other animation. An In or Out with no room (see [maxTextAnimationUs]) is refused, and a Loop is always
 * allowed. A kept animation of the same id changes nothing here (use [setTextAnimationLength]); an id this build can't draw is refused.
 */
fun Project.setTextAnimation(itemId: String, kind: TextAnimKind, animId: String?): Project {
    val item = textItem(itemId) ?: return this
    if (animId == null) return replaceText(item.withAnimation(kind, null))
    if (!TextAnimationCatalog.isKnown(kind, animId)) return this
    val current = item.animationOf(kind)
    if (current?.id == animId) return this
    val default = TextAnimationCatalog.defaultOf(kind, animId, item.text)
    val length = if (kind == TextAnimKind.LOOP) {
        // A loop picked after another keeps the speed the user chose (spec: Speed belongs to the tab).
        current?.durationUs ?: default.durationUs
    } else {
        val room = item.maxAnimationUs(kind)
        if (room < TextAnimationCatalog.MIN_DURATION_US) return this
        minOf(default.durationUs, room)
    }
    return replaceText(item.withAnimation(kind, TextAnim(animId, length)))
}

/** Sets the length of caption [itemId]'s In or Out to [durationUs], on the 0.1 s grid and within [maxTextAnimationUs]. No change when the slot is empty. */
fun Project.setTextAnimationLength(itemId: String, kind: TextAnimKind, durationUs: Long): Project {
    if (kind == TextAnimKind.LOOP) return this
    val item = textItem(itemId) ?: return this
    val current = item.animationOf(kind) ?: return this
    val step = TextAnimationCatalog.DURATION_STEP_US
    val snapped = ((durationUs + step / 2) / step) * step
    val max = item.maxAnimationUs(kind).coerceAtLeast(TextAnimationCatalog.MIN_DURATION_US)
    val clamped = snapped.coerceIn(TextAnimationCatalog.MIN_DURATION_US, max)
    return if (clamped == current.durationUs) this else replaceText(item.withAnimation(kind, current.copy(durationUs = clamped)))
}

/** Sets the cycle of caption [itemId]'s Loop to [cycleUs] (one of [TextAnimationCatalog.cycles]); no change when it has no loop or the value isn't a speed. */
fun Project.setTextAnimationSpeed(itemId: String, cycleUs: Long): Project {
    val item = textItem(itemId) ?: return this
    val loop = item.animLoop ?: return this
    if (cycleUs !in TextAnimationCatalog.cycles || cycleUs == loop.durationUs) return this
    return replaceText(item.copy(animLoop = loop.copy(durationUs = cycleUs)))
}

/** Removes all three animations of caption [itemId]; the loop's phase goes back to 0. */
fun Project.clearTextAnimations(itemId: String): Project {
    val item = textItem(itemId) ?: return this
    if (!item.hasAnimation) return this
    return replaceText(item.copy(animIn = null, animOut = null, animLoop = null, loopOffsetUs = 0L))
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
private fun fitToLength(animIn: TextAnim?, animOut: TextAnim?, lengthUs: Long): Pair<TextAnim?, TextAnim?> {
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

/** The animation of caption [this] in [kind]'s slot, or null. */
fun TextItem.animationOf(kind: TextAnimKind): TextAnim? = when (kind) {
    TextAnimKind.IN -> animIn
    TextAnimKind.OUT -> animOut
    TextAnimKind.LOOP -> animLoop
}

private fun TextItem.withAnimation(kind: TextAnimKind, anim: TextAnim?): TextItem = when (kind) {
    TextAnimKind.IN -> copy(animIn = anim)
    TextAnimKind.OUT -> copy(animOut = anim)
    TextAnimKind.LOOP -> copy(animLoop = anim, loopOffsetUs = if (anim == null) 0L else loopOffsetUs)
}

/** The "last style used" of a visit: a new caption takes the style and the three animations (spec P4-11 → Entry and exit, question 2). */
data class LastTextStyle(val style: CaptionStyle, val animations: TextAnimationSet = TextAnimationSet.None)

/** [animations] of the remembered style with Typewriter's and Erase's by-text lengths set for [text] when they were never set by hand (length 0). */
fun TextAnimationSet.resolvedFor(text: String): TextAnimationSet =
    TextAnimationSet(animIn?.let { TextAnimationCatalog.resolved(it, text) }, animOut?.let { TextAnimationCatalog.resolved(it, text) }, animLoop)

/** Whether this set has an animation. */
val TextAnimationSet.isAnimated: Boolean get() = animIn != null || animOut != null || animLoop != null

/** Caption [item]'s animations with nothing else (convenience for the memory). */
fun TextItem.lastStyle(): LastTextStyle = LastTextStyle(style, animations)
