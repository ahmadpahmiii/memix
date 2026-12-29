package app.memix.core.domain.drafts

import app.memix.core.domain.media.CopyResult

/**
 * One file made of a head and the app's files after it (L-70). Everything is streamed, so a long video never sits in memory. Paths are relative to the app's files
 * directory, as in `MediaFiles`; the work runs off the main thread.
 */
interface FileBundles {
    /** Writes [head] and then the bytes of [files] to [destination], which gets its name only once it is whole. [onProgress] goes from 0 to 1. */
    suspend fun pack(head: ByteArray, files: List<String>, destination: String, onProgress: (Float) -> Unit): CopyResult

    /** The head of the bundle at [path], or null when it isn't one. */
    suspend fun head(path: String): BundleHead?

    /** Writes the files of the bundle at [path], which start after [head], to [files], in the same order. */
    suspend fun unpack(path: String, head: BundleHead, files: List<UnpackedFile>, onProgress: (Float) -> Unit): CopyResult
}

/** [filesStartAt]: how many bytes of the bundle come before its first file. */
class BundleHead(val bytes: ByteArray, val filesStartAt: Long)

class UnpackedFile(val destination: String, val sizeBytes: Long)

/** Where the app's files are on this phone. */
interface AppFilePlaces {
    /** The full path of an app file. */
    fun absolute(path: String): String

    /** What another app can open the app file at [path] by, for `Sharer`. */
    fun forOthers(path: String): String
}
