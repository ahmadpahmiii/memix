package app.memix.core.model.project

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A photo, video or audio file used in a project: where it came from, plus the app's own copy of it,
 * so a draft still opens after the original is moved or deleted from the gallery.
 */
@Serializable
data class MediaRef(
    val origin: MediaOrigin,
    val kind: MediaKind,
    /**
     * The app's copy, relative to the app's files directory. Relative because iOS moves the app's
     * container on every app update, which breaks absolute paths. Null until the copy exists.
     */
    val cachedCopyPath: String? = null,
    /**
     * How long the whole source file plays, in microseconds, measured when it was imported. A clip can't be
     * trimmed past it, and the preview player needs it up front. Null for photos, and for media added before
     * schema version 2.
     */
    val durationUs: Long? = null,
    /**
     * The picture's size as it is shown, rotation applied (a portrait phone video is taller than wide),
     * measured when it was imported. Null for audio, and for media added before schema version 2.
     */
    val pixelSize: PixelSize? = null,
    /**
     * Whether the file has a sound track this phone can play, checked when it was imported; false for photos.
     * The editor's volume and detach tools need it. Null for media added before schema version 2: read it from
     * the copy when the editor opens.
     */
    val hasAudio: Boolean? = null,
    /**
     * What an animated sticker's file does (P4-12a, schema 23): its frame count and how long one loop lasts, measured when the file was imported. Null for every
     * still picture, video and sound, and for a sticker copy saved before 23 until the editor reads it from the file.
     */
    val animation: AnimationInfo? = null,
)

/** The measured facts of an animated picture (GIF or WebP): [frameCount] frames that together play [loopDurationUs] before they repeat. */
@Serializable
data class AnimationInfo(val frameCount: Int, val loopDurationUs: Long)

@Serializable
enum class MediaKind {
    @SerialName("video") VIDEO,
    @SerialName("image") IMAGE,
    @SerialName("audio") AUDIO,
}

/** Where a [MediaRef] came from. */
@Serializable
sealed interface MediaOrigin {
    /** A content URI from the Android photo picker or MediaStore. */
    @Serializable
    @SerialName("gallery_uri")
    data class GalleryUri(val uri: String) : MediaOrigin

    /** A `PHAsset.localIdentifier` from the iOS photo library. */
    @Serializable
    @SerialName("photo_asset")
    data class PhotoAsset(val localIdentifier: String) : MediaOrigin

    /** A meme sound or sticker from the catalog, by its catalog id. Bundled starter-pack sounds use the same ids. */
    @Serializable
    @SerialName("catalog_item")
    data class CatalogItem(val itemId: String) : MediaOrigin

    /**
     * A sound from My sounds (P3-07): imported from a file or taken from a video, then copied into the project's own folder.
     * [name] is the name it had when it was added, so the clip keeps its label after the sound is renamed or deleted from
     * My sounds. Nothing here identifies the sound in My sounds: the project owns its copy.
     */
    @Serializable
    @SerialName("my_sound")
    data class MySound(val name: String) : MediaOrigin

    /**
     * A voiceover take recorded with the phone's microphone (P3-08), written straight into the project's own media folder
     * (project schema 12), or a caption a voice of the phone read aloud (L-57). The timeline labels such a clip "Voiceover".
     */
    @Serializable
    @SerialName("recording")
    data object Recording : MediaOrigin
}
