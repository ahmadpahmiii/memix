package app.memix.core.domain.cutout

/**
 * One cached cut of a source frame (P4-13): [alpha] is [width] x [height] bytes, row by row, 255 where the person is and 0 where the
 * background is, soft in between. A plain class because it holds an array.
 */
class CutOutMask(val width: Int, val height: Int, val alpha: ByteArray) {
    init {
        require(width > 0 && height > 0 && alpha.size == width * height) { "mask $width x $height needs ${width * height} bytes, got ${alpha.size}" }
    }

    /** Whether enough of the picture is person for the frame to count as one that holds a person ([app.memix.core.model.project.CutOutVideoCatalog.PERSON_FRAME_SHARE]). */
    fun holdsPerson(share: Float): Boolean {
        var kept = 0
        for (value in alpha) if ((value.toInt() and BYTE_MASK) >= HALF) kept++
        return kept >= alpha.size * share
    }

    private companion object {
        const val BYTE_MASK = 0xFF
        const val HALF = 128
    }
}
