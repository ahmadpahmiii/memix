package app.memix.feature.videoeditor.stickers

import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.ImageBitmap
import app.memix.core.ui.scene.SceneImageSource
import app.memix.core.ui.scene.SceneImageUse

/**
 * The first frames the editor draws stickers with while it, and not the preview, shows them (a finger on one, a held arrow, a commit the preview hasn't shown yet): decoded at
 * the size they are drawn at by the scene's decoder, which keeps the transparency, and asked for once the playhead rests. A picture is held while its sticker is on the
 * timeline's project; [images] is read in draw code, so a picture that arrives redraws only the stand-in.
 */
@Stable
internal class StickerPictures(private val source: SceneImageSource) {
    private val images = mutableStateMapOf<String, ImageBitmap>()
    private val sizes = HashMap<String, Int>()

    /** The decoded picture of [path], or null while it isn't ready (or when the file can't be decoded). */
    fun imageOf(path: String): ImageBitmap? = images[path]

    /** Decodes [path] so its long side is [longSidePx] unless a picture at least that big is held already. */
    suspend fun want(path: String, longSidePx: Int) {
        if ((sizes[path] ?: 0) >= longSidePx) return
        sizes[path] = longSidePx
        source.decode(path, longSidePx, SceneImageUse.SCREEN)?.let { images[path] = it.image }
    }

    /** Lets go of pictures whose stickers are no longer in the project. */
    fun keepOnly(paths: Set<String>) {
        images.keys.filter { it !in paths }.forEach {
            images.remove(it)
            sizes.remove(it)
        }
    }
}
