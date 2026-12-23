@file:OptIn(ExperimentalForeignApi::class)

package app.memix.platform.services

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.refTo
import platform.Foundation.NSData
import platform.Foundation.create
import platform.UniformTypeIdentifiers.UTType
import platform.UniformTypeIdentifiers.conformsToType
import platform.UniformTypeIdentifiers.UTTypeAudio
import platform.UniformTypeIdentifiers.UTTypeImage
import platform.UniformTypeIdentifiers.UTTypeMovie
import platform.posix.memcpy

internal fun ByteArray.toNSData(): NSData =
    if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }

internal fun NSData.toByteArray(): ByteArray {
    val result = ByteArray(length.toInt())
    if (result.isNotEmpty()) memcpy(result.refTo(0), bytes, length)
    return result
}

/**
 * The MIME type the system knows for a file extension. A type with no registered MIME string still gets its kind's prefix (video, image or audio), because the import decides video, photo or nothing by that prefix alone.
 */
internal fun mimeTypeOfExtension(extension: String): String? {
    val type = UTType.typeWithFilenameExtension(extension) ?: return null
    type.preferredMIMEType?.let { return it }
    return when {
        type.conformsToType(UTTypeMovie) -> "video/*"
        type.conformsToType(UTTypeImage) -> "image/*"
        type.conformsToType(UTTypeAudio) -> "audio/*"
        else -> null
    }
}
