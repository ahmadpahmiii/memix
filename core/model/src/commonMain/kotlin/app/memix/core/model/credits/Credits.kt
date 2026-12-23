package app.memix.core.model.credits

import app.memix.core.model.catalog.LocalizedText

/** The three catalog tables whose items can ask for a credit (spec P5-07). */
enum class CreditSection { SOUNDS, TEMPLATES, STICKER_PACKS }

/**
 * One active catalog item that has a credit. [credit] is legal text exactly as the catalog row has it: shown whole, never
 * translated. [sourceUrl] is null unless it is an https address (the catalog also holds `own:<where recorded>`).
 * [licenseType] is the catalog's code (`CC-BY`, `CC0`, `royalty-free`, `own`, `licensed`).
 */
data class CreditEntry(
    val id: String,
    val title: LocalizedText,
    val credit: String,
    val sourceUrl: String?,
    val licenseType: String,
)

/** The two fixed lists that need no network: bundled typefaces and the software the build ships. */
enum class NoticeKind { FONTS, SOFTWARE }

/**
 * A row of the Fonts or Open-source software list. Names, license names and copyright lines are licensed text and are
 * not translated. [version] is null for fonts.
 */
data class NoticeSummary(
    val id: String,
    val name: String,
    val licenseName: String,
    val version: String?,
)

/** What the license text page shows: the copyright lines, then the full license text. */
data class NoticeText(val name: String, val copyright: String, val licenseText: String)
