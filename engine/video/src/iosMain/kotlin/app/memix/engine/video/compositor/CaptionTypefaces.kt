package app.memix.engine.video.compositor

import app.memix.core.domain.Logger
import app.memix.core.domain.text.CaptionFontSource
import app.memix.core.model.project.CaptionCatalog
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import platform.CoreGraphics.CGDataProviderCreateWithData
import platform.CoreGraphics.CGDataProviderRelease
import platform.CoreGraphics.CGFontCreateWithDataProvider
import platform.CoreGraphics.CGFontRef
import platform.CoreText.CTFontCreateUIFontForLanguage
import platform.CoreText.CTFontCreateWithGraphicsFont
import platform.CoreText.CTFontRef
import platform.CoreText.kCTFontUIFontEmphasizedSystem
import platform.Foundation.NSData
import platform.Foundation.create

/**
 * The bundled caption fonts as Core Graphics fonts, made once from the files `CaptionFontSource` reads (the design system's font resources, where the Style panel's
 * tiles load them too): Anton, Poppins, Baloo 2, Kalam and Rozha One, and Teko Bold for the Devanagari of Classic ([app.memix.core.model.project.CaptionFont]).
 * A font that can't be read draws in the system's bold face, as Android's `Typeface.DEFAULT_BOLD`. Fonts are made per size from these ([fontOf]); the caller
 * releases each with `CFRelease`.
 *
 * Reading is suspending and done once ([prepare]); lookups after that are plain reads of an immutable map, from any thread.
 */
@OptIn(ExperimentalForeignApi::class)
internal class CaptionTypefaces(private val source: CaptionFontSource, private val logger: Logger?) {
    // A font's bytes stay with it: the provider reads them in place for as long as the font lives, which is as long as the process.
    private class Loaded(val data: NSData, val font: CGFontRef)

    private val loading = Mutex()

    @kotlin.concurrent.Volatile
    private var byFile: Map<String, Loaded> = emptyMap()

    // Set after one try, whatever came of it: a full failure isn't retried on every call (the system face draws instead).
    @kotlin.concurrent.Volatile
    private var attempted = false

    /** Reads the bundled caption fonts once; later calls return at once. */
    suspend fun prepare() {
        if (attempted) return
        loading.withLock {
            if (attempted) return
            val files = CaptionCatalog.fonts.flatMap { listOfNotNull(it.fileName, it.devanagariFallbackFileName) }.distinct()
            byFile = files.mapNotNull { file -> load(file)?.let { file to it } }.toMap()
            attempted = true
        }
    }

    /** The font [fontId] at [sizePx]; the system's bold face when it isn't loaded. */
    fun fontOf(fontId: String, sizePx: Double): CTFontRef? = sized(byFile[CaptionCatalog.fontOf(fontId).fileName], sizePx)

    /** The face that draws the Devanagari of [fontId] at [sizePx], or null when the font has none of its own (the system's own fallback then covers it). */
    fun devanagariFontOf(fontId: String, sizePx: Double): CTFontRef? {
        val file = CaptionCatalog.fontOf(fontId).devanagariFallbackFileName ?: return null
        return byFile[file]?.let { sized(it, sizePx) }
    }

    private fun sized(loaded: Loaded?, sizePx: Double): CTFontRef? =
        if (loaded != null) CTFontCreateWithGraphicsFont(loaded.font, sizePx, null, null) else CTFontCreateUIFontForLanguage(kCTFontUIFontEmphasizedSystem, sizePx, null)

    private suspend fun load(file: String): Loaded? = try {
        val bytes = source.read(file)
        val data = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
        val provider = CGDataProviderCreateWithData(null, data.bytes, data.length, null)
        val font = CGFontCreateWithDataProvider(provider)
        CGDataProviderRelease(provider)
        if (font == null) {
            logger?.error(TAG, "Caption font $file isn't a font", null)
            null
        } else {
            Loaded(data, font)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger?.error(TAG, "Caption font $file didn't load", e)
        null
    }

    private companion object {
        const val TAG = "IosCaptionFonts"
    }
}
