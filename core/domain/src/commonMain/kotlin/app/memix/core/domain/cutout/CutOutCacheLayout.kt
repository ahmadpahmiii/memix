package app.memix.core.domain.cutout

import app.memix.core.model.project.CutOutVideoCatalog

/**
 * Where the cut of a source video lives in the app's cache folder (P4-13; spec → D3): one folder per source file and model version, one small file per
 * source frame, so the writer (`:engine:segmentation`) and the preview and export readers (`:engine:video`) agree without depending on each other. Nothing
 * here is saved in the project: the folder name comes from the file's own path, which never changes in place (a copied draft has its own copy and its own cut).
 */
object CutOutCacheLayout {
    /** The cache's root folder name under the app's cache directory. */
    const val ROOT_NAME = "cutout"

    /** Folder of [sourcePath] (relative to the files directory) cut with model [modelVersion]: a hash of the path, stable across runs. */
    fun folderName(sourcePath: String, modelVersion: Int = CutOutVideoCatalog.MODEL_VERSION): String = "${hashOf(sourcePath)}-m$modelVersion"

    /** File name of mask frame [index] ([CutOutVideoCatalog.indexAt]). */
    fun frameFileName(index: Int): String = "$index.m"

    /** The first and last mask frame (inclusive) that cover source times [fromUs] up to, not including, [toUs]. */
    fun frameRange(fromUs: Long, toUs: Long): IntRange {
        val first = CutOutVideoCatalog.indexAt(fromUs)
        val last = CutOutVideoCatalog.indexAt((toUs - 1).coerceAtLeast(fromUs))
        return first..last
    }

    // 64-bit FNV-1a over the path's characters: no platform digest, and collisions between two paths of one app are not a concern at 64 bits.
    private fun hashOf(text: String): String {
        var hash = FNV_OFFSET
        for (char in text) {
            hash = (hash xor char.code.toLong()) * FNV_PRIME
        }
        return hash.toULong().toString(HEX)
    }

    private const val FNV_OFFSET = -3750763034362895579L
    private const val FNV_PRIME = 1099511628211L
    private const val HEX = 16
}
