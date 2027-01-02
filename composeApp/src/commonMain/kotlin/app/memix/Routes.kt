package app.memix

import app.memix.core.domain.sound.StartingSound
import kotlinx.serialization.Serializable

// Route fields are primitives or String, an enum goes as its name: navigation can't pass an enum off Android, and R8 renames
// it, so the app closed at launch (BUG-014).

/** The tabs, the bottom nav and the sheets over them; the app's start destination. */
@Serializable data object MainRoute

// Tabs, inside MainRoute's own navigation.
@Serializable data object HomeRoute
@Serializable data object TemplatesRoute
@Serializable data object SoundsRoute
@Serializable data object DraftsRoute
// Full screens over MainRoute.
/**
 * A saved video draft; P1-02 opens it right after its first import. [madeFromPhoto]: the draft was just made by Make it a video
 * meme (P2-10), so the Meme sounds sheet opens once the editor has arrived. [startingSound]: the draft was just made by the Sounds
 * tab's Use (P3-15); once the editor has arrived, the sound bonks (or a toast says it did not come along). [asChat]: made by Create → Chat story
 * (L-39), so the sheet for the messages opens.
 * [startingSound] is a `StartingSound` name.
 */
@Serializable data class VideoEditorRoute(val projectId: String, val madeFromPhoto: Boolean = false, val startingSound: String = StartingSound.NONE.name, val fromTemplate: Boolean = false, val asChat: Boolean = false)
/**
 * A photo draft (P2-01). [blank] opens a blank canvas that only exists in memory: it is saved at its first committed step
 * that leaves a layer, and [projectId] is the id it is saved under.
 */
@Serializable data class PhotoEditorRoute(val projectId: String, val blank: Boolean = false, val fromTemplate: Boolean = false)
@Serializable data object CatalogRoute
/** The Exporting screen and, when the file is saved, the Exported screen (P1-12); pushed over the video editor. */
@Serializable data object ExportRoute
/** The thumbnail of the video on the Exported screen under it (L-42). */
@Serializable data object ThumbnailRoute
/** The Exported screen after a photo is saved to the gallery (P2-08); pushed over the photo editor. */
@Serializable data object PhotoExportedRoute
/**
 * The WhatsApp sticker packs flow (P2-09): the packs list, the builder and the result, pushed over the photo editor. [hasImage]: the
 * canvas has a photo, which decides the action of the "you need 3 stickers" state.
 */
@Serializable data class StickerPacksRoute(val hasImage: Boolean)
/** The Template screen (P4-05a): the preview and facts of one catalog template, pushed over the tabs. [templateId] is the catalog id. */
@Serializable data class TemplateRoute(val templateId: String)
/** The picture search inside Memix (L-35), pushed over the tabs. [words]: what to search for, never empty (a route can't carry an empty text). */
@Serializable data class BrowseRoute(val words: String)
/** The camera inside Memix (L-64), over the video editor ([forEditor]: the clip lands in it) or over the tabs (the clip starts a new video meme). */
@Serializable data class CameraRoute(val forEditor: Boolean)
/** Share as a template (L-27) for one saved meme, pushed over the tabs or an Exported screen. */
@Serializable data class ShareTemplateRoute(val projectId: String)
/** What people posted to the meme hub: a tab in the place of Drafts while the hub is open (L-74). */
@Serializable data object HubRoute
/** One meme of the hub with its versions (L-73). */
@Serializable data class HubPostRoute(val postId: String)
/** Post to Memix (L-73) for one saved photo meme, pushed over the tabs or the photo Exported screen. */
@Serializable data class PostToHubRoute(val projectId: String)
/** What this phone posted to the hub (L-73). */
@Serializable data object MyHubRoute
/** The signed-in Google account (L-76), pushed from the About sheet while there is one. */
@Serializable data object AccountRoute

/** The username and photo others see in the hub (L-77). */
@Serializable data object ProfileRoute

/** Credits and licenses (P5-07): the index of five sections, pushed from the About sheet. */
@Serializable data object CreditsRoute
/** One catalog credits list; [section] is a `CreditSection` name. */
@Serializable data class CreditsListRoute(val section: String)
/** The Fonts or Open-source software list; [kind] is a `NoticeKind` name. */
@Serializable data class NoticesRoute(val kind: String)
/** The license text of one font or library, [id] as listed. */
@Serializable data class LicenseTextRoute(val kind: String, val id: String)
