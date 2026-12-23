@file:OptIn(ExperimentalForeignApi::class)

package app.memix.platform.services

import app.memix.core.domain.media.PickedFile
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSItemProvider
import platform.Foundation.NSLock
import platform.UniformTypeIdentifiers.UTType
import platform.UniformTypeIdentifiers.UTTypeImage
import platform.UniformTypeIdentifiers.UTTypeMovie
import platform.UniformTypeIdentifiers.conformsToType

/** One item the user picked in PHPicker, not yet loaded: [provider] fetches the file (from iCloud when it is not on the phone) only when the import copies it. */
internal class PickedItem(val provider: NSItemProvider) {
    private val registeredTypes = provider.registeredTypeIdentifiers.filterIsInstance<String>()
    val isVideo: Boolean = provider.hasItemConformingToTypeIdentifier(UTTypeMovie.identifier)

    /** The type to ask the provider for: the file as the library has it, whatever its exact format. */
    val typeIdentifier: String = (if (isVideo) UTTypeMovie else UTTypeImage).identifier

    /** What the import can know before loading: kind and a file extension from the registered type; no name or size, as those need the file. */
    fun describe(): PickedFile {
        val kind = if (isVideo) UTTypeMovie else UTTypeImage
        val extension = registeredTypes.firstNotNullOfOrNull { id ->
            UTType.typeWithIdentifier(id)?.takeIf { it.conformsToType(kind) }?.preferredFilenameExtension
        } ?: if (isVideo) "mov" else "jpg"
        return PickedFile(displayName = null, mimeType = if (isVideo) "video/*" else "image/*", sizeBytes = null, extension = extension, downloadsBeforeCopy = true)
    }
}

/**
 * The picks PHPicker returned, by the token inside the [MediaOrigin.GalleryUri] the import was handed. Loading is deferred to the copy, so the import
 * screen can show at once while an iCloud video downloads, with Cancel (spec: iCloud wait). Process-lifetime; an entry goes when its copy ends or is cancelled.
 */
internal object PickedItems {
    private const val SCHEME = "phpicker:"
    private val lock = NSLock()
    private val items = mutableMapOf<String, PickedItem>()

    @OptIn(ExperimentalUuidApi::class)
    fun register(provider: NSItemProvider): String {
        val uri = SCHEME + Uuid.random()
        locked { items[uri] = PickedItem(provider) }
        return uri
    }

    fun isPicked(uri: String): Boolean = uri.startsWith(SCHEME)

    fun find(uri: String): PickedItem? = locked { items[uri] }

    fun remove(uri: String) {
        locked { items.remove(uri) }
    }

    private fun <T> locked(block: () -> T): T {
        lock.lock()
        try {
            return block()
        } finally {
            lock.unlock()
        }
    }
}
