package app.memix.engine.photo

import app.memix.core.model.project.FrameTimeline
import app.memix.core.model.project.PixelSize
import app.memix.core.ui.scene.AnimatedPicture
import app.memix.core.ui.scene.SceneBitmap
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.DoubleVar
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.value
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import platform.CoreFoundation.CFDictionaryGetValue
import platform.CoreFoundation.CFNumberGetValue
import platform.CoreFoundation.kCFNumberDoubleType
import platform.CoreGraphics.CGImageRelease
import platform.Foundation.NSURL
import platform.ImageIO.kCGImagePropertyGIFDelayTime
import platform.ImageIO.kCGImagePropertyGIFDictionary
import platform.ImageIO.kCGImagePropertyGIFUnclampedDelayTime
import platform.ImageIO.kCGImagePropertyWebPDelayTime
import platform.ImageIO.kCGImagePropertyWebPDictionary
import platform.ImageIO.kCGImagePropertyWebPUnclampedDelayTime

/**
 * An animated sticker (GIF or animated WebP) for the photo editor's canvas, the GIF export and the Exported loop: ImageIO decodes a frame when it is asked for, scaled
 * down and upright, each copied into a bitmap of its own (the screen may still be drawing the last one). The timeline comes from the file's own delays, in the same
 * [FrameTimeline] the video editor plays by. One decode at a time; [close] while one runs lets it finish and closes the file after it.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class IosAnimatedPicture private constructor(
    private val source: ImageIoSource,
    override val timeline: FrameTimeline,
    override val sourceSize: PixelSize,
    private val workDispatcher: CoroutineDispatcher,
) : AnimatedPicture {
    private val decoding = Mutex()
    private var closeRequested = false
    private var closed = false

    override suspend fun frame(index: Int, maxLongSidePx: Int): SceneBitmap? = withContext(workDispatcher) {
        decoding.withLock {
            try {
                if (closeRequested) return@withLock null
                var result: SceneBitmap? = null
                autoreleasepool {
                    val image = source.decode(index.coerceIn(0, timeline.frameCount - 1), maxLongSidePx) ?: return@autoreleasepool
                    try {
                        result = image.toImageBitmap()?.let { SceneBitmap(it, sourceSize) }
                    } finally {
                        CGImageRelease(image)
                    }
                }
                result
            } finally {
                // A close that came during the decode is finished here, inside the lock, so the file is never closed under a decode.
                if (closeRequested) closeSourceLocked()
            }
        }
    }

    override fun close() {
        closeRequested = true
        // Busy: the decode in flight closes the file itself when it is done.
        if (!decoding.tryLock()) return
        try {
            closeSourceLocked()
        } finally {
            decoding.unlock()
        }
    }

    private fun closeSourceLocked() {
        if (closed) return
        closed = true
        source.close()
    }

    companion object {
        /** The animation in the file at [url], or null when it is a still, can't be read, or has no frames to play. */
        fun open(url: NSURL, workDispatcher: CoroutineDispatcher): IosAnimatedPicture? {
            val source = ImageIoSource.open(url) ?: return null
            val count = source.frameCount
            val size = source.shownSize()
            if (count <= 1 || size == null) {
                source.close()
                return null
            }
            return IosAnimatedPicture(source, FrameTimeline(delaysOf(source, count)), size, workDispatcher)
        }

        // The file's own delays, in µs, as the GIF or WebP dictionary of each frame gives them (the unclamped value when there is one).
        private fun delaysOf(source: ImageIoSource, count: Int): List<Long> = List(count) { index ->
            val seconds = source.withProperties(index) { delaySeconds(it) }
            ((seconds ?: DEFAULT_DELAY_SECONDS) * MICROS_PER_SECOND).toLong()
        }

        private fun delaySeconds(properties: CPointer<cnames.structs.__CFDictionary>): Double? {
            val gif = CFDictionaryGetValue(properties, kCGImagePropertyGIFDictionary)
            if (gif != null) return numberIn(gif.reinterpret(), kCGImagePropertyGIFUnclampedDelayTime) ?: numberIn(gif.reinterpret(), kCGImagePropertyGIFDelayTime)
            val webp = CFDictionaryGetValue(properties, kCGImagePropertyWebPDictionary) ?: return null
            return numberIn(webp.reinterpret(), kCGImagePropertyWebPUnclampedDelayTime) ?: numberIn(webp.reinterpret(), kCGImagePropertyWebPDelayTime)
        }

        private fun numberIn(dictionary: CPointer<cnames.structs.__CFDictionary>, key: CPointer<cnames.structs.__CFString>?): Double? = memScoped {
            val value = CFDictionaryGetValue(dictionary, key) ?: return@memScoped null
            val out = alloc<DoubleVar>()
            if (CFNumberGetValue(value.reinterpret(), kCFNumberDoubleType, out.ptr)) out.value else null
        }

        private const val DEFAULT_DELAY_SECONDS = 0.1
        private const val MICROS_PER_SECOND = 1_000_000.0
    }
}
