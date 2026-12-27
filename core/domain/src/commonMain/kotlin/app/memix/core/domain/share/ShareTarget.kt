package app.memix.core.domain.share

/**
 * Where the Exported screen can send the saved file (spec P5-05). The declaration order is the order of the tiles and never changes
 * (the PRD's: muscle memory works). [analyticsValue] is the `share_target` value.
 */
enum class ShareTarget(val analyticsValue: String, val takesPictures: Boolean = true) {
    TIKTOK("tiktok"),
    INSTAGRAM("instagram"),
    WHATSAPP("whatsapp"),

    /** The YouTube app: it takes video only. Whether it lands in Shorts is YouTube's call (decision 9A: relabel the tile if it doesn't). */
    YOUTUBE_SHORTS("youtube_shorts", takesPictures = false),

    /** The phone's gallery app opening the saved file. Always offered on Android. */
    GALLERY("gallery"),

    /** iOS's own name for [GALLERY]: the Photos app, with its own label and the same `share_target` value. Offered only on iOS, unless the user refused Photos. */
    PHOTOS("gallery"),

    /** The system share sheet, the way to every other app. Always offered. */
    MORE("more"),
    ;

    /** True for the targets that are another app on the phone, which may not be installed. */
    val isApp: Boolean get() = this != GALLERY && this != PHOTOS && this != MORE
}

/** The saved file to share: the gallery item's content URI as [location] and its [mimeType] (`video/mp4`, `image/jpeg`, ...). */
data class SharedFile(val location: String, val mimeType: String) {
    val isPicture: Boolean get() = mimeType.startsWith(PICTURE_MIME_PREFIX)
}

/** A tile of the share row. [iconPng] is the target app's own launcher icon read from the phone, null for Gallery, More and an unreadable icon. */
class ShareOption(val target: ShareTarget, val iconPng: ByteArray? = null)

/**
 * The tiles to show, in the fixed order: the apps the phone answered for [installed] that can take this file's type, then Gallery and More,
 * which are always there (so the row never lacks a way out). Anything in [installed] that isn't an app target, or repeats one, is ignored.
 * [galleryTile] is the phone's own gallery tile ([ShareTarget.GALLERY] or, on iOS, [ShareTarget.PHOTOS]), or null when there is none (iOS, Photos refused: More stays).
 */
fun shareRowOf(file: SharedFile, installed: List<ShareOption>, galleryTile: ShareTarget? = ShareTarget.GALLERY): List<ShareOption> {
    val apps = installed
        .filter { it.target.isApp && (it.target.takesPictures || !file.isPicture) }
        .distinctBy { it.target }
    val always = listOfNotNull(galleryTile, ShareTarget.MORE).map { ShareOption(it) }
    return (apps + always).sortedBy { it.target.ordinal }
}

private const val PICTURE_MIME_PREFIX = "image/"
