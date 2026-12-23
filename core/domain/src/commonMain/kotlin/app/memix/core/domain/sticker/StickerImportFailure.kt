package app.memix.core.domain.sticker

/** Why a picked file didn't become a sticker (spec docs/ux/specs/P4-12-stickers-in-video.md → Add from your files); [code] is the `sticker_import` event's `reason`. */
enum class StickerImportFailure(val code: String) {
    /** Not a GIF, WebP or PNG. */
    UNSUPPORTED("unsupported"),

    /** Over the file size or the picture size limit. */
    TOO_BIG("too_big"),

    /** Over the frame count or the loop length limit. */
    TOO_LONG("too_long"),

    /** A damaged file, or one the phone can't read. */
    UNREADABLE("unreadable"),

    /** The phone ran out of space. */
    STORAGE("storage"),
}
