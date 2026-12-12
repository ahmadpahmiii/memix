package app.memix.core.model.template

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** The fixed rules of the template files kept on the phone (spec P4-05 → Offline; TECHNICAL_DESIGN → Template catalog → Assets). */
object TemplateAssetCatalog {
    /** The downloaded template files are trimmed, least recently used first, until they total no more than this. */
    const val CACHE_LIMIT_BYTES: Long = 500L * 1024 * 1024

    /** A download that receives no bytes for this long fails as a network failure, so the screen offers Try again (L-10). */
    val STALL_TIME: Duration = 20.seconds
}
