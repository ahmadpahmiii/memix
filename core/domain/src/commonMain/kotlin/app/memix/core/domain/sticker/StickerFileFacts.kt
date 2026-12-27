package app.memix.core.domain.sticker

import app.memix.core.model.project.FrameTimeline
import app.memix.core.model.project.PixelSize

/** The picture formats a sticker can be: the file's real type, found from its first bytes and never from its name or the picker's MIME type. */
enum class StickerFormat(val code: String, val extension: String, val mimeType: String) {
    GIF("gif", "gif", "image/gif"),
    WEBP("webp", "webp", "image/webp"),
    PNG("png", "png", "image/png"),
    ;

    companion object {
        /** The format with this file [extension] (no dot), or null. */
        fun ofExtension(extension: String?): StickerFormat? = entries.firstOrNull { it.extension.equals(extension, ignoreCase = true) }

        /** The format a picker's [mimeType] names, or null for anything that isn't a GIF, WebP or PNG. */
        fun ofMimeType(mimeType: String?): StickerFormat? = entries.firstOrNull { it.mimeType.equals(mimeType, ignoreCase = true) }
    }
}

/**
 * What a sticker file is, read from its bytes alone (spec docs/ux/specs/P4-12-stickers-in-video.md → Add from your files): the format, the picture's size and,
 * for a GIF or animated WebP, one frame delay per frame. [frameDelaysUs] is empty for a still picture. Pure bytes in, facts out; no platform code.
 */
class StickerFileFacts(
    val format: StickerFormat,
    val size: PixelSize,
    /** The delay each frame asks for, in file order, µs, before the short-delay rule ([FrameTimeline] applies it). Empty: a still. */
    val frameDelaysUs: List<Long>,
) {
    val isAnimated: Boolean get() = frameDelaysUs.size > 1

    /** The frames and loop of the animation as the editor plays them (the short-delay rule applied), or null for a still. */
    fun timeline(): FrameTimeline? = if (isAnimated) FrameTimeline(frameDelaysUs) else null

    companion object {
        /** Whether the first bytes of a WebP file say it is an animation (the VP8X chunk's animation flag): enough for a tile's badge. False for anything else. */
        fun webpHeaderSaysAnimated(head: ByteArray): Boolean =
            WebpHeader.matches(head) && head.startsWith("VP8X", at = 12) && head.size > 20 && head.u8(20) and 0x02 != 0

        /**
         * The animation in [bytes] without what a GIF or WebP can say besides its pictures (comments, EXIF, XMP: the place, the phone, a name), for a file that leaves
         * the phone (L-33). Null when it isn't a whole GIF or WebP. The pictures themselves are not touched.
         */
        fun picturesOnly(bytes: ByteArray): ByteArray? = when {
            GifHeader.matches(bytes) -> GifHeader.picturesOnly(bytes)
            WebpHeader.matches(bytes) -> WebpHeader.picturesOnly(bytes)
            else -> null
        }

        /** The facts of the file whose bytes are [bytes], or null when it isn't a readable GIF, WebP or PNG (a damaged or cut-short file). */
        fun read(bytes: ByteArray): StickerFileFacts? = when {
            GifHeader.matches(bytes) -> GifHeader.read(bytes)
            WebpHeader.matches(bytes) -> WebpHeader.read(bytes)
            PngHeader.matches(bytes) -> PngHeader.read(bytes)
            else -> null
        }
    }
}

private fun ByteArray.u8(at: Int): Int = this[at].toInt() and 0xFF

private fun ByteArray.u16le(at: Int): Int = u8(at) or (u8(at + 1) shl 8)

private fun ByteArray.u24le(at: Int): Int = u8(at) or (u8(at + 1) shl 8) or (u8(at + 2) shl 16)

private fun ByteArray.u32le(at: Int): Long = u24le(at).toLong() or (u8(at + 3).toLong() shl 24)

private fun ByteArray.u32be(at: Int): Long = (u8(at).toLong() shl 24) or (u8(at + 1).toLong() shl 16) or (u8(at + 2).toLong() shl 8) or u8(at + 3).toLong()

private fun ByteArray.startsWith(text: String, at: Int = 0): Boolean {
    if (size < at + text.length) return false
    return text.indices.all { this[at + it].toInt() == text[it].code }
}

/** These parts of the array, one after the other. */
private fun ByteArray.joined(parts: List<IntRange>): ByteArray {
    val out = ByteArray(parts.sumOf { it.last - it.first + 1 })
    var at = 0
    for (part in parts) {
        copyInto(out, at, part.first, part.last + 1)
        at += part.last - part.first + 1
    }
    return out
}

private const val MICROS_PER_CENTISECOND = 10_000L
private const val MICROS_PER_MILLISECOND = 1_000L

// The GIF 89a layout: header, logical screen, optional global color table, then blocks until the trailer (0x3B).
private object GifHeader {
    fun matches(bytes: ByteArray) = bytes.startsWith("GIF87a") || bytes.startsWith("GIF89a")

    fun read(bytes: ByteArray): StickerFileFacts? {
        if (bytes.size < SCREEN_END) return null
        val width = bytes.u16le(6)
        val height = bytes.u16le(8)
        if (width <= 0 || height <= 0) return null
        var at = SCREEN_END + colorTableBytes(bytes.u8(10))
        val delays = ArrayList<Long>()
        // The delay of the graphic control block that came last: it belongs to the next image.
        var pendingDelayUs = 0L
        while (at < bytes.size) {
            when (bytes.u8(at)) {
                TRAILER -> return facts(width, height, delays)
                EXTENSION -> {
                    if (at + 1 >= bytes.size) return null
                    if (bytes.u8(at + 1) == GRAPHIC_CONTROL && at + 5 < bytes.size) pendingDelayUs = bytes.u16le(at + 4) * MICROS_PER_CENTISECOND
                    at = skipSubBlocks(bytes, at + 2) ?: return null
                }
                IMAGE -> {
                    if (at + IMAGE_HEADER_END > bytes.size) return null
                    delays += pendingDelayUs
                    pendingDelayUs = 0L
                    // Local color table, then the LZW minimum code size byte, then the data sub-blocks.
                    at = skipSubBlocks(bytes, at + IMAGE_HEADER_END + colorTableBytes(bytes.u8(at + IMAGE_HEADER_END - 1)) + 1) ?: return null
                }
                else -> return null
            }
        }
        // No trailer: a file cut short is still readable if it holds a whole frame, but one that stops mid-frame is not worth guessing at.
        return null
    }

    /** Keeps the header, the pictures, their timing and the loop count; drops comments, plain text and every other application's block. */
    fun picturesOnly(bytes: ByteArray): ByteArray? {
        if (bytes.size < SCREEN_END) return null
        var at = SCREEN_END + colorTableBytes(bytes.u8(10))
        val kept = arrayListOf(0 until at)
        while (at < bytes.size) {
            val start = at
            val keep = when (bytes.u8(at)) {
                TRAILER -> return bytes.joined(kept + listOf(at..at))
                EXTENSION -> {
                    if (at + 1 >= bytes.size) return null
                    at = skipSubBlocks(bytes, at + 2) ?: return null
                    val label = bytes.u8(start + 1)
                    label == GRAPHIC_CONTROL || (label == APPLICATION && LOOP_COUNTS.any { bytes.startsWith(it, start + 3) })
                }
                IMAGE -> {
                    if (at + IMAGE_HEADER_END > bytes.size) return null
                    at = skipSubBlocks(bytes, at + IMAGE_HEADER_END + colorTableBytes(bytes.u8(at + IMAGE_HEADER_END - 1)) + 1) ?: return null
                    true
                }
                else -> return null
            }
            if (keep) kept += start until at
        }
        return null
    }

    private fun facts(width: Int, height: Int, delays: List<Long>): StickerFileFacts? =
        if (delays.isEmpty()) null else StickerFileFacts(StickerFormat.GIF, PixelSize(width, height), if (delays.size > 1) delays else emptyList())

    private fun colorTableBytes(flags: Int): Int = if (flags and 0x80 != 0) 3 * (1 shl ((flags and 0x07) + 1)) else 0

    // Sub-blocks are length-prefixed and end with a zero length; returns the index after that terminator, or null when the data stops first.
    private fun skipSubBlocks(bytes: ByteArray, from: Int): Int? {
        var at = from
        while (at < bytes.size) {
            val length = bytes.u8(at)
            at += 1 + length
            if (length == 0) return at
        }
        return null
    }

    private const val SCREEN_END = 13
    private const val IMAGE_HEADER_END = 10
    private const val TRAILER = 0x3B
    private const val EXTENSION = 0x21
    private const val IMAGE = 0x2C
    private const val GRAPHIC_CONTROL = 0xF9
    private const val APPLICATION = 0xFF
    private val LOOP_COUNTS = listOf("NETSCAPE2.0", "ANIMEXTS1.0")
}

// The WebP container: "RIFF" size "WEBP", then chunks of fourcc + little-endian size (+ a pad byte when odd). An animation has a VP8X chunk with the animation flag, then one ANMF per frame.
private object WebpHeader {
    fun matches(bytes: ByteArray) = bytes.startsWith("RIFF") && bytes.startsWith("WEBP", at = 8)

    fun read(bytes: ByteArray): StickerFileFacts? {
        var at = FIRST_CHUNK
        var canvas: PixelSize? = null
        var animated = false
        val delays = ArrayList<Long>()
        while (at + CHUNK_HEADER <= bytes.size) {
            val size = bytes.u32le(at + 4)
            val body = at + CHUNK_HEADER
            if (size < 0 || body + size > bytes.size) return null
            when {
                bytes.startsWith("VP8X", at) && size >= VP8X_BODY -> {
                    animated = bytes.u8(body) and ANIMATION_FLAG != 0
                    canvas = PixelSize(bytes.u24le(body + 4) + 1, bytes.u24le(body + 7) + 1)
                }
                bytes.startsWith("ANMF", at) && size >= ANMF_HEADER -> delays += bytes.u24le(body + 12) * MICROS_PER_MILLISECOND
                bytes.startsWith("VP8 ", at) && size >= 10 && canvas == null -> canvas = vp8Size(bytes, body)
                bytes.startsWith("VP8L", at) && size >= 5 && canvas == null -> canvas = vp8lSize(bytes, body)
            }
            at = (body + size + (size and 1L)).toInt()
        }
        val size = canvas?.takeIf { it.widthPx > 0 && it.heightPx > 0 } ?: return null
        if (animated && delays.isEmpty()) return null
        return StickerFileFacts(StickerFormat.WEBP, size, if (animated && delays.size > 1) delays else emptyList())
    }

    /** Keeps the chunks that are pictures and their timing; the header then no longer promises a color profile, EXIF or XMP. */
    fun picturesOnly(bytes: ByteArray): ByteArray? {
        var at = FIRST_CHUNK
        val kept = arrayListOf(0 until FIRST_CHUNK)
        while (at + CHUNK_HEADER <= bytes.size) {
            val size = bytes.u32le(at + 4)
            if (at + CHUNK_HEADER + size > bytes.size) return null
            // The pad byte of an odd last chunk can be missing.
            val end = minOf(at + CHUNK_HEADER + size + (size and 1L), bytes.size.toLong()).toInt()
            if (PICTURE_CHUNKS.any { bytes.startsWith(it, at) }) kept += at until end
            at = end
        }
        val out = bytes.joined(kept)
        val riffSize = out.size - CHUNK_HEADER
        for (index in 0 until 4) out[4 + index] = (riffSize shr (8 * index)).toByte()
        if (out.startsWith("VP8X", FIRST_CHUNK) && out.size > FIRST_CHUNK + CHUNK_HEADER) {
            val flags = FIRST_CHUNK + CHUNK_HEADER
            out[flags] = (out.u8(flags) and PICTURE_FLAGS).toByte()
        }
        return out
    }

    // A lossy frame: a 3-byte tag, the start code 9D 01 2A, then 14-bit width and height.
    private fun vp8Size(bytes: ByteArray, body: Int): PixelSize? {
        if (bytes.u8(body + 3) != 0x9D || bytes.u8(body + 4) != 0x01 || bytes.u8(body + 5) != 0x2A) return null
        return PixelSize(bytes.u16le(body + 6) and 0x3FFF, bytes.u16le(body + 8) and 0x3FFF)
    }

    // A lossless frame: the signature 0x2F, then 14 bits of width - 1 and 14 bits of height - 1.
    private fun vp8lSize(bytes: ByteArray, body: Int): PixelSize? {
        if (bytes.u8(body) != 0x2F) return null
        val bits = bytes.u32le(body + 1)
        return PixelSize(((bits and 0x3FFF) + 1).toInt(), (((bits shr 14) and 0x3FFF) + 1).toInt())
    }

    private const val FIRST_CHUNK = 12
    private const val CHUNK_HEADER = 8
    private const val VP8X_BODY = 10
    private const val ANMF_HEADER = 16
    private const val ANIMATION_FLAG = 0x02
    private const val PICTURE_FLAGS = 0x12 // animation and transparency
    private val PICTURE_CHUNKS = listOf("VP8X", "VP8 ", "VP8L", "ALPH", "ANIM", "ANMF")
}

// PNG: the 8-byte signature, then the IHDR chunk whose first two fields are the width and height (big endian).
private object PngHeader {
    fun matches(bytes: ByteArray) = bytes.size >= 8 && bytes.u8(0) == 0x89 && bytes.startsWith("PNG", 1)

    fun read(bytes: ByteArray): StickerFileFacts? {
        if (bytes.size < IHDR_END || !bytes.startsWith("IHDR", 12)) return null
        val width = bytes.u32be(16)
        val height = bytes.u32be(20)
        if (width <= 0 || height <= 0 || width > Int.MAX_VALUE || height > Int.MAX_VALUE) return null
        return StickerFileFacts(StickerFormat.PNG, PixelSize(width.toInt(), height.toInt()), emptyList())
    }

    private const val IHDR_END = 24
}
