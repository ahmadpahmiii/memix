package app.memix.engine.segmentation

import app.memix.core.domain.cutout.CutOutCacheLayout
import app.memix.core.domain.cutout.CutOutMask
import app.memix.core.domain.cutout.CutOutMaskCodec
import app.memix.core.domain.segmentation.VideoCutOutCoverage
import app.memix.core.model.project.CutOutVideoCatalog
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import kotlinx.cinterop.ObjCObjectVar
import platform.Foundation.NSData
import platform.Foundation.NSDataReadingMappedIfSafe
import platform.Foundation.NSDataWritingAtomic
import platform.Foundation.NSDate
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber
import platform.Foundation.NSMakeRange
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.subdataWithRange
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.writeToFile

/** A mask frame that couldn't be written; [noSpace] when the disk is full. */
internal class CutOutFileException(message: String, val noSpace: Boolean) : RuntimeException(message)

/**
 * The cut of one source video on disk, the iOS twin of Android's `CutOutCacheFiles` (P4-13): the folder [CutOutCacheLayout] names under [root], one file per mask frame,
 * written atomically (Foundation writes to a temporary name and renames), so a cancel or a crash never leaves a half file; a frame that exists is final.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class IosCutOutFiles(private val root: String, sourcePath: String, modelVersion: Int = CutOutVideoCatalog.MODEL_VERSION) : MaskFrameStore {
    private val folder = "$root/${CutOutCacheLayout.folderName(sourcePath, modelVersion)}"
    private val files = NSFileManager.defaultManager

    override fun has(index: Int): Boolean = files.fileExistsAtPath(pathOf(index))

    @OptIn(ExperimentalForeignApi::class)
    override fun write(index: Int, mask: CutOutMask, holdsPerson: Boolean) {
        if (!files.createDirectoryAtPath(folder, withIntermediateDirectories = true, attributes = null, error = null)) throw CutOutFileException("can't create the cut-out folder", noSpace = false)
        val data = CutOutMaskCodec.encode(mask, holdsPerson).toNSData()
        memScoped {
            val error = alloc<ObjCObjectVar<NSError?>>()
            if (!data.writeToFile(pathOf(index), NSDataWritingAtomic, error.ptr)) {
                throw CutOutFileException("can't write frame $index: ${error.value?.code}", noSpace = error.value?.code == COCOA_OUT_OF_SPACE)
            }
        }
    }

    /** Frames of [range] that are in the cache. */
    fun coverage(range: IntRange): VideoCutOutCoverage = VideoCutOutCoverage(range.count { has(it) }, range.count())

    /** The share of the cached frames of [range] that hold a person, read from the file headers. */
    @OptIn(ExperimentalForeignApi::class)
    fun personShare(range: IntRange): Float {
        var cached = 0
        var persons = 0
        for (index in range) {
            val flag = autoreleasepool { headerOf(index)?.let { CutOutMaskCodec.holdsPerson(it.toByteArray()) } } ?: continue
            cached++
            if (flag) persons++
        }
        return if (cached == 0) 0f else persons.toFloat() / cached
    }

    /** Marks the folder as used now, so the size limit cuts the clips nobody opened for longest. */
    fun touch() {
        files.setAttributes(mapOf(NSFileModificationDate to NSDate()), ofItemAtPath = folder, error = null)
    }

    // Mapped, so only the header's page is read.
    @OptIn(ExperimentalForeignApi::class)
    private fun headerOf(index: Int): NSData? {
        val data = NSData.dataWithContentsOfFile(pathOf(index), NSDataReadingMappedIfSafe, null) ?: return null
        if (data.length < CutOutMaskCodec.HEADER_SIZE.toULong()) return null
        return data.subdataWithRange(NSMakeRange(0u, CutOutMaskCodec.HEADER_SIZE.toULong()))
    }

    private fun pathOf(index: Int) = "$folder/${CutOutCacheLayout.frameFileName(index)}"

    companion object {
        // NSFileWriteOutOfSpaceError of the Cocoa error domain.
        private const val COCOA_OUT_OF_SPACE = 640L

        /** Whether the volume of [path] has at least [bytes] free; true when it can't be asked. */
        fun hasRoom(path: String, bytes: Long): Boolean {
            val manager = NSFileManager.defaultManager
            manager.createDirectoryAtPath(path, withIntermediateDirectories = true, attributes = null, error = null)
            val free = (manager.attributesOfFileSystemForPath(path, null)?.get("NSFileSystemFreeSize") as? NSNumber)?.longLongValue ?: return true
            return free >= bytes
        }

        /** Cuts [root] back to [maxBytes], oldest folders first, never the ones in [keepFolders]. */
        fun trim(root: String, keepFolders: Set<String>, maxBytes: Long) {
            val manager = NSFileManager.defaultManager
            val names = manager.contentsOfDirectoryAtPath(root, null)?.filterIsInstance<String>() ?: return
            val folders = names.map { Folder(it, "$root/$it", modifiedAt(manager, "$root/$it"), sizeOf(manager, "$root/$it")) }.sortedBy { it.modifiedAt }
            var total = folders.sumOf { it.bytes }
            for (folder in folders) {
                if (total <= maxBytes) return
                if (folder.name in keepFolders) continue
                total -= folder.bytes
                manager.removeItemAtPath(folder.path, null)
            }
        }

        private class Folder(val name: String, val path: String, val modifiedAt: Double, val bytes: Long)

        private fun modifiedAt(manager: NSFileManager, path: String): Double = (manager.attributesOfItemAtPath(path, null)?.get(NSFileModificationDate) as? NSDate)?.timeIntervalSince1970 ?: 0.0

        private fun sizeOf(manager: NSFileManager, folder: String): Long {
            val names = manager.contentsOfDirectoryAtPath(folder, null)?.filterIsInstance<String>() ?: return 0L
            return names.sumOf { (manager.attributesOfItemAtPath("$folder/$it", null)?.get(NSFileSize) as? NSNumber)?.longLongValue ?: 0L }
        }
    }
}
