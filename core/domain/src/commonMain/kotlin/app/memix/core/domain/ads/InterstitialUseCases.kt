package app.memix.core.domain.ads

import app.memix.core.domain.photo.ExportPhotoUseCase
import app.memix.core.domain.photo.PhotoExportState
import app.memix.core.domain.video.ExportJobState
import app.memix.core.domain.video.ExportPreferences
import app.memix.core.domain.video.ExportVideoUseCase

/**
 * The result screens' one place between Exporting and Exported: true when an interstitial was shown and has been closed.
 *
 * [afterRewardedExport]: the export just finished used a rewarded ad's reward (P5-02). The person has just watched an ad for it, so no
 * interstitial follows (a choice for the owner, docs/pm/STATUS.md). Nothing is marked as shown, so the export still counts and the
 * interstitial that was due comes after the next export instead; the cap's numbers are unchanged.
 */
class ShowInterstitialAfterExportUseCase(private val interstitial: ExportInterstitial) {
    suspend operator fun invoke(afterRewardedExport: Boolean = false): Boolean = !afterRewardedExport && interstitial.showAfterExport()
}

/**
 * Called where no editor is open (the tabs, a result screen): readies the ad when the next export would show one. Does nothing
 * while a video or photo export runs (the tabs can come back on screen over a running export), so a load never competes with it.
 */
class PrepareInterstitialUseCase(
    private val interstitial: ExportInterstitial,
    private val videoExport: ExportVideoUseCase,
    private val photoExport: ExportPhotoUseCase,
) {
    suspend operator fun invoke() {
        if (videoExport.state.value is ExportJobState.Running || photoExport.state.value is PhotoExportState.Running) return
        interstitial.prepareForNextExport()
    }
}

/** Debug and benchmark builds: forgets the finished-export count and the shown ads, so the 10-export hand check starts clean. */
class ResetAdCountersUseCase(private val exports: ExportPreferences, private val history: InterstitialHistory) {
    suspend operator fun invoke() {
        exports.resetFinishedExportCount()
        history.clear()
    }
}
