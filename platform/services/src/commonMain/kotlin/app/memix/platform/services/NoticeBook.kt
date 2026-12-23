package app.memix.platform.services

import app.memix.core.domain.Logger
import app.memix.core.domain.credits.LicenseNotices
import app.memix.core.model.credits.NoticeKind
import app.memix.core.model.credits.NoticeSummary
import app.memix.core.model.credits.NoticeText
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val TAG = "LicenseNotices"
private val json = Json { ignoreUnknownKeys = true }

/**
 * The Fonts and Open-source software lists, read from two files the Android build writes (TECHNICAL_DESIGN -> Credits and licenses):
 * [softwareJson] is the AboutLibraries export of the release classpath, [bundledJson] the fonts and non-Maven assets from
 * `generateBundledNotices`. Both are read once, on first use; an unreadable file gives an empty list and a log line, never a crash,
 * because the screen must open. The files hold licensed text, which is shown exactly as it is.
 */
internal class NoticeBook(
    private val softwareJson: suspend () -> String?,
    private val bundledJson: suspend () -> String?,
    private val logger: Logger,
    // The Swift packages of the iOS app (P7-08a2), which the Android export cannot know; Android has none.
    private val swiftPackagesJson: suspend () -> String? = { null },
) : LicenseNotices {
    // Read on first use, once: the lists are the same for the whole run. The files are read suspending (iOS reads them as app resources).
    private val loading = Mutex()
    private var software: Map<String, Notice>? = null
    private var fonts: Map<String, Notice>? = null

    override suspend fun list(kind: NoticeKind): List<NoticeSummary> =
        notices(kind).values.map { it.summary }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })

    override suspend fun text(kind: NoticeKind, id: String): NoticeText? = notices(kind)[id]?.text

    private suspend fun notices(kind: NoticeKind): Map<String, Notice> = loading.withLock {
        if (kind == NoticeKind.FONTS) fonts ?: readFonts().also { fonts = it } else software ?: readSoftware().also { software = it }
    }

    private suspend fun readSoftware(): Map<String, Notice> {
        // Without the library file the bundled assets still show, as far as their license is defined (a missing file is logged by decode, never a crash).
        val library = decode<LibraryFile>(softwareJson()) ?: LibraryFile()
        val bundled = decode<BundledFile>(bundledJson())
        val overrides = bundled?.copyrightOverrides.orEmpty()
        fun licenseOf(id: String) = library.licenses[id]
        val fromMaven = library.libraries.mapNotNull { lib ->
            // A library offered under two licenses (checker-compat-qual: GPL2 with the classpath exception or MIT) is shown under the
            // one that has a text, which is the allowed one: the build refuses a license it has no text and no exemption for.
            val known = lib.licenses.mapNotNull(::licenseOf)
            val license = known.firstOrNull { !it.content.isNullOrBlank() } ?: known.firstOrNull() ?: return@mapNotNull null
            Notice(
                NoticeSummary(lib.uniqueId, lib.name.ifBlank { lib.uniqueId }, license.shortName(), lib.artifactVersion),
                NoticeText(lib.name.ifBlank { lib.uniqueId }, copyrightOf(lib, overrides), license.content.orEmpty()),
            )
        }
        val dropped = library.libraries.size - fromMaven.size
        if (dropped > 0) logger.error(TAG, "$dropped libraries have a license the file does not define and are not listed")
        val assets = bundled?.assets.orEmpty().mapNotNull { asset ->
            val license = licenseOf(asset.license) ?: return@mapNotNull null
            Notice(
                NoticeSummary(asset.id, asset.name, license.shortName(), asset.version),
                NoticeText(asset.name, asset.copyright, license.content.orEmpty()),
            )
        }
        val swiftPackages = decode<SwiftPackageFile>(swiftPackagesJson())?.packages.orEmpty().map { pack ->
            Notice(NoticeSummary(pack.id, pack.name, pack.licenseName, pack.version), NoticeText(pack.name, pack.copyright, pack.licenseText))
        }
        return (fromMaven + assets + swiftPackages).associateBy { it.summary.id }
    }

    private suspend fun readFonts(): Map<String, Notice> =
        decode<BundledFile>(bundledJson())?.fonts.orEmpty().associate { font ->
            font.id to Notice(
                NoticeSummary(font.id, font.name, font.licenseName, version = null),
                NoticeText(font.name, font.copyright, font.licenseText),
            )
        }

    private inline fun <reified T> decode(text: String?): T? {
        if (text == null) return null
        return try {
            json.decodeFromString<T>(text)
        } catch (e: Exception) {
            logger.error(TAG, "A license file could not be read", e)
            null
        }
    }
}

private class Notice(val summary: NoticeSummary, val text: NoticeText)

/**
 * The copyright line of a library: the hand-kept line for its id when there is one (the POM names "Protocol Buffers", not Google),
 * else "Copyright (c)" and the developers and organization the POM names. No year is invented: the POMs carry none.
 */
private fun copyrightOf(lib: LibraryEntry, overrides: Map<String, String>): String {
    overrides[lib.uniqueId]?.let { return it }
    val who = (lib.developers.mapNotNull { it.name } + listOfNotNull(lib.organization?.name)).distinct().joinToString()
    return if (who.isEmpty()) "" else "Copyright (c) $who"
}

private fun LicenseEntry.shortName(): String = spdxId ?: name

@Serializable
private class LibraryFile(val libraries: List<LibraryEntry> = emptyList(), val licenses: Map<String, LicenseEntry> = emptyMap())

@Serializable
private class LibraryEntry(
    val uniqueId: String,
    val artifactVersion: String? = null,
    val name: String = "",
    val developers: List<Person> = emptyList(),
    val organization: Person? = null,
    val licenses: List<String> = emptyList(),
)

@Serializable
private class Person(val name: String? = null)

@Serializable
private class LicenseEntry(val name: String, val spdxId: String? = null, val content: String? = null)

@Serializable
private class BundledFile(
    val fonts: List<FontEntry> = emptyList(),
    val assets: List<AssetEntry> = emptyList(),
    val copyrightOverrides: Map<String, String> = emptyMap(),
)

@Serializable
private class FontEntry(val id: String, val name: String, val licenseName: String, val copyright: String, val licenseText: String)

/** A bundled file that is not a Maven library; [license] is the id of a license in the AboutLibraries file. */
@Serializable
private class AssetEntry(val id: String, val name: String, val version: String? = null, val license: String, val copyright: String)

/** One Swift package of the iOS app with its own license text, written by the iOS build from `iosApp/license-config/swift-packages.json`. */
@Serializable
private class SwiftPackageEntry(val id: String, val name: String, val version: String? = null, val licenseName: String, val copyright: String, val licenseText: String)

@Serializable
private class SwiftPackageFile(val packages: List<SwiftPackageEntry> = emptyList())
