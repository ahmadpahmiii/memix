package app.memix.core.domain.sticker

import app.memix.core.domain.media.CopyResult
import app.memix.core.domain.media.MediaFiles
import app.memix.core.domain.media.MediaInspector
import app.memix.core.domain.media.MediaPaths
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.MediaRef
import kotlin.uuid.Uuid

/**
 * The PNG (still) stickers in the [StickerStore], newest first; the paths are relative to the files directory. The WhatsApp builder lists this and nothing else: its packs
 * are static, so a GIF or an animated WebP is never offered (spec docs/ux/specs/P4-12-stickers-in-video.md → The WhatsApp builder). Main-safe.
 */
class ListStickersUseCase(private val mediaFiles: MediaFiles) {
    suspend operator fun invoke(): List<String> =
        mediaFiles.listFiles(StickerStore.ROOT)
            .filter { it.endsWith(".png") }
            .sortedWith(compareByDescending<String> { StickerStore.savedAt(it) }.thenByDescending { it })
}

/** A sticker of the [StickerStore] as the video editor's sheet lists it: [animated] says whether its tile gets the badge. */
data class MySticker(val path: String, val format: StickerFormat, val animated: Boolean)

/**
 * Every sticker in the [StickerStore] (PNG, GIF and WebP), newest first (spec docs/ux/specs/P4-12-stickers-in-video.md → The Stickers sheet). A GIF counts as animated by its
 * type; a WebP by its header's animation flag, read from the first bytes only.
 */
class ListMyStickersUseCase(private val mediaFiles: MediaFiles) {
    suspend operator fun invoke(): List<MySticker> =
        mediaFiles.listFiles(StickerStore.ROOT)
            .mapNotNull { path -> StickerFormat.ofExtension(path.substringAfterLast('.', ""))?.let { path to it } }
            .sortedWith(compareByDescending<Pair<String, StickerFormat>> { StickerStore.savedAt(it.first) }.thenByDescending { it.first })
            .map { (path, format) -> MySticker(path, format, animated = isAnimated(path, format)) }

    private suspend fun isAnimated(path: String, format: StickerFormat): Boolean = when (format) {
        StickerFormat.GIF -> true
        StickerFormat.PNG -> false
        StickerFormat.WEBP -> mediaFiles.readHead(path, WEBP_HEAD_BYTES)?.let(StickerFileFacts::webpHeaderSaysAnimated) == true
    }

    private companion object {
        // RIFF header (12) + the VP8X chunk's header and flags.
        const val WEBP_HEAD_BYTES = 32
    }
}

/**
 * Removes a sticker from the store. A sticker already placed in a project keeps working: placing copies the file into the project's
 * folder (spec docs/ux/specs/P2-14-sticker-picker.md → Delete), so this never touches a draft.
 */
class DeleteStickerUseCase(private val mediaFiles: MediaFiles) {
    suspend operator fun invoke(path: String) {
        // Only the store's own files: a path from anywhere else is never deleted here.
        if (path.startsWith("${StickerStore.ROOT}/")) mediaFiles.delete(listOf(path))
    }
}

/**
 * Copies a sticker file into [projectId]'s media folder and measures it, so the layer has its own file and a real shape (an
 * unmeasured sticker would draw as a square), and for an animation its frame count and loop length. Never changes the original file.
 */
class PlaceStickerUseCase(private val mediaFiles: MediaFiles, private val inspector: MediaInspector) {
    /** Places the My stickers file at [storePath]. */
    suspend operator fun invoke(projectId: String, storePath: String): StickerPlacement {
        if (!storePath.startsWith("${StickerStore.ROOT}/")) return StickerPlacement.Missing
        val name = storePath.substringAfterLast('/')
        return place(projectId, storePath, MediaOrigin.CatalogItem("my-sticker/$name"))
    }

    /** Places any sticker file of the app (a pack sticker in the catalog's cache) as [origin]. */
    suspend fun place(projectId: String, sourcePath: String, origin: MediaOrigin): StickerPlacement {
        val format = StickerFormat.ofExtension(sourcePath.substringAfterLast('.', "")) ?: StickerFormat.PNG
        val destination = "${MediaPaths.projectFolder(projectId)}/${Uuid.random()}.${format.extension}"
        when (mediaFiles.copyFile(sourcePath, destination) {}) {
            CopyResult.COPIED -> Unit
            CopyResult.UNREADABLE -> return StickerPlacement.Missing
            CopyResult.STORAGE_FULL -> return StickerPlacement.NoSpace
        }
        val facts = mediaFiles.read(destination)?.let(StickerFileFacts::read)
        val size = facts?.size ?: inspector.inspect(destination, MediaKind.IMAGE)?.pixelSize
        if (size == null) {
            mediaFiles.delete(listOf(destination))
            return StickerPlacement.Missing
        }
        val media = MediaRef(origin, MediaKind.IMAGE, cachedCopyPath = destination, pixelSize = size, animation = facts?.timeline()?.info())
        return StickerPlacement.Placed(media)
    }
}

sealed interface StickerPlacement {
    data class Placed(val media: MediaRef) : StickerPlacement

    /** The store's file is gone or can't be read. */
    data object Missing : StickerPlacement

    data object NoSpace : StickerPlacement
}
