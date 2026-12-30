package app.memix.core.domain.drafts

/**
 * What the head of a draft file says (L-70, docs/ux/specs/L-70-draft-file.md): the version its project was saved with, the files that follow and the project as the drafts
 * list stores it. As text: the version, how many files, a line for each file (its size, a space, its name), then the project.
 */
internal class DraftFileHead(val schemaVersion: Int, val files: List<File>, val storedProject: String) {
    class File(val name: String, val sizeBytes: Long) {
        /** The table of a look the user imported, which lives beside the drafts and not in one. */
        val lookId: String? get() = name.takeIf { it.startsWith(LOOK_PREFIX) && it.endsWith(LOOK_SUFFIX) }?.removePrefix(LOOK_PREFIX)?.removeSuffix(LOOK_SUFFIX)

        val isThumbnail: Boolean get() = name.startsWith(THUMBNAIL_PREFIX)
    }

    fun encode(): ByteArray = buildString {
        append(schemaVersion).append('\n').append(files.size).append('\n')
        files.forEach { append(it.sizeBytes).append(' ').append(it.name).append('\n') }
        append(storedProject)
    }.encodeToByteArray()

    companion object {
        const val LOOK_PREFIX = "look-"
        const val LOOK_SUFFIX = ".lut"
        const val THUMBNAIL_PREFIX = "thumb-"

        private const val MOST_FILES = 5_000

        // A name can never lead out of the folder it is put in, whoever made the file.
        private val SAFE_NAME = Regex("[A-Za-z0-9_-][A-Za-z0-9._-]{0,150}")

        fun isSafe(name: String): Boolean = SAFE_NAME.matches(name)

        /** Null for anything that Memix didn't write. */
        fun decode(bytes: ByteArray): DraftFileHead? {
            val text = bytes.decodeToString()
            var at = 0
            fun line(): String? = text.indexOf('\n', at).takeIf { it >= 0 }?.let { end -> text.substring(at, end).also { at = end + 1 } }
            val schemaVersion = line()?.toIntOrNull()?.takeIf { it > 0 } ?: return null
            val count = line()?.toIntOrNull()?.takeIf { it in 0..MOST_FILES } ?: return null
            val files = List(count) {
                val (size, name) = line()?.split(' ', limit = 2)?.takeIf { it.size == 2 } ?: return null
                File(name.takeIf(::isSafe) ?: return null, size.toLongOrNull()?.takeIf { it >= 0 } ?: return null)
            }
            if (files.distinctBy { it.name }.size != count) return null
            return DraftFileHead(schemaVersion, files, text.substring(at))
        }
    }
}
