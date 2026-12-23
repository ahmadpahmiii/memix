package app.memix.engine.video

import app.memix.core.domain.cutout.CutOutCacheLayout
import app.memix.core.domain.cutout.CutOutMask
import app.memix.core.domain.cutout.CutOutMaskCodec
import app.memix.core.model.project.Retime
import app.memix.core.model.project.VideoCutOut
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * Where the preview and the export read the cut of a removed background from (P4-13): the app cache folder `:engine:segmentation` writes, laid out by
 * [CutOutCacheLayout] in `:core:domain`, which both modules read so they never depend on each other.
 */
internal class CutOutMaskSource(private val cacheRoot: File, val guided: Boolean = false) {
    // The preview's live settings per clip (P4-13b): a slider moves the cut without a rebuild, as LiveChromaKey does for a key. The GL thread reads, the main thread writes.
    private val live = ConcurrentHashMap<String, VideoCutOut>()

    /** The settings the effect of clip [itemId] draws with: the live ones while a slider moves, else the plan's [fixed] ones. */
    fun settingsOf(itemId: String, fixed: VideoCutOut): VideoCutOut = live[itemId] ?: fixed

    /** Sets (or, with null, clears) the live settings of clip [itemId]. */
    fun preview(itemId: String, settings: VideoCutOut?) {
        if (settings == null) live.remove(itemId) else live[itemId] = settings
    }

    /** A reader for the original file at [sourcePath] (relative to the files directory), cut with [modelVersion]. One per effect: it holds a few decoded frames. */
    fun readerFor(sourcePath: String, modelVersion: Int): CutOutMaskReader = CutOutMaskReader(File(cacheRoot, CutOutCacheLayout.folderName(sourcePath, modelVersion)))
}

/**
 * The decoded masks of one source file, the last few kept (playback asks for the same frame several times and then the next). GL thread only. A frame that
 * isn't in the cache yet, or is cut short, answers null, which the effect draws as the original picture.
 */
internal class CutOutMaskReader(private val folder: File) {
    private val recent = object : LinkedHashMap<Int, CutOutMask>(RECENT_FRAMES + 1, LOAD_FACTOR, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, CutOutMask>): Boolean = size > RECENT_FRAMES
    }

    /** The mask of frame [index] ([app.memix.core.model.project.CutOutVideoCatalog.indexAt]), or null when it hasn't been cut. */
    fun maskAt(index: Int): CutOutMask? {
        recent[index]?.let { return it }
        val file = File(folder, CutOutCacheLayout.frameFileName(index))
        val mask = try {
            if (file.isFile) CutOutMaskCodec.decode(file.readBytes()) else null
        } catch (e: IOException) {
            // A frame the cache lost mid-read is a frame not cut yet: the original shows and the editor's cache check redoes it.
            null
        }
        if (mask != null) recent[index] = mask
        return mask
    }

    private companion object {
        // The steadiest setting reads nine frames around the one drawn, and playback moves on by one.
        const val RECENT_FRAMES = 12
        const val LOAD_FACTOR = 0.75f
    }
}

/** The effect that draws [cutOut] for a clip starting [startUs] into its sequence, or null when no cache is wired in (an engine built without one). */
internal fun cutOutEffectOf(cutOut: ClipCutOut, retime: Retime, startUs: Long, source: CutOutMaskSource?): CutOutEffect? =
    source?.let { CutOutEffect(cutOut, retime, startUs, it.readerFor(cutOut.sourcePath, cutOut.settings.modelVersion), it) }
