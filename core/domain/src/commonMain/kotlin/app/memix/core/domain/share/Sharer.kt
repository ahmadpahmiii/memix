package app.memix.core.domain.share

import app.memix.core.domain.Analytics
import app.memix.core.domain.AnalyticsEvent

/** What the phone can do with the saved file (Android: `ACTION_SEND` and `ACTION_VIEW`; iOS: Photos, the system share sheet and, if its test passes, WhatsApp). Sharing only hands the file to another app on the phone; Memix uploads nothing. */
interface Sharer {
    /**
     * The app targets (never Gallery or More) installed on the phone that accept [mimeType], each with its launcher icon as a PNG of
     * about [iconSizePx] pixels (null when it can't be read). Runs off the main thread; icons are cached for the process.
     */
    suspend fun installedTargets(mimeType: String, iconSizePx: Int): List<ShareOption>

    /**
     * Opens [target] with [file] attached; [MORE][ShareTarget.MORE] opens the system share sheet titled [chooserTitle]. False when
     * nothing could open it (the app was removed since the check, a security block, no viewer for Gallery). The target app takes over.
     */
    suspend fun open(target: ShareTarget, file: SharedFile, chooserTitle: String): Boolean

    /** Like [open], but says when the failure was Memix not being able to save the file to the gallery (iOS, Photos refused or the save failed). Android never says it. */
    suspend fun openWithResult(target: ShareTarget, file: SharedFile, chooserTitle: String): ShareOpenResult =
        if (open(target, file, chooserTitle)) ShareOpenResult.OPENED else ShareOpenResult.FAILED

    /**
     * The tile for the phone's own gallery: [ShareTarget.GALLERY] (Android), [ShareTarget.PHOTOS] (iOS), or null when Memix may not save there
     * (iOS, Photos refused), so the row offers More only.
     */
    suspend fun galleryTile(): ShareTarget? = ShareTarget.GALLERY

    /**
     * Asks for the permission that saving to the gallery needs, when it is still undecided (iOS: Photos add-only, the system dialog); true when saving is allowed.
     * Android's export writes into the gallery itself and needs none.
     */
    suspend fun requestGalleryAccess(): Boolean = true

    /** Puts [file] in the phone's gallery when the export did not (iOS: Photos). True when it is there; a file is never saved twice. Android: always true. */
    suspend fun saveToGallery(file: SharedFile): Boolean = true
}

/** How a tap on a tile ended. */
enum class ShareOpenResult {
    OPENED,

    /** The target (an app, the gallery or the share sheet) would not open. */
    FAILED,

    /** The file could not be saved to the phone's gallery first: access refused, or the save itself failed. */
    SAVE_FAILED,
}

/** The tiles of the Exported screens' share row for [file], in the fixed order (spec P5-05). Asked again each time the screen resumes. */
class ListShareOptionsUseCase(private val sharer: Sharer) {
    suspend operator fun invoke(file: SharedFile, iconSizePx: Int): List<ShareOption> =
        shareRowOf(file, sharer.installedTargets(file.mimeType, iconSizePx), sharer.galleryTile())
}

/** Remembers which apps' high-quality switch the user has been told about (L-18). Main-safe. */
interface QualityTipPreferences {
    suspend fun tipShown(target: ShareTarget): Boolean

    suspend fun markTipShown(target: ShareTarget)
}

/**
 * Whether to say, before [ShareTarget] opens, where that app's own high-quality upload switch is: Instagram for video and pictures, TikTok for
 * video, each once ever. Asking counts as telling.
 */
class ShowQualityTipUseCase(private val preferences: QualityTipPreferences) {
    suspend operator fun invoke(target: ShareTarget, file: SharedFile): Boolean {
        val hasSwitch = target == ShareTarget.INSTAGRAM || (target == ShareTarget.TIKTOK && !file.isPicture)
        if (!hasSwitch || preferences.tipShown(target)) return false
        preferences.markTipShown(target)
        return true
    }
}

/** A tap on a tile: opens the target and, only when it opened, counts `share_target` with the target's value. */
class ShareToTargetUseCase(private val sharer: Sharer, private val analytics: Analytics) {
    suspend operator fun invoke(target: ShareTarget, file: SharedFile, chooserTitle: String): ShareOpenResult {
        val result = sharer.openWithResult(target, file, chooserTitle)
        if (result == ShareOpenResult.OPENED) analytics.log(AnalyticsEvent.ShareTarget(target.analyticsValue))
        return result
    }
}

/** Saves an export to the phone's gallery again, for the Exported screen when the user comes back from Settings with access on (iOS, spec P7 adaptations, 2.1). */
class SaveToGalleryUseCase(private val sharer: Sharer) {
    suspend operator fun invoke(file: SharedFile): Boolean = sharer.saveToGallery(file)

    /** True when the phone refuses Memix the gallery (iOS, Photos access off): a save that failed then needs Settings, not another try. Never asks the user. Android: false. */
    suspend fun isAccessRefused(): Boolean = sharer.galleryTile() == null
}
