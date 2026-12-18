package app.memix.engine.video.reverse

/** Making a reversed copy failed (P4-10). [noSpace] is true when the phone ran out of room, [tooLong] when the range is past the 60 s limit. */
internal class ReverseException(message: String, val noSpace: Boolean = false, val tooLong: Boolean = false, cause: Throwable? = null) : Exception(message, cause)
