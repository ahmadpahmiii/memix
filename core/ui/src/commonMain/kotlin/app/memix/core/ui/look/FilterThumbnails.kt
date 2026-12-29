package app.memix.core.ui.look

import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.ImageBitmap
import app.memix.core.model.project.FilterRef
import app.memix.core.model.project.EffectCatalog
import app.memix.core.model.project.FunnyFace
import app.memix.core.model.project.ImageEdit
import app.memix.core.model.project.ImageEffect
import app.memix.core.model.project.ImportedLook
import app.memix.core.model.project.LightLook
import app.memix.core.model.project.PhotoLight
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.pictureZoom
import app.memix.core.ui.scene.ImageToolRenderer
import app.memix.core.ui.scene.SceneBitmap
import app.memix.core.ui.scene.SceneImageSource
import app.memix.core.ui.scene.SceneImageUse
import app.memix.core.ui.scene.renderEditedPicture
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The Filters tab's tiles (None, the user's own looks and the 32 filters; spec docs/ux/specs/P2-04-image-tools.md → Filters tab; P4-07 for the video editor's, made from a frame): the layer's picture, its geometry edits included
 * and its other color edits not, with each filter on at 100%. Made on demand from a small decode of the picture (never the original at
 * full size), one tile at a time in strip order so the first visible ones come first, and kept for the panel's visit.
 * A tile not made yet is absent: the strip shows a `surface-raised` square.
 */
@Stable
class FilterThumbnails(private val source: SceneImageSource?, private val tools: ImageToolRenderer, private val scope: CoroutineScope) {
    private val made = mutableStateMapOf<String, ImageBitmap>()
    private var job: Job? = null
    private var shownFor: Pair<Any, ImageEdit>? = null
    private var ids: List<String?> = emptyList()
    private var lights = emptyList<PhotoLight>()

    /** The tile of filter [id], or of None for null. */
    fun tileOf(id: String?): ImageBitmap? = made[id ?: NONE_KEY]

    /** The tile of effect [id] (L-62), or of None for null. */
    fun effectTileOf(id: String?): ImageBitmap? = tileOf(id?.let { EFFECT_PREFIX + it })

    /** The tile of the ready-made [face] (L-17), or of the face as it is for null. */
    fun faceTileOf(face: FunnyFace?): ImageBitmap? = tileOf(face?.let { FACE_PREFIX + it.id })

    /** The tile of the ready-made light [look] (L-66), or of the photo without one for null. */
    fun lightTileOf(look: LightLook?): ImageBitmap? = tileOf(look?.let { LIGHT_PREFIX + it.id })

    /** The whole picture [path] of [sourceSize] turned by [quarterTurns], encoded, for the finder of a face's lines (L-60); null when it can't be read. */
    suspend fun wholePicture(path: String, sourceSize: PixelSize, quarterTurns: Int): ByteArray? {
        val picture = source?.decode(path, FACES_LONG_SIDE_PX, SceneImageUse.OFFSCREEN)?.copy(sourceSize) ?: return null
        return renderEditedPicture(picture, ImageEdit(quarterTurns = quarterTurns), FACES_LONG_SIDE_PX, tools)?.let { tools.encodePng(it) }
    }

    /** The None tile as an encoded picture, for the face finder; null until it is made. */
    suspend fun encodedPicture(): ByteArray? = tileOf(null)?.let { tools.encodePng(it) }

    /** The picture without any filter or color edit as 0xAARRGGBB pixels, for Auto; null until its tile is made. */
    fun picturePixels(): IntArray? = tileOf(null)?.let { tile -> IntArray(tile.width * tile.height).also { tile.readPixels(it) } }

    /** Starts making the tiles for [path] of [sourceSize] shaped by [geometry]; a call for the same picture and shape changes nothing. */
    fun show(path: String, sourceSize: PixelSize, geometry: ImageEdit?, imported: List<ImportedLook>) {
        val shape = (geometry ?: ImageEdit.NONE).geometryOnly
        start(path to shape, stripIds(imported)) { source?.decode(path, RAW_LONG_SIDE_PX, SceneImageUse.OFFSCREEN)?.copy(sourceSize) to shape }
    }

    /** As [show], with the [effects] (their ids, L-62) in place of the filters; tiles already made for the same picture and shape are kept. */
    fun showEffects(path: String, sourceSize: PixelSize, geometry: ImageEdit?, effects: List<String>) {
        val shape = (geometry ?: ImageEdit.NONE).geometryOnly
        start(path to shape, listOf<String?>(null) + effects.map { EFFECT_PREFIX + it }) { source?.decode(path, RAW_LONG_SIDE_PX, SceneImageUse.OFFSCREEN)?.copy(sourceSize) to shape }
    }

    /** As [show], with the ready-made funny faces (L-17) on the one face [around] has, cropped to it. */
    fun showFaces(path: String, sourceSize: PixelSize, around: ImageEdit) = showAround(path, sourceSize, around, FunnyFace.entries.map { FACE_PREFIX + it.id })

    /** As [showFaces], with the ready-made [lights] (L-66). */
    fun showLights(path: String, sourceSize: PixelSize, around: ImageEdit, lights: List<PhotoLight>) {
        this.lights = lights
        showAround(path, sourceSize, around, lights.map { LIGHT_PREFIX + it.id })
    }

    private fun showAround(path: String, sourceSize: PixelSize, around: ImageEdit, wanted: List<String>) {
        val longSide = (TILE_LONG_SIDE_PX * around.pictureZoom(sourceSize)).roundToInt().coerceIn(RAW_LONG_SIDE_PX, MOST_RAW_LONG_SIDE_PX)
        start(path to around, listOf<String?>(null) + wanted) { source?.decode(path, longSide, SceneImageUse.OFFSCREEN)?.copy(sourceSize) to around }
    }

    /**
     * Starts making the tiles from [picture] itself (the video editor's frame at the playhead), kept under [key] and shaped by [geometry]'s crop and turn: a call with the same key
     * changes nothing, so the tiles stay while the panel is open and are not made again as the playhead moves (spec P4-07 → The panel).
     */
    fun showPicture(key: Any, picture: SceneBitmap, geometry: ImageEdit?, imported: List<ImportedLook>) {
        val shape = (geometry ?: ImageEdit.NONE).geometryOnly
        start(key to shape, stripIds(imported)) { picture to shape }
    }

    // A look added to the same picture makes only its own tile.
    private fun start(identity: Pair<Any, ImageEdit>, wanted: List<String?>, load: suspend () -> Pair<SceneBitmap?, ImageEdit>) {
        if (shownFor == identity && ids == wanted) return
        if (shownFor != identity) made.clear()
        shownFor = identity
        ids = wanted
        job?.cancel()
        job = scope.launch {
            val (picture, shape) = load()
            if (picture == null) return@launch
            for (id in wanted) {
                if ((id ?: NONE_KEY) in made) continue
                val tile = renderEditedPicture(picture, shape.withLook(id), TILE_LONG_SIDE_PX, tools) ?: continue
                made[id ?: NONE_KEY] = tile
            }
        }
    }

    /** Lets go of every tile (the panel closed). */
    fun release() {
        job?.cancel()
        job = null
        shownFor = null
        made.clear()
    }

    private fun ImageEdit.withLook(id: String?): ImageEdit = when {
        id == null -> this
        id.startsWith(EFFECT_PREFIX) -> id.removePrefix(EFFECT_PREFIX).let { copy(effect = ImageEffect(it, EffectCatalog.of(it)?.defaultIntensity ?: 1f)) }
        id.startsWith(FACE_PREFIX) -> FunnyFace.entries.first { FACE_PREFIX + it.id == id }.let { funny -> copy(faces = faces.map { it.copy(amounts = funny.amounts) }) }
        id.startsWith(LIGHT_PREFIX) -> copy(light = lights.first { LIGHT_PREFIX + it.id == id })
        else -> copy(filter = FilterRef(id))
    }

    private fun SceneBitmap.copy(size: PixelSize) = SceneBitmap(image, size)

    private companion object {
        const val NONE_KEY = "none"
        const val EFFECT_PREFIX = "effect:"
        const val FACE_PREFIX = "face:"
        const val LIGHT_PREFIX = "light:"
        const val RAW_LONG_SIDE_PX = 512

        /** A face far away in a big photo. */
        const val MOST_RAW_LONG_SIDE_PX = 2048

        /** Every face in a group photo is big enough for its lines here. */
        const val FACES_LONG_SIDE_PX = 1280
        const val TILE_LONG_SIDE_PX = 320
    }
}
