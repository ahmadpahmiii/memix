package app.memix.feature.export

import androidx.compose.runtime.Immutable
import app.memix.core.domain.share.ListShareOptionsUseCase
import app.memix.core.domain.share.ShareTarget
import app.memix.core.domain.share.ShareOpenResult
import app.memix.core.domain.share.ShareToTargetUseCase
import app.memix.core.domain.share.SharedFile
import app.memix.core.domain.share.ShowQualityTipUseCase
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The share row of an Exported screen (spec P5-05): the [tiles] to draw, in order (empty until the first check answers), and the [notice] to show. */
@Immutable
data class ShareRowUi(
    val tiles: List<ShareTileUi> = emptyList(),
    val notice: ShareNotice? = null,
    /** The app whose own high-quality switch is explained before it opens (L-18); null keeps the sheet closed. */
    val qualityTip: ShareTarget? = null,
)

/** One tile: the [target] and its app's own launcher icon as PNG bytes (null: draw the fallback glyph). Compared by identity, so a new check redraws it. */
@Immutable
class ShareTileUi(val target: ShareTarget, val iconPng: ByteArray?)

/** What the toast over the screen says. */
sealed interface ShareNotice {
    /** [target]'s app couldn't be opened: "Couldn't open TikTok. Try More instead." */
    data class AppFailed(val target: ShareTarget) : ShareNotice

    /** No gallery app opened the file: says where the file is. */
    data object GalleryFailed : ShareNotice

    /** The Photos tile (iOS) could not open the Photos app; the file is saved there already. */
    data object PhotosFailed : ShareNotice

    /** The Photos tile (iOS) could not save the file to Photos: access refused, or the save failed. */
    data object PhotosSaveFailed : ShareNotice
}

/**
 * The share row's logic for both Exported screens (video and photo), so each ViewModel only says which file it has. [refresh] asks the
 * phone which targets answer (the screen asks every time it resumes, so an app installed meanwhile appears); [open] launches a tile
 * and reports a failure as a toast. [update] writes the row into the owner's state.
 */
internal class ShareRowController(
    private val scope: CoroutineScope,
    private val listOptions: ListShareOptionsUseCase,
    private val shareToTarget: ShareToTargetUseCase,
    private val showQualityTip: ShowQualityTipUseCase,
    private val update: ((ShareRowUi) -> ShareRowUi) -> Unit,
) {
    private var refreshJob: Job? = null
    private var noticeJob: Job? = null
    private var explained: ShareTarget? = null
    private var lastTap = TimeSource.Monotonic.markNow() - TAP_LOCKOUT

    /**
     * True while the picture is only inside Memix (iOS, Photos refused or the save failed): the row then offers More alone, because the other tiles open Photos or another
     * app for a file that isn't in Photos (spec P7-09-photo-exported-ios.md → Share row in each state).
     */
    var moreOnly = false

    // Apps that failed to open since the screen last resumed: a check in between must not bring their tile back.
    private val failedTargets = mutableSetOf<ShareTarget>()

    /** Asks the phone again. [afterResume] is the screen coming back to the front: apps that failed before get another chance. */
    fun refresh(file: SharedFile, afterResume: Boolean = false) {
        if (afterResume) failedTargets.clear()
        refreshJob?.cancel()
        refreshJob = scope.launch {
            val options = listOptions(file, ICON_PX).filterNot { it.target in failedTargets }.filter { !moreOnly || it.target == ShareTarget.MORE }
            update { it.copy(tiles = options.map { option -> ShareTileUi(option.target, option.iconPng) }) }
        }
    }

    /** A tap on a tile, or on the tip's button. Taps on a tile within [TAP_LOCKOUT] of the last one are ignored, so one tap can't open the target twice. */
    fun open(target: ShareTarget, file: SharedFile, chooserTitle: String) {
        if (explained != target && lastTap.elapsedNow() < TAP_LOCKOUT) return
        lastTap = TimeSource.Monotonic.markNow()
        scope.launch {
            if (showQualityTip(target, file)) {
                explained = target
                return@launch update { it.copy(qualityTip = target) }
            }
            closeQualityTip()
            when (shareToTarget(target, file, chooserTitle)) {
                ShareOpenResult.OPENED -> Unit
                ShareOpenResult.FAILED -> showFailure(target)
                // The tile goes at once when access was refused (the row asks the phone again), and the toast says what to do.
                ShareOpenResult.SAVE_FAILED -> {
                    refresh(file)
                    showNotice(ShareNotice.PhotosSaveFailed)
                }
            }
        }
    }

    /** The tip was closed without opening the app. */
    fun closeQualityTip() {
        explained = null
        update { it.copy(qualityTip = null) }
    }

    // An app that won't open leaves the row until the next check passes; Gallery stays (its toast says where the file is). More has no
    // second way to try, and the system chooser failing to open is not something a toast can fix.
    private fun showFailure(target: ShareTarget) {
        when {
            target.isApp -> {
                failedTargets += target
                update { row -> row.copy(tiles = row.tiles.filterNot { it.target == target }) }
                showNotice(ShareNotice.AppFailed(target))
            }
            target == ShareTarget.GALLERY -> showNotice(ShareNotice.GalleryFailed)
            target == ShareTarget.PHOTOS -> showNotice(ShareNotice.PhotosFailed)
            else -> Unit
        }
    }

    private fun showNotice(notice: ShareNotice) {
        update { it.copy(notice = notice) }
        noticeJob?.cancel()
        noticeJob = scope.launch {
            delay(NOTICE_DURATION)
            update { it.copy(notice = null) }
        }
    }

    private companion object {
        /** Icons are asked at 128 px: `app-icon-size` (32 dp) on a 4x screen, scaled down on lighter ones. */
        const val ICON_PX = 128
        val TAP_LOCKOUT = 1.seconds
        val NOTICE_DURATION = 4.seconds
    }
}
