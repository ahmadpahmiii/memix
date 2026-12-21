package app.memix.engine.video.compositor

import app.memix.core.domain.Logger

/**
 * Says each thing once per composition: a kernel that won't compile, a font that isn't loaded, a cut-out nobody supplies. A frame is drawn 30 or 60 times a second,
 * so a line per frame would drown the log. Touched on the render queue only (no lock).
 */
internal class OnceLog(private val logger: Logger?) {
    private val said = HashSet<String>()

    fun say(key: String, text: String) {
        if (said.add(key)) logger?.debug(TAG, text)
    }

    /** As [say], for a line built per call that would cost a string a frame: [text] runs only the first time [key] is said. */
    inline fun say(key: String, text: () -> String) {
        if (markSaid(key)) log(text())
    }

    fun markSaid(key: String): Boolean = said.add(key)

    fun log(text: String) {
        logger?.debug(TAG, text)
    }

    private companion object {
        const val TAG = "IosCompositor"
    }
}
