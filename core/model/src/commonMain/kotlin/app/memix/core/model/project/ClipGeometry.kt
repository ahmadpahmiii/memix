package app.memix.core.model.project

import kotlin.math.roundToInt

/**
 * The picture-shape part of a clip's [MediaClip.edit] (P4-16; spec docs/ux/specs/P4-16-clip-crop-rotate-flip-fit.md → How it draws): clockwise
 * quarter turns, then mirrors of the turned picture as seen, then the crop as fractions of that picture, which is the photo editor's [ImageEdit]
 * geometry with no Straighten. The color part (P4-07) is the clip's [look]; a clip's geometry and look never touch each other.
 */
data class ClipGeometry(
    val quarterTurns: Int = 0,
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    val crop: CropRect = CropRect.Full,
) {
    /** True when the picture is drawn as the file has it. */
    val isNone: Boolean get() = this == NONE

    /** The picture [picture] (the file's size as shown) after the turns and the crop: the shape Fit and Fill work on. */
    fun shownSize(picture: PixelSize): PixelSize = toEdit().shownSize(picture)

    /** This geometry as an [ImageEdit] with no color part, for the functions the photo editor already has. */
    fun toEdit(): ImageEdit = ImageEdit(quarterTurns = quarterTurns, flipH = flipH, flipV = flipV, crop = crop)

    /**
     * A short file-name-safe text that differs for every geometry, empty for none: a picture drawn with this geometry (a draft's cover) is named after it, so a
     * change of crop, turn or mirror names a new file.
     */
    val fileTag: String
        get() = if (isNone) "" else "-g$quarterTurns${if (flipH) "h" else ""}${if (flipV) "v" else ""}-${permilleOf(crop.left)}-${permilleOf(crop.top)}-${permilleOf(crop.right)}-${permilleOf(crop.bottom)}"

    private fun permilleOf(fraction: Float): Int = (fraction * PERMILLE).roundToInt()

    companion object {
        val NONE = ClipGeometry()
        private const val PERMILLE = 1000f
    }
}

/** The clip's crop, turns and mirrors; [ClipGeometry.NONE] when it has none. */
val MediaClip.geometry: ClipGeometry
    get() = edit?.let { ClipGeometry(it.quarterTurns, it.flipH, it.flipV, it.crop) } ?: ClipGeometry.NONE

/**
 * The size of the picture this clip draws, after its turns and crop; null when the file's size isn't known (media added before schema 2).
 * Everything that sizes a clip (Fit and Fill, an overlay's box, the mask's box, the ratio rule, the decode size) reads this one value.
 */
val MediaClip.shownSize: PixelSize?
    get() = source.pixelSize?.takeIf { it.widthPx > 0 && it.heightPx > 0 }?.let { geometry.shownSize(it) }

/**
 * This clip with [geometry] as its crop, turns and mirrors and the rest of its edit (P4-07's look) kept. An edit left with nothing in it is
 * dropped, so a clip with no edit is exactly as drafts saved before P4-16 were.
 */
fun MediaClip.withGeometry(geometry: ClipGeometry): MediaClip {
    val updated = (edit ?: ImageEdit.NONE).copy(quarterTurns = geometry.quarterTurns, flipH = geometry.flipH, flipV = geometry.flipV, straighten = 0f, crop = geometry.crop)
    return copy(edit = updated.takeUnless { it.isNeutral })
}
