package app.memix.core.domain.segmentation

/**
 * One request to cut the people out of a range of a video file (P4-13). [sourcePath] is relative to the files directory; [fromUs] until [toUs] is the
 * range in the file's own time (at most [app.memix.core.model.project.CutOutVideoCatalog.MAX_SOURCE_US]).
 */
data class VideoCutOutRequest(val sourcePath: String, val fromUs: Long, val toUs: Long)

/** What a running cut tells the editor, in order. [Finished] or [Failed] ends the flow. */
sealed interface VideoCutOutEvent {
    /** [fraction] of the range's frames are in the cache, 0 to 1 (frames cut earlier count: a resumed job starts above 0). */
    data class Progress(val fraction: Float) : VideoCutOutEvent

    /** The phone is hot: the work waits, and a [Progress] follows when it goes on. */
    data object CoolingDown : VideoCutOutEvent

    /** Every frame of the range is cached; [personShare] of them hold a person (0 to 1). */
    data class Finished(val personShare: Float) : VideoCutOutEvent

    data class Failed(val failure: VideoCutOutFailure) : VideoCutOutEvent
}

/** Why a cut could not be made; each has its own calm card in the editor (spec P4-13 → States). */
enum class VideoCutOutFailure {
    /** The model can't load (no native library for this phone, a broken install) or an unknown error. */
    UNAVAILABLE,

    /** The model needs the network and the phone has none. The bundled model never does; kept for an engine that downloads. */
    OFFLINE,

    /** The phone ran out of memory decoding or segmenting. */
    MEMORY,

    /** The cache has no room. */
    STORAGE,

    /** The phone is critically hot. A merely hot phone pauses ([VideoCutOutEvent.CoolingDown]) instead. */
    THERMAL,

    /** The file can't be opened or decoded. */
    UNREADABLE,
}

/** How much of a range is already cut. */
data class VideoCutOutCoverage(val cutFrames: Int, val totalFrames: Int) {
    val isComplete: Boolean get() = totalFrames > 0 && cutFrames >= totalFrames
    val fraction: Float get() = if (totalFrames == 0) 0f else cutFrames.toFloat() / totalFrames
}
