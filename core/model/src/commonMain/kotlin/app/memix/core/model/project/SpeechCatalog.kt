package app.memix.core.model.project

/** Auto captions (L-56, spec docs/ux/specs/L-56-auto-captions.md): the numbers behind what is said becoming captions. */
object SpeechCatalog {
    /** About a minute of talking word by word, and four in short lines; each caption is an item on the timeline. */
    const val MAX_CAPTIONS = 200

    /** A short line: at most this many characters, started within this long, and never over a breath this long. */
    const val LINE_CHARACTERS = 18
    const val LINE_US = 1_700_000L
    const val BREATH_US = 700_000L

    /** Writing systems without spaces between words. */
    private val WITHOUT_SPACES = setOf("ja", "zh", "cmn", "yue", "th", "lo", "km", "my")

    fun joinerOf(languageTag: String): String = if (languageTag.substringBefore('-').lowercase() in WITHOUT_SPACES) "" else " "

    /**
     * The languages asked about where a phone can't list its own (BCP 47): the app's five first, then the others Google's and Apple's own recognizers are known to have. Asking for one a phone
     * doesn't have costs nothing: it is left out.
     */
    val ASKED = listOf(
        "en-US", "id-ID", "es-ES", "es-MX", "pt-BR", "hi-IN", "en-GB", "en-IN", "de-DE", "fr-FR", "it-IT", "ja-JP", "ko-KR", "pl-PL", "ru-RU", "th-TH", "tr-TR", "vi-VN", "cmn-Hans-CN", "cmn-Hant-TW", "pt-PT",
        "ms-MY", "fil-PH", "ar-SA", "nl-NL",
    )
}
