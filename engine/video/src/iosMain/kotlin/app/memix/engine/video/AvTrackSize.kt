package app.memix.engine.video

import kotlin.math.abs
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.AVFoundation.AVAssetTrack
import platform.AVFoundation.naturalSize
import platform.AVFoundation.preferredTransform

/** A picture's size in points or pixels. */
internal class ShownSize(val width: Double, val height: Double)

/** The video track's picture as shown: its coded size with the file's own turn (the preferred transform) applied, so a phone video held upright is tall. */
@OptIn(ExperimentalForeignApi::class)
internal fun AVAssetTrack.shownSize(): ShownSize {
    val natural = naturalSize.useContents { ShownSize(width, height) }
    val turnedSideways = preferredTransform.useContents { abs(b) > abs(a) }
    return if (turnedSideways) ShownSize(natural.height, natural.width) else natural
}
