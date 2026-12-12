package app.memix.core.data.template

import app.memix.core.model.template.TemplateAssetCatalog
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * The numbers behind the template file rules. The app uses the defaults; builds with hand checks bind a smaller cache limit (so a trim can be
 * seen with a few templates), and the JVM check shortens the times.
 */
class TemplateAssetRules(
    /** The downloaded files are trimmed, least recently used first, to this total. */
    val cacheLimitBytes: Long = TemplateAssetCatalog.CACHE_LIMIT_BYTES,
    /** No bytes for this long fails the try as a network failure. */
    val stallTime: Duration = TemplateAssetCatalog.STALL_TIME,
    /** The wait before each retry of a file; its size is the number of retries (two, then Failed). */
    val retryWaits: List<Duration> = listOf(500.milliseconds, 1_500.milliseconds),
)
