package app.memix.engine.video.copies

/** Making a prepared copy (reversed P4-10, smooth L-59) failed. [noSpace] is true when the phone ran out of room, which the editor words differently ("Free up space"). */
internal class CopyException(message: String, val noSpace: Boolean = false, val tooLong: Boolean = false, cause: Throwable? = null) : Exception(message, cause)
