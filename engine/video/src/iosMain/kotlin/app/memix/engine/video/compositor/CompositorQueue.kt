package app.memix.engine.video.compositor

import platform.posix.QOS_CLASS_USER_INITIATED
import platform.darwin.dispatch_async
import platform.darwin.dispatch_queue_attr_make_with_qos_class
import platform.darwin.dispatch_queue_create

/**
 * The one serial queue every frame of every composition is drawn on. AVFoundation calls the compositor from its own threads and expects it to return quickly, so
 * the work goes here, off the main thread, in order; the caches of [FrameRenderer] are only touched here, which is why they need no lock.
 *
 * [cancelAll] is what `cancelAllPendingVideoCompositionRequests` does: requests queued before it are finished as cancelled when their turn comes.
 */
internal object CompositorQueue {
    private val queue = dispatch_queue_create("app.memix.compositor", dispatch_queue_attr_make_with_qos_class(null, QOS_CLASS_USER_INITIATED, 0))

    // Raised by a cancel; a request remembers the value it was queued under. Only the cancel writes, one call at a time.
    @kotlin.concurrent.Volatile
    private var generation = 0

    fun currentGeneration(): Int = generation

    fun cancelAll() {
        generation += 1
    }

    fun isCancelled(queuedUnder: Int): Boolean = queuedUnder != generation

    fun run(work: () -> Unit) {
        dispatch_async(queue, work)
    }
}
