package app.memix.engine.video.compositor

import app.memix.core.domain.Logger
import app.memix.core.domain.image.Lut
import app.memix.core.domain.image.importedLookPath
import app.memix.core.domain.media.MediaFiles
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import memix.core.ui.generated.resources.Res

/**
 * The filters' colour tables (P4-07), the same `files/filters/<id>.lut` resources the photo editor and Android's `LutTables` read (an imported look: its app file), parsed by the same [Lut], so a
 * filter id gives the same colours on every engine and nothing is duplicated.
 *
 * Reading a resource suspends, and a frame is drawn on a queue that can't wait, so the tables are loaded ahead ([load], from the build of a composition and when
 * the filter strip picks a new filter) and a frame only looks one up ([tableOf]). A filter not loaded yet is drawn as no filter, and says so once.
 */
internal class LutLibrary(private val files: MediaFiles, private val logger: Logger?) {
    // Replaced whole when a table arrives, so the render queue reads a map that never changes under it.
    @kotlin.concurrent.Volatile
    private var tables: Map<String, Lut> = emptyMap()

    private val loading = Mutex()

    /** Whether filter [filterId]'s table is loaded, so a frame can draw it at once. */
    fun isLoaded(filterId: String): Boolean = filterId in tables

    /** The table of filter [filterId], or null when it isn't loaded (or this build has no such filter: a newer build's draft). */
    fun tableOf(filterId: String): Lut? = tables[filterId]

    /** Reads the tables of [filterIds] that aren't loaded; a filter this build doesn't have is logged and left out. Off the main thread. */
    suspend fun load(filterIds: Collection<String>) {
        for (id in filterIds) {
            if (id in tables) continue
            try {
                val lut = Lut(importedLookPath(id)?.let { files.read(it) } ?: Res.readBytes("files/filters/$id.lut"))
                // Two loads at once must not each copy the old map and drop the other's table.
                loading.withLock { tables = tables + (id to lut) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger?.error(TAG, "No LUT for filter '$id'", e)
            }
        }
    }

    private companion object {
        const val TAG = "IosLutLibrary"
    }
}
