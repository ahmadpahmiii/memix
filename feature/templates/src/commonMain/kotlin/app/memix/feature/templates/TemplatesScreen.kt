package app.memix.feature.templates

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.text.toUpperCase
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import app.memix.core.domain.template.ReadyTemplatePosters
import app.memix.core.designsystem.Icon
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.Chip
import app.memix.core.designsystem.component.PHOTO_POSTER_RATIO
import app.memix.core.designsystem.component.SegmentedTabs
import app.memix.core.designsystem.component.TemplateCard
import app.memix.core.designsystem.component.VIDEO_POSTER_RATIO
import app.memix.core.model.template.TemplateSide
import app.memix.core.ui.EmptyState
import app.memix.core.ui.SearchField
import app.memix.core.ui.appLanguageCode
import app.memix.core.ui.soundLengthText
import app.memix.core.ui.spokenTime
import memix.feature.templates.generated.resources.Res
import memix.feature.templates.generated.resources.a11y_template_card
import memix.feature.templates.generated.resources.a11y_template_card_no_length
import memix.feature.templates.generated.resources.templates_browse
import memix.feature.templates.generated.resources.templates_category_empty
import memix.feature.templates.generated.resources.templates_chip_all
import memix.feature.templates.generated.resources.templates_chip_trending
import memix.feature.templates.generated.resources.templates_count
import memix.feature.templates.generated.resources.templates_empty_body
import memix.feature.templates.generated.resources.templates_empty_title
import memix.feature.templates.generated.resources.templates_error_body
import memix.feature.templates.generated.resources.templates_error_title
import memix.feature.templates.generated.resources.templates_find_online
import memix.feature.templates.generated.resources.templates_find_online_body
import memix.feature.templates.generated.resources.templates_loading_a11y
import memix.feature.templates.generated.resources.templates_more_failed
import memix.feature.templates.generated.resources.templates_offline_body
import memix.feature.templates.generated.resources.templates_offline_line
import memix.feature.templates.generated.resources.templates_offline_title
import memix.feature.templates.generated.resources.templates_retry
import memix.feature.templates.generated.resources.templates_search_a11y
import memix.feature.templates.generated.resources.templates_search_clear_a11y
import memix.feature.templates.generated.resources.templates_search_hint
import memix.feature.templates.generated.resources.templates_search_more
import memix.feature.templates.generated.resources.templates_search_none
import memix.feature.templates.generated.resources.templates_search_none_body
import memix.feature.templates.generated.resources.templates_searching
import memix.feature.templates.generated.resources.templates_slot_meta
import memix.feature.templates.generated.resources.templates_tab_photo
import memix.feature.templates.generated.resources.templates_tab_video
import memix.feature.templates.generated.resources.templates_title
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private const val COLUMNS = 2
private const val HEADING_MIN_SCALE = 0.6f
private const val HEADING_SCALE_STEP = 0.1f
private const val PLACEHOLDER_ROWS = 3
private const val ROWS_AHEAD_TO_LOAD = 2
private const val MICROS_PER_MILLI = 1_000L

// Items before the card rows: the heading, the search box and the pinned switch and chips, plus the way to the picture search and the offline line when they show.
private const val BASE_HEADER_ITEMS = 3

/** The switch from left to right. */
private val SIDES = listOf(TemplateSide.PHOTO, TemplateSide.VIDEO)

/**
 * The Templates tab (spec P4-05 → The Templates tab): the heading and the search box scroll away, the Photo/Video switch and the chips
 * stay pinned, the posters are two to a row. One lazy list of rows, so the pinned header is a real sticky header and only the rows on screen exist.
 */
@Composable
fun TemplatesScreen(state: TemplatesUiState, posters: ReadyTemplatePosters, onIntent: (TemplatesIntent) -> Unit, modifier: Modifier = Modifier) {
    val listState = rememberLazyListState()
    val rows = remember(state.cards) { state.cards.chunked(COLUMNS) }
    GridPaging(listState, rows.size, BASE_HEADER_ITEMS + (if (state.offlineLine) 1 else 0) + (if (state.searching) 0 else 1), state.body, onLoadMore = { onIntent(TemplatesIntent.LoadMore) })
    LaunchedEffect(state.scrollResets) {
        // Back to the search box, not up to the heading.
        if (listState.firstVisibleItemIndex > 1) listState.scrollToItem(1)
    }
    // Back ends the search first (the keyboard, when open, takes the first back itself).
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = state.query.isNotEmpty()) {
        onIntent(TemplatesIntent.QueryChanged(""))
    }
    val photoSide = state.side == TemplateSide.PHOTO
    LazyColumn(
        modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars),
        listState,
        // The end of the list can be scrolled out from under the keyboard.
        contentPadding = WindowInsets.ime.asPaddingValues(),
    ) {
        item(key = "heading", contentType = "heading") { Heading() }
        item(key = "search", contentType = "search") {
            SearchField(
                state.query,
                hint = stringResource(Res.string.templates_search_hint),
                clearLabel = stringResource(Res.string.templates_search_clear_a11y),
                onQueryChange = { onIntent(TemplatesIntent.QueryChanged(it)) },
                Modifier.padding(bottom = MemixSpacing.space2),
                label = stringResource(Res.string.templates_search_a11y),
            )
        }
        // A search has its own way there, under what it found.
        if (!state.searching && state.canSearchPictures) {
            item(key = "browse", contentType = "browse") {
                Button(
                    stringResource(Res.string.templates_browse),
                    { onIntent(TemplatesIntent.FindOnline) },
                    Modifier.fillMaxWidth().padding(horizontal = MemixSpacing.space4).padding(bottom = MemixSpacing.space2),
                    leadingIcon = MemixIcons.Globe,
                )
            }
        }
        stickyHeader(key = "controls", contentType = "controls") { Controls(state, onIntent) }
        if (state.offlineLine) item(key = "offline", contentType = "line") { QuietLine(Res.string.templates_offline_line) }
        when (state.body) {
            TemplatesBody.WAITING -> Unit
            TemplatesBody.PLACEHOLDERS -> placeholderRows(photoSide)
            TemplatesBody.CARDS -> {
                cardRows(rows, posters, photoSide, state.footer, onIntent)
                if (state.searching && state.canSearchPictures) item(key = "find-online", contentType = "find-online") { FindOnline(onIntent) }
            }
            TemplatesBody.SEARCHING -> item(key = "searching", contentType = "line") { QuietLine(Res.string.templates_searching) }
            TemplatesBody.NOTHING_FOUND -> item(key = "nothing-found", contentType = "state") {
                EmptyState(
                    stringResource(Res.string.templates_search_none, state.query.trim()),
                    stringResource(if (state.canSearchPictures) Res.string.templates_find_online_body else Res.string.templates_search_none_body),
                    action = if (!state.canSearchPictures) null else ({ Button(stringResource(Res.string.templates_find_online), { onIntent(TemplatesIntent.FindOnline) }, variant = ButtonVariant.Primary) }),
                )
            }
            TemplatesBody.EMPTY_CATALOG -> item(key = "empty", contentType = "state") { EmptyCatalog() }
            TemplatesBody.EMPTY_CATEGORY -> item(key = "empty-category", contentType = "line") { QuietLine(Res.string.templates_category_empty) }
            TemplatesBody.OFFLINE -> item(key = "offline-state", contentType = "state") {
                EmptyState(stringResource(Res.string.templates_offline_title), stringResource(Res.string.templates_offline_body))
            }
            TemplatesBody.FAILED -> item(key = "failed", contentType = "state") {
                EmptyState(
                    stringResource(Res.string.templates_error_title),
                    stringResource(Res.string.templates_error_body),
                    action = { Button(stringResource(Res.string.templates_retry), { onIntent(TemplatesIntent.Retry) }, variant = ButtonVariant.Primary) },
                )
            }
        }
    }
}

/** Asks for the next page when the last card row is [ROWS_AHEAD_TO_LOAD] rows from the bottom of what is shown. */
@Composable
private fun GridPaging(listState: LazyListState, rowCount: Int, headerItems: Int, body: TemplatesBody, onLoadMore: () -> Unit) {
    val currentOnLoadMore by rememberUpdatedState(onLoadMore)
    LaunchedEffect(listState, rowCount, headerItems, body) {
        if (body != TemplatesBody.CARDS) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { lastVisible -> if (lastVisible >= headerItems + rowCount - 1 - ROWS_AHEAD_TO_LOAD) currentOnLoadMore() }
    }
}

@Composable
private fun Heading() {
    FittedHeading(
        stringResource(Res.string.templates_title),
        Modifier.padding(horizontal = MemixSpacing.space4).padding(top = MemixSpacing.space5, bottom = MemixSpacing.space2).semantics { heading() },
    )
}

/**
 * The display-xl heading on one line. When the scaled size doesn't fit (a long word at 200% font) it shrinks in steps down to
 * [HEADING_MIN_SCALE] and only then may wrap, at a space, never inside a word. Hindi trims the empty line space under its last line.
 */
@Composable
private fun FittedHeading(text: String, modifier: Modifier) {
    val style = MemixTheme.type.displayXl
    var scale by remember(text, style) { mutableFloatStateOf(1f) }
    val wraps = scale <= HEADING_MIN_SCALE
    val trimmed = if (appLanguageCode() == "hi") LineHeightStyle(LineHeightStyle.Alignment.Top, LineHeightStyle.Trim.LastLineBottom) else null
    BasicText(
        text.toUpperCase(LocalLocale.current),
        modifier,
        style = style.copy(
            color = MemixColors.text,
            fontSize = style.fontSize * scale,
            lineHeight = if (style.lineHeight.isSpecified) style.lineHeight * scale else style.lineHeight,
            lineHeightStyle = trimmed ?: style.lineHeightStyle,
        ),
        maxLines = if (wraps) Int.MAX_VALUE else 1,
        softWrap = wraps,
        overflow = TextOverflow.Clip,
        onTextLayout = { layout -> if (!wraps && layout.didOverflowWidth) scale = maxOf(HEADING_MIN_SCALE, scale - HEADING_SCALE_STEP) },
    )
}

/** The pinned part: the Photo/Video switch over the chips, with the result count spoken when it changes. */
@Composable
private fun Controls(state: TemplatesUiState, onIntent: (TemplatesIntent) -> Unit) {
    val language = appLanguageCode()
    Column(Modifier.fillMaxWidth().background(MemixColors.canvas)) {
        SegmentedTabs(
            labels = SIDES.map { side ->
                val name = stringResource(if (side == TemplateSide.PHOTO) Res.string.templates_tab_photo else Res.string.templates_tab_video)
                state.counts[side]?.let { stringResource(Res.string.templates_slot_meta, name, it.toString()) } ?: name
            },
            selectedIndex = SIDES.indexOf(state.side),
            onSelect = { index -> onIntent(TemplatesIntent.SelectSide(SIDES[index])) },
            modifier = Modifier.padding(horizontal = MemixSpacing.space4),
        )
        Row(
            Modifier.horizontalScroll(rememberScrollState()).selectableGroup().padding(horizontal = MemixSpacing.space4),
            horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space3),
        ) {
            state.chips.forEach { chip ->
                val label = when (chip) {
                    TemplateChip.Trending -> stringResource(Res.string.templates_chip_trending)
                    TemplateChip.All -> stringResource(Res.string.templates_chip_all)
                    is TemplateChip.Category -> chip.name.inLanguage(language)
                }
                Chip(label, selected = chip == state.selected, onClick = { onIntent(TemplatesIntent.SelectChip(chip)) })
            }
        }
        ResultCount(state.resultCount)
    }
}

/** Spoken politely when a chip or side changes; draws nothing. */
@Composable
private fun ResultCount(count: Int?) {
    if (count == null) return
    val text = pluralStringResource(Res.plurals.templates_count, count, count)
    Spacer(Modifier.fillMaxWidth().height(MemixSpacing.space2).semantics { liveRegion = LiveRegionMode.Polite; contentDescription = text })
}

@Composable
private fun QuietLine(text: org.jetbrains.compose.resources.StringResource) {
    Text(stringResource(text), MemixTheme.type.label, Modifier.padding(horizontal = MemixSpacing.space4, vertical = MemixSpacing.space3), color = MemixColors.textSecondary)
}

private fun androidx.compose.foundation.lazy.LazyListScope.cardRows(
    rows: List<List<TemplateCardUi>>,
    posters: ReadyTemplatePosters,
    photoSide: Boolean,
    footer: TemplatesFooter,
    onIntent: (TemplatesIntent) -> Unit,
) {
    items(rows.size, key = { index -> "${index}:${rows[index].joinToString(",") { it.id }}" }, contentType = { "cards" }) { index ->
        CardRow(rows[index], posters, onIntent)
    }
    when (footer) {
        TemplatesFooter.NONE -> Unit
        TemplatesFooter.LOADING_MORE -> item(key = "more", contentType = "placeholders") { PlaceholderRow(photoSide) }
        TemplatesFooter.MORE_FAILED -> item(key = "more-failed", contentType = "line") { MoreFailed(onIntent) }
    }
}

@Composable
private fun CardRow(cards: List<TemplateCardUi>, posters: ReadyTemplatePosters, onIntent: (TemplatesIntent) -> Unit) {
    // Equal-height cards in a row, so the surfaces line up when one name wraps to more lines.
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = MemixSpacing.space4).padding(top = MemixSpacing.space3),
        horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space3),
    ) {
        cards.forEach { card ->
            // The badge would cover words of a ready template, and they are all of one type.
            GridCard(card, posters, onOpen = { language -> onIntent(TemplatesIntent.OpenTemplate(card.id, language)) }, Modifier.weight(1f).fillMaxHeight(), showType = !card.isReady)
        }
        if (cards.size < COLUMNS) Spacer(Modifier.weight(1f))
    }
}

/** One template with its poster, badges and spoken name; Home's row (L-03) draws the same card. */
@Composable
internal fun GridCard(card: TemplateCardUi, posters: ReadyTemplatePosters, onOpen: (languageCode: String) -> Unit, modifier: Modifier, showType: Boolean = true) {
    val language = appLanguageCode()
    val name = card.name.inLanguage(language)
    val typeLabel = templateKindLabel(card.kind)
    val durationUs = card.durationMs?.let { it * MICROS_PER_MILLI }
    val description = if (durationUs == null) {
        stringResource(Res.string.a11y_template_card_no_length, name, typeLabel)
    } else {
        stringResource(Res.string.a11y_template_card, name, typeLabel, spokenTime(durationUs))
    }
    TemplateCard(
        name = name,
        typeLabel = typeLabel,
        onClick = { onOpen(language) },
        modifier = modifier,
        posterRatio = card.posterRatio,
        durationLabel = durationUs?.let(::soundLengthText),
        description = description,
        showType = showType,
        thumbnail = { if (card.isReady) DrawnPoster(card.id, language, posters, Modifier.fillMaxSize()) else PosterImage(card.posterUrl, Modifier.fillMaxSize()) },
    )
}

private fun androidx.compose.foundation.lazy.LazyListScope.placeholderRows(photoSide: Boolean) {
    item(key = "loading-status", contentType = "status") { LoadingStatus() }
    items(PLACEHOLDER_ROWS, key = { "placeholder-$it" }, contentType = { "placeholders" }) { PlaceholderRow(photoSide) }
}

/** Two plain posters' worth of room; static, so nothing in the list moves while it waits. */
@Composable
private fun PlaceholderRow(photoSide: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = MemixSpacing.space4).padding(top = MemixSpacing.space3),
        horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space3),
    ) {
        repeat(COLUMNS) {
            Box(
                Modifier
                    .weight(1f)
                    .aspectRatio(if (photoSide) PHOTO_POSTER_RATIO else VIDEO_POSTER_RATIO)
                    .clip(MemixShapes.radiusLg)
                    .background(MemixColors.surfaceRaised),
            )
        }
    }
}

/** Spoken only: the placeholders say nothing to a screen reader on their own. */
@Composable
private fun LoadingStatus() {
    val text = stringResource(Res.string.templates_loading_a11y)
    // Real bounds, nothing drawn: TalkBack ignores live regions on a node with no size.
    Spacer(Modifier.fillMaxWidth().height(MemixSpacing.space1).semantics { liveRegion = LiveRegionMode.Polite; contentDescription = text })
}

@Composable
private fun MoreFailed(onIntent: (TemplatesIntent) -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(MemixSpacing.space4),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
    ) {
        Text(stringResource(Res.string.templates_more_failed), MemixTheme.type.label, color = MemixColors.textSecondary)
        Button(stringResource(Res.string.templates_retry), { onIntent(TemplatesIntent.RetryMore) })
    }
}

/** After the results: the way to a picture Memix doesn't have (L-28). */
@Composable
private fun FindOnline(onIntent: (TemplatesIntent) -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = MemixSpacing.space4, vertical = MemixSpacing.space6),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3),
    ) {
        Text(stringResource(Res.string.templates_search_more), MemixTheme.type.bodyStrong, textAlign = TextAlign.Center)
        Text(stringResource(Res.string.templates_find_online_body), MemixTheme.type.label, color = MemixColors.textSecondary, textAlign = TextAlign.Center)
        Button(stringResource(Res.string.templates_find_online), { onIntent(TemplatesIntent.FindOnline) })
    }
}

@Composable
private fun EmptyCatalog() {
    Column(Modifier.fillMaxWidth().padding(top = MemixSpacing.space10), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(MemixIcons.Templates, contentDescription = null, tint = MemixColors.textSecondary, size = MemixSize.iconLarge)
        EmptyState(stringResource(Res.string.templates_empty_title), stringResource(Res.string.templates_empty_body))
    }
}
