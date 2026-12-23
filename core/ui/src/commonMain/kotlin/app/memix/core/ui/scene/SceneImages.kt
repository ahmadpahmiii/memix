package app.memix.core.ui.scene

import androidx.compose.ui.graphics.ImageBitmap
import app.memix.core.model.project.FrameTimeline
import app.memix.core.model.project.PixelSize

/** A picture decoded for the scene: [image] at the size it was decoded for, and the whole picture's [sourceSize] as shown. */
class SceneBitmap(val image: ImageBitmap, val sourceSize: PixelSize)

/** What a decoded picture is for: the screen can use a GPU-backed bitmap; reading pixels back (the render hook, export) needs a software one. */
enum class SceneImageUse { SCREEN, OFFSCREEN }

/**
 * Decodes the app's copy of a picture at the size it will be drawn at (spec docs/ux/specs/P2-01-photo-editor-shell.md →
 * Performance). Implemented in `:engine:photo` with the phone's own decoder; EXIF orientation is applied.
 */
interface SceneImageSource {
    /**
     * [path] (relative to the app's files directory) scaled down so its long side is at most [maxLongSidePx], never
     * scaled up. Null when the file is missing or can't be decoded. Runs off the main thread; safe to call from it.
     */
    suspend fun decode(path: String, maxLongSidePx: Int, use: SceneImageUse): SceneBitmap?

    /**
     * Opens the animated sticker file [path] (GIF or animated WebP) for frame-by-frame drawing (P4-12b), or null when it is missing, a still picture, or can't be read.
     * The caller closes it. Runs off the main thread; safe to call from it. A platform without the decoders answers null and its stickers stay on the first frame.
     */
    suspend fun openAnimation(path: String): AnimatedPicture? = null
}

/**
 * An animated sticker's file, opened. Frames depend on the ones before them, so a request for the next frame is cheap and an earlier one replays from the first (a loop
 * restart costs one decode). Calls are serialized by the implementation; each [frame] is a new picture the caller may keep.
 */
interface AnimatedPicture {
    /** Which frame shows when; the same table the video editor plays by. */
    val timeline: FrameTimeline

    /** The whole picture's size in pixels as the file says it. */
    val sourceSize: PixelSize

    /** Frame [index] scaled down so its long side is at most [maxLongSidePx] (never up); a software bitmap. Null when it can't be decoded. */
    suspend fun frame(index: Int, maxLongSidePx: Int): SceneBitmap?

    /** Lets go of the decoder. */
    fun close()
}

/** The pictures the scene draws, by the app's copy of the file. Read while drawing, so a picture that arrives redraws only the scene. */
interface SceneImages {
    /** The decoded picture of [path], or null while it isn't ready (or when the file is missing). */
    fun imageOf(path: String): SceneBitmap?

    /** How far [path]'s picture has faded in, 0 to 1 (spec → Before the first draw: 120 ms). */
    fun appearanceOf(path: String): Float

    /**
     * The picture of image layer [layerId] with its geometry and color tools applied (P2-04: [renderEditedPicture]), sized as its
     * crop, or null while it isn't ready or when the layer has no color edit: the scene then draws the file's picture with the
     * geometry only.
     */
    fun processedOf(layerId: String): SceneBitmap? = null

    /**
     * The frame of the animated sticker [path] to draw now (P4-12b: the editor's clock, or the GIF export's frame time), or null to draw [imageOf]'s picture, which is
     * the first frame. Read while drawing, like [imageOf].
     */
    fun stickerFrameOf(path: String): SceneBitmap? = null
}
