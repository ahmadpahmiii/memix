package app.memix.engine.segmentation

import java.io.IOException
import java.nio.ByteBuffer
import java.util.zip.ZipInputStream

/** A model file that is a Java resource of this module, or the [part] of one that holds several, in a direct buffer as MediaPipe requires. Read once per model instance. */
internal fun bundledModel(resource: String, part: String? = null): ByteBuffer {
    val stream = PersonMaskModel::class.java.classLoader?.getResourceAsStream(resource) ?: throw IOException("model resource $resource is missing")
    val bytes = stream.use { file ->
        if (part == null) return@use file.readBytes()
        val parts = ZipInputStream(file)
        generateSequence { parts.nextEntry }.firstOrNull { it.name == part } ?: throw IOException("model resource $resource has no $part")
        parts.readBytes()
    }
    return ByteBuffer.allocateDirect(bytes.size).put(bytes).also { it.rewind() }
}
