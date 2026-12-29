package app.memix.core.domain.template

import app.memix.core.domain.project.CaptionBlockMeasure
import app.memix.core.domain.project.editText
import app.memix.core.domain.project.layers
import app.memix.core.domain.project.mainClip
import app.memix.core.domain.project.mainTrack
import app.memix.core.domain.project.photoCanvasFor
import app.memix.core.domain.project.replaceClipMedia
import app.memix.core.domain.project.replaceLayer
import app.memix.core.domain.project.replaceText
import app.memix.core.domain.project.setCellPhoto
import app.memix.core.domain.project.textItem
import app.memix.core.domain.project.tracks
import app.memix.core.model.project.BubbleLayer
import app.memix.core.model.project.CaptionBarFormat
import app.memix.core.model.project.CaptionLook
import app.memix.core.model.project.CaptionStyle
import app.memix.core.model.project.CropRect
import app.memix.core.model.project.DemotivationalFormat
import app.memix.core.model.project.ImageEdit
import app.memix.core.model.project.ImageLayer
import app.memix.core.model.project.Layer
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.PanelsFormat
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.model.project.ProjectType
import app.memix.core.model.project.TextItem
import app.memix.core.model.project.TextLayer
import app.memix.core.model.project.Transform
import app.memix.core.model.project.hasSameShape
import app.memix.core.model.project.isAsPlaced
import app.memix.core.model.project.mainPhoto
import app.memix.core.model.project.placeMainPhoto
import app.memix.core.model.project.shownSize
import app.memix.core.model.project.withEdit
import app.memix.core.model.template.SlotBox
import app.memix.core.model.template.TemplateSpec
import kotlin.math.abs
import kotlin.math.min

/*
 * Changing the words and the pictures of a finished meme, one tap each (spec docs/ux/specs/L-23-fast-memes.md → L-25, L-26). A ready template and
 * "Make another like this" open an ordinary project in its editor together with a [QuickFill]: the list of what is worth changing first.
 */

/** One thing to change: the [itemId] of a layer, a caption or a clip of the project. */
sealed interface QuickSlot {
    val itemId: String

    /** Words. New ones fill [box] when there is one, and are shown in [mixedCase] when the joke asks for it. */
    data class Words(override val itemId: String, val box: SlotBox? = null, val mixedCase: Boolean = false) : QuickSlot

    data class Picture(override val itemId: String) : QuickSlot

    companion object {
        /** The photo in cell [index] of a Panels format, which has no layer of its own. */
        internal fun cell(index: Int) = Picture("$CELL$index")

        internal fun cellIndexOf(itemId: String): Int? = if (itemId.startsWith(CELL)) itemId.removePrefix(CELL).toIntOrNull() else null

        private const val CELL = "cell:"
    }
}

/**
 * What can be changed first in an open project, in order. [cast] is offered next to the user's own photos when a picture is changed. With [typesAtOnce]
 * the editor opens on typing the first words; a video opens on its preview instead, so it can be played first.
 */
data class QuickFill(val slots: List<QuickSlot>, val cast: List<MediaRef> = emptyList(), val typesAtOnce: Boolean = false)

/** The [QuickFill] waiting for a project that is about to open. Only for this app run: the project itself is an ordinary one. Main thread only. */
class QuickFills {
    private val waiting = HashMap<String, QuickFill>()

    /** The last project made from a ready template, as it was saved; an unchanged one is dropped when the next is opened. */
    var lastReady: Project? = null

    fun put(projectId: String, fill: QuickFill) {
        waiting[projectId] = fill
    }

    /** The fill for [projectId], once: opening the draft again later is ordinary editing. */
    fun take(projectId: String): QuickFill? = waiting.remove(projectId)
}

/** The slots of a template whose whole meme is [TemplateSpec.scene]. */
fun TemplateSpec.quickSlots(): List<QuickSlot> =
    captionSlots.map { QuickSlot.Words(it.id, it.box, it.mixedCase) } + mediaSlots.map { QuickSlot.Picture(it.id) }

/** Everything worth changing in this meme to make another like it: its photos or clips, then its words from top to bottom (a video's: from start to end). */
fun Project.quickSlots(): List<QuickSlot> = when (type) {
    ProjectType.PHOTO -> {
        val shown = layers().filterNot { it.hidden || it.locked }
        val cells = (photo?.format as? PanelsFormat)?.cells.orEmpty().mapIndexedNotNull { index, cell -> cell.source?.let { QuickSlot.cell(index) } }
        cells + shown.filterIsInstance<ImageLayer>().map { QuickSlot.Picture(it.id) } +
            shown.filter { it is TextLayer || it is BubbleLayer }.sortedBy { it.transform.centerY }.map { QuickSlot.Words(it.id) }
    }
    ProjectType.VIDEO ->
        mainTrack()?.items.orEmpty().filterIsInstance<MediaClip>().filter { it.freeze == null }.sortedBy { it.startUs }.map { QuickSlot.Picture(it.id) } +
            tracks().flatMap { it.items }.filterIsInstance<TextItem>().sortedBy { it.startUs }.map { QuickSlot.Words(it.id) }
}

/** The picture or clip [itemId] shows now, or null when it is gone or holds none. */
fun Project.pictureOf(itemId: String): MediaRef? =
    QuickSlot.cellIndexOf(itemId)?.let { (photo?.format as? PanelsFormat)?.cells?.getOrNull(it)?.source }
        ?: (layers().firstOrNull { it.id == itemId } as? ImageLayer)?.source
        ?: mainClip(itemId)?.source

/** The words [itemId] shows now, or null when it is gone or holds none. */
fun Project.wordsOf(itemId: String): String? = when (val layer = layers().firstOrNull { it.id == itemId }) {
    is TextLayer -> layer.text
    is BubbleLayer -> layer.text
    null -> textItem(itemId)?.text
    else -> null
}

/** [typed] in the place of the words of [slot]. Blank words change nothing: what is on the picture stays. */
fun Project.fillWords(slot: QuickSlot.Words, typed: String, measure: CaptionBlockMeasure): Project {
    if (typed.isBlank()) return this
    val size = PixelSize(canvas.widthPx, canvas.heightPx)
    layers().firstOrNull { it.id == slot.itemId }?.let { layer -> return replaceLayer(slot.itemId) { layer.withWords(slot, typed, size, measure) } }
    val item = textItem(slot.itemId) ?: return this
    val fitted = fitWords(slot, typed, item.style, item.transform, size, measure)
    return editText(item.id, fitted.text).let { edited -> edited.textItem(item.id)?.let { edited.replaceText(it.copy(transform = fitted.transform)) } ?: edited }
}

/** This text or bubble with [typed] as its words, as [fillWords] leaves it; also what the canvas shows while they are typed. */
fun Layer.withWords(slot: QuickSlot.Words, typed: String, canvas: PixelSize, measure: CaptionBlockMeasure): Layer = when (this) {
    is TextLayer -> fitWords(slot, typed, style, transform, canvas, measure).let { copy(text = it.text, transform = it.transform) }
    is BubbleLayer -> copy(text = typed)
    else -> this
}

/** Words as they go on the canvas: with their line breaks, at the size that fits. */
class FittedWords(val text: String, val transform: Transform)

/**
 * The size and line breaks that show [typed] as big as the slot's box allows, tried over every number of lines up to [MAX_LINES]; words the user
 * broke into lines keep them. They never get bigger than [biggest] times a caption. Without a box the words keep their size, or shrink until they stay inside the canvas.
 */
fun fitWords(slot: QuickSlot.Words, typed: String, style: CaptionStyle, now: Transform, canvas: PixelSize, measure: CaptionBlockMeasure, biggest: Float = BIGGEST): FittedWords {
    val text = if (slot.mixedCase) mixedCase(typed) else typed
    fun scaleOf(lines: String, width: Float, height: Float): Float {
        val block = measure.measure(lines, style, canvas.widthPx, canvas.heightPx, CaptionLook.Text)
        return if (block.widthPx <= 0f || block.heightPx <= 0f) 1f else min(width / block.widthPx, height / block.heightPx)
    }
    val box = slot.box
    if (box == null) {
        val room = 2 * EDGE_ROOM
        val scale = scaleOf(text, room * min(now.centerX, 1 - now.centerX) * canvas.widthPx, room * min(now.centerY, 1 - now.centerY) * canvas.heightPx)
        return FittedWords(text, if (scale < now.scale) now.copy(scale = scale.coerceAtLeast(min(SMALLEST, now.scale))) else now)
    }
    val words = text.split(WHITESPACE).filter { it.isNotEmpty() }
    val tries = if ('\n' in text.trim()) listOf(text.trim()) else (1..min(words.size, MAX_LINES)).map { inLines(words, it) }.distinct()
    val (best, scale) = tries.map { it to scaleOf(it, box.width * canvas.widthPx, box.height * canvas.heightPx) }.maxBy { it.second }
    return FittedWords(best, now.copy(scale = scale.coerceIn(SMALLEST, biggest)))
}

/** [words] over at most [lines] lines, the longest line as short as it can be. */
private fun inLines(words: List<String>, lines: Int): String {
    var width = words.maxOf { it.length }
    while (true) {
        val wrapped = wrap(words, width)
        if (wrapped.size <= lines) return wrapped.joinToString("\n")
        width++
    }
}

private fun wrap(words: List<String>, width: Int): List<String> = words.fold(mutableListOf()) { lines, word ->
    val last = lines.lastOrNull()
    if (last != null && last.length + 1 + word.length <= width) lines[lines.lastIndex] = "$last $word" else lines += word
    lines
}

/** Every second letter a capital: "i cAn DrIvE". A script without capitals stays as it is. */
internal fun mixedCase(text: String): String {
    var letters = 0
    return text.map { char -> if (char.isLetter() && letters++ % 2 == 1) char.uppercaseChar() else char.lowercaseChar() }.joinToString("")
}

/**
 * [media] in the place of the picture or clip [itemId]. A photo that filled the canvas brings its own shape, as a photo picked for a new meme does;
 * any other takes the old one's place and shape, cut around its middle. The color look stays; turns and a removed background go with the old picture.
 */
fun Project.swapPicture(itemId: String, media: MediaRef): Project {
    if (mainClip(itemId) != null) return replaceClipMedia(itemId, media)
    if (media.kind != MediaKind.IMAGE) return this
    QuickSlot.cellIndexOf(itemId)?.let { return setCellPhoto(it, media) }
    val layer = layers().firstOrNull { it.id == itemId } as? ImageLayer ?: return this
    val look = layer.edit?.let { ImageEdit(adjust = it.adjust, filter = it.filter, deepFry = it.deepFry) } ?: ImageEdit.NONE
    val swapped = layer.copy(source = media, cutOut = null).withEdit(look)
    val photo = media.pixelSize ?: return replaceLayer(itemId) { swapped }
    val old = layer.source.pixelSize?.let { layer.shownSize(it) } ?: return replaceLayer(itemId) { swapped }
    val size = PixelSize(canvas.widthPx, canvas.heightPx)
    val format = this.photo?.format
    val placed = layer.id == layers().mainPhoto()?.id && isAsPlaced(layer, format, size)
    return when {
        placed && (format is CaptionBarFormat || format is DemotivationalFormat) -> replaceLayer(itemId) { swapped.copy(transform = placeMainPhoto(format, size, photo)) }
        placed && hasSameShape(old, size) -> {
            val shape = photoCanvasFor(photo)
            copy(canvas = canvas.copy(ratio = shape.ratio, widthPx = shape.widthPx, heightPx = shape.heightPx)).replaceLayer(itemId) { swapped }
        }
        else -> replaceLayer(itemId) { swapped.withEdit(look.copy(crop = middleOf(photo, old))) }
    }
}

// The largest part of [photo] around its middle that has the shape of [wanted].
private fun middleOf(photo: PixelSize, wanted: PixelSize): CropRect {
    val shape = (wanted.widthPx.toFloat() / wanted.heightPx) / (photo.widthPx.toFloat() / photo.heightPx)
    if (abs(shape - 1f) < NO_CROP) return CropRect.Full
    return if (shape < 1f) CropRect(left = (1 - shape) / 2, right = (1 + shape) / 2) else CropRect(top = (1 - 1 / shape) / 2, bottom = (1 + 1 / shape) / 2)
}

private val WHITESPACE = Regex("\\s+")
private const val MAX_LINES = 7
private const val EDGE_ROOM = 0.96f
private const val NO_CROP = 0.01f

/** The sizes words may take in a box, as a caption's scale: a third of the usual caption, and one and a half times. */
private const val SMALLEST = 0.3f
private const val BIGGEST = 1.5f
