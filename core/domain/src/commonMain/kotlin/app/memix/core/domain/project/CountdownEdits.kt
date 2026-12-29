package app.memix.core.domain.project

import app.memix.core.model.project.CaptionCatalog
import app.memix.core.model.project.CaptionLook
import app.memix.core.model.project.CaptionStyle
import app.memix.core.model.project.CountdownCatalog
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.Project
import app.memix.core.model.project.TextAnim
import app.memix.core.model.project.TextAnimationCatalog
import app.memix.core.model.project.TextItem
import app.memix.core.model.project.TrackKind
import app.memix.core.model.project.Transform
import kotlin.math.min

/*
 * A countdown (L-40, spec docs/ux/specs/L-40-countdown.md): the main clips numbered down to 1, with a list at the side that fills as they play. It is ordinary captions. Their
 * ids say what they are, so an old draft's countdown is found again, read back and made anew after its clips changed; nothing extra is saved.
 */

/** A countdown as the project has it: [title] (empty without one) and [names], what the list says for each main clip by its id. */
class Countdown(val title: String, val names: Map<String, String>)

/** The clips a countdown numbers, in play order: the first one has the highest number. */
fun Project.countdownClips(): List<MediaClip> = mainVideoClips().sortedBy { it.startUs }

/** The countdown in this project, or null when there is none. */
fun Project.countdown(): Countdown? {
    val items = countdownItems().ifEmpty { return null }
    return Countdown(
        title = items.firstOrNull { it.id == TITLE_ID }?.text.orEmpty(),
        names = items.filter { it.id.startsWith(SHOWN_ID) }.associate { it.id.removePrefix(SHOWN_ID) to it.text.replaceFirst(NUMBER, "") },
    )
}

/**
 * Numbers the main clips down to 1, in place of the countdown that was there: [title] on top for the whole video, and under it a line for each number, which gets its
 * color and its name (from [names], in play order; a blank one leaves the number alone) when its clip starts. Unchanged unless there are 3 to 5 clips.
 */
fun Project.setCountdown(title: String, names: List<String>, measure: CaptionBlockMeasure, newId: () -> String): Project {
    val clips = countdownClips()
    if (clips.size !in CountdownCatalog.MIN_CLIPS..CountdownCatalog.MAX_CLIPS) return this
    val lengthUs = videoLengthUs()
    val height = canvas.heightPx.toFloat()
    val gap = min(canvas.widthPx, canvas.heightPx) * CountdownCatalog.GAP
    val titled = title.trim()
    // From 1 at the top to the first clip's number at the bottom.
    val lines = clips.indices.reversed().map { index ->
        val number = "${clips.size - index}."
        val name = names.getOrNull(index)?.trim().orEmpty()
        CountdownLine(clips[index], number, if (name.isEmpty()) number else "$number $name")
    }
    val sizes = lines.map { sizeOf(it.shown, CountdownCatalog.shown, measure) }
    val listTop = height * CountdownCatalog.LIST_TOP
    // Long names or a wide canvas: the whole list gets smaller, so it never runs into the bottom.
    val room = height * CountdownCatalog.BOTTOM - listTop - gap * (lines.size - 1)
    val scale = min(CountdownCatalog.LIST_SCALE, room / sizes.sumOf { it.second.toDouble() }.toFloat()).coerceAtLeast(CaptionCatalog.MIN_SCALE)

    var edited = countdownItems().fold(this) { project, item -> project.deleteItem(item.id) }
    fun land(item: TextItem) {
        edited = edited.withItemOnFreeLane(item, TrackKind.TEXT, edited.tracks().filter { it.kind == TrackKind.TEXT }, newId())
    }
    if (titled.isNotEmpty()) {
        val titleTop = height * CountdownCatalog.TOP
        val titleHeight = sizeOf(titled, CountdownCatalog.waiting, measure).second
        val titleScale = min(CountdownCatalog.TITLE_SCALE, (listTop - titleTop - gap) / titleHeight).coerceAtLeast(CaptionCatalog.MIN_SCALE)
        land(TextItem(TITLE_ID, 0L, lengthUs, titled, CountdownCatalog.waiting, Transform(CENTER, (titleTop + titleHeight * titleScale / 2) / height, titleScale)))
    }
    var y = listTop
    lines.forEachIndexed { row, line ->
        val (number, shown) = sizeOf(line.number, CountdownCatalog.waiting, measure) to sizes[row]
        val startUs = line.clip.startUs
        if (startUs > 0) land(TextItem(WAITING_ID + line.clip.id, 0L, startUs, line.number, CountdownCatalog.waiting, atSide(number, y, scale)))
        val popIn = TextAnim(TextAnimationCatalog.IN_POP, CountdownCatalog.POP_IN_US)
        land(TextItem(SHOWN_ID + line.clip.id, startUs, lengthUs - startUs, line.shown, CountdownCatalog.shown, atSide(shown, y, scale), animIn = popIn))
        y += shown.second * scale + gap
    }
    return edited
}

/** The captions of this project's countdown. */
fun Project.countdownItems(): List<TextItem> = tracks().filter { it.kind == TrackKind.TEXT }.flatMap { it.items }.filterIsInstance<TextItem>().filter { it.id.startsWith(COUNTDOWN_ID) }

private class CountdownLine(val clip: MediaClip, val number: String, val shown: String)

private fun Project.sizeOf(text: String, style: CaptionStyle, measure: CaptionBlockMeasure): Pair<Float, Float> =
    measure.measure(text, style, canvas.widthPx, canvas.heightPx, CaptionLook.Text).let { it.widthPx.toFloat() to it.heightPx.toFloat() }

// Its left edge on the margin and its top at [topPx].
private fun Project.atSide(size: Pair<Float, Float>, topPx: Float, scale: Float): Transform {
    val left = min(canvas.widthPx, canvas.heightPx) * CountdownCatalog.MARGIN
    return Transform((left + size.first * scale / 2) / canvas.widthPx, (topPx + size.second * scale / 2) / canvas.heightPx, scale)
}

private const val COUNTDOWN_ID = "countdown-"
private const val TITLE_ID = COUNTDOWN_ID + "title"
private const val WAITING_ID = COUNTDOWN_ID + "waiting-"
private const val SHOWN_ID = COUNTDOWN_ID + "shown-"
private const val CENTER = 0.5f

/** "5. " in front of a name. */
private val NUMBER = Regex("""^\d+\.\s*""")
