package app.memix.engine.segmentation

import java.io.IOException
import java.nio.ByteBuffer

/** A model file that is a Java resource of this module, in a direct buffer as MediaPipe requires. Read once per model instance (about 250 KB). */
internal fun bundledModel(resource: String): ByteBuffer {
    val stream = PersonMaskModel::class.java.classLoader?.getResourceAsStream(resource) ?: throw IOException("model resource $resource is missing")
    val bytes = stream.use { it.readBytes() }
    return ByteBuffer.allocateDirect(bytes.size).put(bytes).also { it.rewind() }
}
