package app.memix.feature.templates

import androidx.compose.runtime.Immutable
import app.memix.core.designsystem.component.PHOTO_POSTER_RATIO
import app.memix.core.designsystem.component.VIDEO_POSTER_RATIO
import app.memix.core.domain.catalog.MIN_SEARCH_LENGTH
import app.memix.core.model.catalog.LocalizedText
import app.memix.core.model.project.ProjectType
import app.memix.core.model.template.Template
import app.memix.core.model.template.TemplateKind
import app.memix.core.model.template.TemplateSide
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf

/** A chip of the Templates tab (spec P4-05 → The Templates tab). Trending and All are always the first two when they show. */
sealed interface TemplateChip {
    /** Stable across languages: the lazy row's key and the equality the selection uses. */
    val key: String

    data object Trending : TemplateChip {
        override val key = "trending"
    }

    data object All : TemplateChip {
        override val key = "all"
    }

    data class Category(val id: String, val name: LocalizedText) : TemplateChip {
        override val key = "category:$id"
    }
}

/** One card of the grid. The name stays in all its languages; the screen picks the app's. */
@Immutable
data class TemplateCardUi(
    val id: String,
    val name: LocalizedText,
    val kind: TemplateKind,
    /** The finished meme's length for the duration chip; null for a photo or when the catalog leaves it out. */
    val durationMs: Long?,
    val posterUrl: String?,
    /** Its picture is drawn on the phone ([app.memix.core.domain.template.ReadyTemplatePosters]). */
    val isReady: Boolean = false,
)

internal val TemplateCardUi.posterRatio: Float get() = if (kind.side == TemplateSide.PHOTO) PHOTO_POSTER_RATIO else VIDEO_POSTER_RATIO

internal fun Template.toCard() = TemplateCardUi(
    id = id,
    name = title,
    kind = kind,
    durationMs = if (side == TemplateSide.VIDEO) spec.durationMs else null,
    posterUrl = posterUrl,
    isReady = isReady,
)

/** What fills the area under the chips. */
enum class TemplatesBody {
    /** Nothing saved yet and the network has had under 300 ms: blank, so a quick answer doesn't flash placeholders. */
    WAITING,
    PLACEHOLDERS,
    CARDS,
    EMPTY_CATALOG,
    EMPTY_CATEGORY,
    OFFLINE,
    FAILED,

    /** A search that has found nothing yet and is still asking the catalog. */
    SEARCHING,
    NOTHING_FOUND,
}

enum class TemplatesFooter { NONE, LOADING_MORE, MORE_FAILED }

@Immutable
data class TemplatesUiState(
    val side: TemplateSide = TemplateSide.PHOTO,
    /** What is typed in the search box. */
    val query: String = "",
    /** While searching: how many templates each side has. */
    val counts: ImmutableMap<TemplateSide, Int> = persistentMapOf(),
    val chips: ImmutableList<TemplateChip> = persistentListOf(),
    val selected: TemplateChip = TemplateChip.All,
    val body: TemplatesBody = TemplatesBody.WAITING,
    val cards: ImmutableList<TemplateCardUi> = persistentListOf(),
    /** "You're offline. Showing what's saved." under the chips. */
    val offlineLine: Boolean = false,
    val footer: TemplatesFooter = TemplatesFooter.NONE,
    /** Goes up when the grid starts over (a side or chip change), so it scrolls to the top. */
    val scrollResets: Int = 0,
    /** How many templates the chip's first page holds, spoken once when a chip or side changes; null until it is known. */
    val resultCount: Int? = null,
    /** Whether pictures can be looked up on Google from here (L-35); it can be switched off (P6-14). */
    val canSearchPictures: Boolean = false,
) {
    /** The grid shows what the search found, not a list of the catalog. */
    val searching: Boolean get() = query.trim().length >= MIN_SEARCH_LENGTH
}

sealed interface TemplatesIntent {
    data class SelectSide(val side: TemplateSide) : TemplatesIntent
    data class SelectChip(val chip: TemplateChip) : TemplatesIntent
    data class QueryChanged(val query: String) : TemplatesIntent

    /** The picture search, for the words that are typed (L-28, L-35). */
    data object FindOnline : TemplatesIntent
    /** [languageCode]: the language a ready template's sample words open in. */
    data class OpenTemplate(val id: String, val languageCode: String) : TemplatesIntent

    /** The grid's last row is two rows away. */
    data object LoadMore : TemplatesIntent
    /** The footer's Try again after a next page failed. */
    data object RetryMore : TemplatesIntent

    /** The centered Try again: starts the side over and asks the network. */
    data object Retry : TemplatesIntent
}

/** Things the screen does once, outside its state. */
sealed interface TemplatesEvent {
    data class OpenTemplate(val id: String) : TemplatesEvent

    /** A ready template became a new draft: its editor opens (L-25). */
    data class OpenEditor(val projectId: String, val type: ProjectType) : TemplatesEvent

    /** The picture search opens for [words], never empty (L-35). */
    data class Browse(val words: String) : TemplatesEvent

    /** The new draft couldn't be made or saved. */
    data object CouldntOpen : TemplatesEvent
}
