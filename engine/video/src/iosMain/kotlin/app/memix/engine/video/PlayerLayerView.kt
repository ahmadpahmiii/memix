package app.memix.engine.video

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFoundation.AVLayerVideoGravityResizeAspect
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerLayer
import platform.CoreGraphics.CGRectMake
import platform.QuartzCore.CATransaction
import platform.UIKit.UIColor
import platform.UIKit.UIView

/**
 * A player's picture hosted in Compose: an `AVPlayerLayer` on [player] inside a [UIKitView], so the video is drawn by the system, outside Compose, and the
 * screen's covers and messages that must hide it are drawn over it like they are over Android's surfaces. The layer is detached from the player when the
 * view leaves the composition, so a closed player is never held by a layer that is still alive. The one picture the preview, the result and the template
 * preview share.
 */
@Composable
internal fun AvPlayerSurface(player: AVPlayer, modifier: Modifier) {
    UIKitView(
        factory = { PlayerLayerView() },
        modifier = modifier,
        update = { view -> view.show(player) },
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
