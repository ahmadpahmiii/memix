package app.memix.engine.video.compositor

import platform.Foundation.NSLock
import platform.darwin.dispatch_async
import platform.darwin.dispatch_queue_attr_make_with_qos_class
import platform.darwin.dispatch_queue_create
import platform.posix.QOS_CLASS_USER_INITIATED

/**
 * The one serial queue every frame of every composition is drawn on. AVFoundation calls the compositor from its own threads and expects it to return quickly, so
 * the work goes here, off the main thread, in order; the caches of [FrameRenderer] are only touched here, which is why they need no lock.
 *
 * `cancelAllPendingVideoCompositionRequests` is per compositor instance (a preview swapping its item, or a preview and an export, each have one): a request is
 * stamped with a sequence number when it is queued and is cancelled when its instance has cancelled since ([cancelAll], [isCancelled]). The sequence and the table of
 * cancels are behind a lock because AVFoundation's threads and the render queue both read them; the lock is held for a map access, never for drawing.
 */
internal object CompositorQueue {
    private val queue = dispatch_queue_create("app.memix.compositor", dispatch_queue_attr_make_with_qos_class(null, QOS_CLASS_USER_INITIATED, 0))
    private val lock = NSLock()

    // The newest cancel of each compositor instance (its address), as a sequence number. Bounded: an instance missing from it has never cancelled, and losing an
    // old entry only lets an old request be drawn instead of cancelled, which AVFoundation allows.
    private val cancelledAt = HashMap<Long, Long>()
    private var sequence = 0L

    /** A stamp for a request being queued now. */
    fun stamp(): Long = locked { ++sequence }

    /** Everything [owner] has queued up to now is cancelled. */
    fun cancelAll(owner: Long) = locked {
        cancelledAt[owner] = ++sequence
        while (cancelledAt.size > MAX_OWNERS) {
            val oldest = cancelledAt.entries.minByOrNull { it.value } ?: break
            cancelledAt.remove(oldest.key)
        }
    }

    fun isCancelled(owner: Long, stamp: Long): Boolean = locked { (cancelledAt[owner] ?: 0L) > stamp }

    fun run(work: () -> Unit) {
        dispatch_async(queue, work)
    }

    private inline fun <T> locked(block: () -> T): T {
        lock.lock()
        try {
            return block()
        } finally {
            lock.unlock()
        }
    }

    private const val MAX_OWNERS = 32
}
