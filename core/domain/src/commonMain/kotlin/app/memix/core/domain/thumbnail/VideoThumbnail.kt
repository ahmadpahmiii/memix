package app.memix.core.domain.thumbnail

import app.memix.core.domain.project.CaptionBlockMeasure
import app.memix.core.domain.template.QuickSlot
import app.memix.core.domain.template.fitWords
import app.memix.core.domain.video.ExportedVideo
import app.memix.core.model.project.Canvas
import app.memix.core.model.project.CaptionLook
import app.memix.core.model.project.CaptionStyle
import app.memix.core.model.project.ImageLayer
import app.memix.core.model.project.Layer
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.TextLayer
import app.memix.core.model.project.Transform
import app.memix.core.model.project.coveredImageSize
import app.memix.core.model.project.fittedImageSize
import app.memix.core.model.template.SlotBox
import kotlin.math.min

/*
 * The picture a video is posted with (L-42, spec docs/ux/specs/L-42-thumbnail.md): a frame of the finished video or a photo, with a big title. It is an ordinary
 * photo scene, so the photo editor's drawing and export make it, and "More tools" can open it there.
 */

/** Where the title sits in the part a profile shows. */
enum class TitlePlace { TOP, MIDDLE, BOTTOM }

/** The words on a thumbnail; blank is none. */
data class ThumbnailTitle(val text: String, val style: CaptionStyle, val place: TitlePlace)

/** The most a title holds. Three to six words work best; this is room for a long one. */
const val MAX_TITLE_CHARACTERS = 60

/** The finished [video] as something a [app.memix.core.domain.video.ThumbnailReader] can read. Never saved in a project: it is the user's file, not the app's copy. */
fun ExportedVideo.asMedia(): MediaRef = MediaRef(MediaOrigin.CatalogItem("exported-video"), MediaKind.VIDEO, cachedCopyPath = location, durationUs = durationUs)

/**
 * The share of a thumbnail [canvas] pixels big that a profile page shows, as width and height from 0 to 1: the biggest 3:4 in its middle. A wide one is shown whole
 * (YouTube), so it is all of it.
 */
fun profileShareOf(canvas: PixelSize): SlotBox {
    val aspect = canvas.widthPx.toFloat() / canvas.heightPx
    return SlotBox(width = if (aspect > 1f) 1f else min(1f, PROFILE_ASPECT / aspect), height = if (aspect > 1f) 1f else min(1f, aspect / PROFILE_ASPECT))
}

/** The thumbnail's layers: [picture] covering [canvas], and [title] as big as its place allows, always whole on a profile page. */
fun thumbnailLayers(canvas: Canvas, picture: MediaRef, title: ThumbnailTitle, measure: CaptionBlockMeasure): List<Layer> {
    val size = PixelSize(canvas.widthPx, canvas.heightPx)
    val shown = picture.pixelSize ?: size
    val fitted = fittedImageSize(shown, size).width
    val image = ImageLayer(PICTURE_ID, picture, Transform(scale = if (fitted > 0f) coveredImageSize(shown, size).width / fitted else 1f))
    if (title.text.isBlank()) return listOf(image)
    return listOf(image, titleLayer(title, size, measure))
}

private fun titleLayer(title: ThumbnailTitle, canvas: PixelSize, measure: CaptionBlockMeasure): TextLayer {
    val profile = profileShareOf(canvas)
    val box = SlotBox(profile.width * TITLE_WIDTH, profile.height * TITLE_HEIGHT)
    val words = fitWords(QuickSlot.Words(TITLE_ID, box), title.text, title.style, Transform(), canvas, measure, biggest = BIGGEST_TITLE)
    val height = measure.measure(words.text, title.style, canvas.widthPx, canvas.heightPx, CaptionLook.Text).heightPx * words.transform.scale / canvas.heightPx
    val edge = (1 - profile.height) / 2
    val centerY = when (title.place) {
        TitlePlace.TOP -> edge + profile.height * TOP_ROOM + height / 2
        TitlePlace.MIDDLE -> CENTER
        TitlePlace.BOTTOM -> 1 - edge - profile.height * BOTTOM_ROOM - height / 2
    }
    return TextLayer(TITLE_ID, words.text, title.style, words.transform.copy(centerY = centerY))
}

private const val PICTURE_ID = "thumbnail-picture"
private const val TITLE_ID = "thumbnail-title"
private const val PROFILE_ASPECT = 3f / 4f

/** Shares of what a profile shows. The apps write the number of views at the bottom, so there is more room there. */
private const val TITLE_WIDTH = 0.88f
private const val TITLE_HEIGHT = 0.36f
private const val TOP_ROOM = 0.06f
private const val BOTTOM_ROOM = 0.12f
private const val CENTER = 0.5f

/** A one-word title is as big as this many captions. */
private const val BIGGEST_TITLE = 3.5f
