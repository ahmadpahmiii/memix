package app.memix.core.domain.template

import app.memix.core.domain.Analytics
import app.memix.core.domain.AnalyticsEvent
import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.model.template.Template
import app.memix.core.model.template.TemplateCategory
import app.memix.core.model.template.TemplateFeed
import app.memix.core.model.template.TemplateSide
import kotlin.math.abs
import kotlin.math.max
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow

/** What a search has found so far, of both sides, best first. [categories] are the ones those templates may be in. */
data class FoundTemplates(val templates: List<Template>, val categories: List<TemplateCategory>, val state: State) {
    enum class State {
        /** The app's own templates; the catalog is still being asked. */
        SEARCHING,
        DONE,

        /** The catalog couldn't be reached: the app's own and the saved ones. */
        OFFLINE,
    }
}

/**
 * The search of the Templates tab (spec docs/ux/specs/L-23-fast-memes.md → L-28). The app's own templates answer at once, by their name in any language, by
 * their category and by the famous names people know them by; after a pause in the typing the catalog is asked too.
 */
class SearchTemplatesUseCase(private val repository: TemplateRepository, private val analytics: Analytics) {
    operator fun invoke(query: String, regionCode: String?): Flow<FoundTemplates> = flow {
        val wanted = wantedWords(query)
        val categories = repository.observeCategories().first()
        val onPhone = TemplateSide.entries.flatMap { repository.observeFeed(TemplateFeed.Latest(it, regionCode)).first().templates }
        val own = onPhone.filter { it.isReady }.matching(wanted, categories)
        emit(FoundTemplates(own, categories, FoundTemplates.State.SEARCHING))
        delay(PAUSE_MILLIS)
        val found = when (val online = repository.search(wanted.joinToString(" "), regionCode)) {
            is Outcome.Success -> FoundTemplates(own + online.value, categories, FoundTemplates.State.DONE)
            is Outcome.Failure -> {
                val state = if (online.error == AppError.Offline) FoundTemplates.State.OFFLINE else FoundTemplates.State.DONE
                FoundTemplates(onPhone.matching(wanted, categories), categories, state)
            }
        }
        emit(found)
        analytics.log(AnalyticsEvent.TemplateSearch(found.templates.size, offline = found.state == FoundTemplates.State.OFFLINE))
    }

    private companion object {
        const val PAUSE_MILLIS = 300L
    }
}

/**
 * Where people find the picture of a famous meme Memix may not ship (spec L-28): Google's picture search in the browser. They share the picture back to
 * Memix (L-13).
 */
class FindPictureOnlineUseCase(private val analytics: Analytics) {
    /** The address to open for [query]; [found] is how many templates Memix had for it. */
    operator fun invoke(query: String, found: Int): String {
        analytics.log(AnalyticsEvent.TemplateWebSearch(found))
        val words = query.trim().take(MAX_QUERY_LENGTH)
        val whole = if (words.contains("meme", ignoreCase = true)) words else "$words meme template"
        return "https://www.google.com/search?tbm=isch&q=" + whole.encodeToByteArray().joinToString("") { byte ->
            val char = byte.toInt().toChar()
            if (char in 'a'..'z' || char in 'A'..'Z' || char in '0'..'9') char.toString() else "%" + byte.toUByte().toString(HEX).padStart(2, '0').uppercase()
        }
    }

    private companion object {
        const val HEX = 16
    }
}

private const val MAX_QUERY_LENGTH = 100

/** Words people add because Google needs them; every template here is one. */
private val FILLERS = setOf("meme", "memes", "template", "templates", "plantilla", "plantillas", "modelo", "modelos", "मीम", "टेम्पलेट")

/** Shorter words ("is", "me", "de") are in half of all names, so they only count when there is nothing longer. */
private const val SHORTEST_TELLING_WORD = 3

private fun wantedWords(query: String): List<String> {
    val words = query.take(MAX_QUERY_LENGTH).searchWords()
    return words.filter { it.length >= SHORTEST_TELLING_WORD && it !in FILLERS }.ifEmpty { words }
}

/** Those that share the most words with [wanted] first, down to half as many as the best one. Ones that match equally keep their order. */
private fun List<Template>.matching(wanted: List<String>, categories: List<TemplateCategory>): List<Template> {
    val categoryNames = categories.associate { it.id to it.name.byLanguage.values }
    val scored = map { template ->
        val names = template.title.byLanguage.values + template.searchWords + categoryNames[template.categoryId].orEmpty()
        val words = names.flatMap { it.searchWords() }
        template to wanted.count { word -> words.any { it.startsWith(word) || it.isTypoOf(word) } }
    }
    val best = scored.maxOfOrNull { (_, score) -> score } ?: 0
    return scored.filter { (_, score) -> score > 0 && score * 2 >= best }.sortedByDescending { (_, score) -> score }.map { (template, _) -> template }
}

/** Lower case, without accents or punctuation: "Hombre-Araña" is "hombre", "arana". */
private fun String.searchWords(): List<String> = lowercase()
    .filterNot { it == '\'' || it == '’' }
    .map { char -> if (char.isWhitespace() || char in PUNCTUATION) ' ' else ACCENTED.indexOf(char).let { if (it < 0) char else PLAIN[it] } }
    .joinToString("").split(' ').filter { it.isNotEmpty() }

private const val PUNCTUATION = ".,:;!?…\"“”-–()¿¡/।"
private const val ACCENTED = "áàâãäéèêëíìîïóòôõöúùûüñç"
private const val PLAIN = "aaaaaeeeeiiiiooooouuuunc"

/** One letter missing, extra or wrong ("spongbob"). Short words are too alike for this. */
private fun String.isTypoOf(typed: String): Boolean {
    if (typed.length < SHORTEST_TYPO || abs(length - typed.length) > 1) return false
    val sameStart = commonPrefixWith(typed).length
    val sameEnd = drop(sameStart).commonSuffixWith(typed.drop(sameStart)).length
    return max(length, typed.length) - sameStart - sameEnd <= 1
}

private const val SHORTEST_TYPO = 5
