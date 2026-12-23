package app.memix.engine.segmentation

import app.memix.core.domain.cutout.CutOutMask

/**
 * Where [MaskTrackWriter] keeps the cut frames of one source video: the platform's cache folder (`CutOutCacheFiles` on Android, `IosCutOutFiles` on iOS), laid out by
 * `CutOutCacheLayout`. A frame that exists is final.
 */
internal interface MaskFrameStore {
    fun has(index: Int): Boolean

    /** Writes [mask] as frame [index], whole or not at all. Throws the platform's I/O exception for a full disk. */
    fun write(index: Int, mask: CutOutMask, holdsPerson: Boolean)
}
