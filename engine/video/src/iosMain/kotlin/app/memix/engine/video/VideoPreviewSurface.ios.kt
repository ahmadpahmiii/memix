package app.memix.engine.video

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import app.memix.core.domain.video.PreviewSession
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFoundation.AVLayerVideoGravityResizeAspect
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerLayer
import platform.CoreGraphics.CGRectMake
import platform.QuartzCore.CATransaction
import platform.UIKit.UIColor
import platform.UIKit.UIView

/**
 * The preview picture: an `AVPlayerLayer` on the session's `AVPlayer`, hosted through [UIKitView] (the video is drawn by the system, outside Compose, so
 * the editor's covers and messages that must hide it are drawn over it like they are over Android's SurfaceView). The layer is detached from the player
 * when the view leaves the composition, so a closed session is never held by a layer that is still alive.
 */
@Composable
actual fun VideoPreviewSurface(session: PreviewSession, modifier: Modifier) {
    // Every session this engine hands out is an IosPreviewSession.
    val iosSession = session as? IosPreviewSession ?: return
    UIKitView(
        factory = { PlayerLayerView() },
        modifier = modifier,
        update = { view -> view.show(iosSession.player) },
        onRelease = { view -> view.show(null) },
    )
}

/** A black view whose one sublayer, the player layer, is kept the size of the view. */
@OptIn(ExperimentalForeignApi::class)
private class PlayerLayerView : UIView(CGRectMake(0.0, 0.0, 0.0, 0.0)) {
    private val playerLayer = AVPlayerLayer()

    init {
        backgroundColor = UIColor.blackColor
        playerLayer.videoGravity = AVLayerVideoGravityResizeAspect
        layer.addSublayer(playerLayer)
    }

    fun show(player: AVPlayer?) {
        playerLayer.player = player
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        // The layer follows the view at once; the implicit animation would make it lag behind a resize.
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        playerLayer.frame = bounds
        CATransaction.commit()
    }
}
