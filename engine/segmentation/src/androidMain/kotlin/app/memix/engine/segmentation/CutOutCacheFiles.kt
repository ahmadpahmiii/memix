package app.memix.engine.segmentation

import app.memix.core.domain.cutout.CutOutCacheLayout
import app.memix.core.domain.cutout.CutOutMask
import app.memix.core.domain.cutout.CutOutMaskCodec
import app.memix.core.domain.segmentation.VideoCutOutCoverage
import app.memix.core.model.project.CutOutVideoCatalog
import java.io.File
import java.io.FileInputStream
import java.io.IOException

/**
 * The cut of one source video on disk (P4-13): the folder [CutOutCacheLayout] names under [root], one file per mask frame. A frame is written whole to a
 * temporary name and renamed, so a cancel or a crash never leaves a half file; a frame that exists is final (the cut is resumable by existence).
 */
internal class CutOutCacheFiles(root: File, sourcePath: String, modelVersion: Int = CutOutVideoCatalog.MODEL_VERSION) : MaskFrameStore {
    private val folder = File(root, CutOutCacheLayout.folderName(sourcePath, modelVersion))

    override fun has(index: Int): Boolean = file(index).isFile

    /** Writes [mask] as frame [index]. Throws [IOException] for a full disk or a folder that can't be made. */
    override fun write(index: Int, mask: CutOutMask, holdsPerson: Boolean) {
        if (!folder.isDirectory && !folder.mkdirs() && !folder.isDirectory) throw IOException("can't create ${folder.name}")
        val target = file(index)
        val temporary = File(folder, "${target.name}$TEMPORARY_SUFFIX")
        temporary.writeBytes(CutOutMaskCodec.encode(mask, holdsPerson))
        if (!temporary.renameTo(target)) throw IOException("can't rename ${temporary.name}")
    }

    /** Frames of [range] that are in the cache. */
    fun coverage(range: IntRange): VideoCutOutCoverage = VideoCutOutCoverage(range.count { has(it) }, range.count())

    /** The share of the cached frames of [range] that hold a person, read from the file headers. */
    fun personShare(range: IntRange): Float {
        var cached = 0
        var persons = 0
        val header = ByteArray(CutOutMaskCodec.HEADER_SIZE)
        for (index in range) {
            val flag = runCatching { FileInputStream(file(index)).use { if (it.read(header) == header.size) CutOutMaskCodec.holdsPerson(header) else null } }.getOrNull() ?: continue
            cached++
            if (flag) persons++
        }
        return if (cached == 0) 0f else persons.toFloat() / cached
    }

    /** Marks the folder as used now, so the size limit cuts the clips nobody opened for longest. */
    fun touch() {
        folder.setLastModified(System.currentTimeMillis())
    }

    private fun file(index: Int) = File(folder, CutOutCacheLayout.frameFileName(index))

    companion object {
        private const val TEMPORARY_SUFFIX = ".tmp"

        /** Cuts [root] back to [maxBytes], oldest folders first, never the ones in [keepFolders]. */
        fun trim(root: File, keepFolders: Set<String>, maxBytes: Long) {
            val folders = root.listFiles { file -> file.isDirectory }?.sortedBy { it.lastModified() } ?: return
            var total = folders.sumOf(::sizeOf)
            for (folder in folders) {
                if (total <= maxBytes) return
                if (folder.name in keepFolders) continue
                total -= sizeOf(folder)
                folder.deleteRecursively()
            }
        }

        private fun sizeOf(folder: File): Long = folder.listFiles()?.sumOf { it.length() } ?: 0L
    }
}
