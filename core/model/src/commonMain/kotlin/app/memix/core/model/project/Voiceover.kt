package app.memix.core.model.project

/** Whether this file is a voiceover: a take recorded in Memix (P3-08) or a caption read aloud (L-57). Its origin is [MediaOrigin.Recording]. */
fun MediaRef.isVoiceover(): Boolean = origin is MediaOrigin.Recording
