package app.memix.core.data.credits

import app.memix.core.model.catalog.LocalizedText
import app.memix.core.model.credits.CreditEntry
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal class CreditRow(
    val id: String,
    val title: Map<String, String>,
    val credit: String? = null,
    @SerialName("source_url") val sourceUrl: String? = null,
    @SerialName("license_type") val licenseType: String,
) {
    /** A CC-BY row has to carry a credit (the table's own constraint); one that is blank here is a catalog mistake worth a log line. */
    fun isCcByWithBlankCredit(): Boolean = licenseType == "CC-BY" && credit.isNullOrBlank()

    /** A credit of only spaces is no credit; the link is kept only when it is https. */
    fun toEntry(): CreditEntry? {
        val text = credit?.trim().orEmpty()
        if (text.isEmpty()) return null
        return CreditEntry(id, LocalizedText(title), text, httpsLinkOrNull(sourceUrl), licenseType)
    }
}

/** Only an https address can be opened from the list; `own:<where recorded>` and plain http are not links. */
internal fun httpsLinkOrNull(url: String?): String? {
    val trimmed = url?.trim().orEmpty()
    return if (trimmed.startsWith("https://", ignoreCase = true) && trimmed.length > "https://".length) trimmed else null
}
