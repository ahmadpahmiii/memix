package app.memix.feature.credits

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixStroke
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.model.credits.CreditSection
import app.memix.core.ui.EmptyState
import app.memix.core.ui.appLanguageCode
import memix.feature.credits.generated.resources.Res
import memix.feature.credits.generated.resources.credits_clear_search
import memix.feature.credits.generated.resources.credits_empty_body
import memix.feature.credits.generated.resources.credits_empty_title
import memix.feature.credits.generated.resources.credits_error_offline
import memix.feature.credits.generated.resources.credits_error_other
import memix.feature.credits.generated.resources.credits_error_title
import memix.feature.credits.generated.resources.credits_loading
import memix.feature.credits.generated.resources.credits_loading_more
import memix.feature.credits.generated.resources.credits_note
import memix.feature.credits.generated.resources.credits_offline_stale
import memix.feature.credits.generated.resources.credits_page_failed
import memix.feature.credits.generated.resources.credits_retry
import memix.feature.credits.generated.resources.credits_search_hint
import memix.feature.credits.generated.resources.credits_search_none
import memix.feature.credits.generated.resources.credits_search_partial
import memix.feature.credits.generated.resources.credits_sounds
import memix.feature.credits.generated.resources.credits_source
import memix.feature.credits.generated.resources.credits_stale_other
import memix.feature.credits.generated.resources.credits_source_a11y
import memix.feature.credits.generated.resources.credits_stickers
import memix.feature.credits.generated.resources.credits_templates
import org.jetbrains.compose.resources.stringResource

private const val PLACEHOLDER_ROWS = 6

// Above this the Source link drops under the credit line instead of sitting at the row's end (spec P5-07 → Catalog list screens).
private const val STACKED_SOURCE_FONT_SCALE = 1.3f

/**
 * One catalog credits list: Meme sounds, Templates or Sticker packs (spec P5-07). Stateless; the title is the [section] name as the index shows it.
 * The credit line is legal text and is drawn exactly as the catalog has it.
 */
@Composable
fun CreditsListScreen(
    section: CreditSection,
    state: CreditsListUiState,
    onIntent: (CreditsListIntent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(
        when (section) {
            CreditSection.SOUNDS -> Res.string.credits_sounds
            CreditSection.TEMPLATES -> Res.string.credits_templates
            CreditSection.STICKER_PACKS -> Res.string.credits_stickers
        },
    )
    val language = appLanguageCode()
    LaunchedEffect(language) { onIntent(CreditsListIntent.LanguageChanged(language)) }
    // Back clears the search first, then leaves (the keyboard, when open, takes the first back itself).
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = state.query.isNotEmpty()) {
        onIntent(CreditsListIntent.ClearQuery)
    }
    Column(modifier.fillMaxSize().background(MemixColors.canvas).windowInsetsPadding(WindowInsets.safeDrawing)) {
        CreditsTopBar(title, onBack)
        when (val phase = state.phase) {
            CreditsPhase.Loading -> LoadingBody()
            is CreditsPhase.Failed -> ErrorBody(phase.offline) { onIntent(CreditsListIntent.Retry) }
            CreditsPhase.Empty -> EmptyState(stringResource(Res.string.credits_empty_title), stringResource(Res.string.credits_empty_body))
            CreditsPhase.Ready -> ReadyBody(state, onIntent)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReadyBody(state: CreditsListUiState, onIntent: (CreditsListIntent) -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize().semantics { collectionInfo = CollectionInfo(rowCount = state.rows.size, columnCount = 1) },
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
    ) {
        item(key = "note", contentType = "note") { NoteText() }
        // The search box stays under the top bar while the rows scroll.
        stickyHeader(key = "search", contentType = "search") {
            Box(Modifier.fillMaxWidth().background(MemixColors.canvas).padding(vertical = MemixSpacing.space1)) {
                CreditsSearchField(state.query, stringResource(Res.string.credits_search_hint), { onIntent(CreditsListIntent.QueryChanged(it)) })
            }
        }
        if (state.offlineStrip) item(key = "offline", contentType = "strip") { CreditsStrip(stringResource(Res.string.credits_offline_stale)) }
        if (state.staleOtherStrip) item(key = "stale", contentType = "strip") { CreditsStrip(stringResource(Res.string.credits_stale_other)) }
        if (state.searchIsPartial) item(key = "partial", contentType = "strip") { CreditsStrip(stringResource(Res.string.credits_search_partial)) }
        if (state.rows.isEmpty()) {
            item(key = "none", contentType = "none") {
                EmptyState(
                    stringResource(Res.string.credits_search_none),
                    state.query.trim(),
                    action = { Button(stringResource(Res.string.credits_clear_search), { onIntent(CreditsListIntent.ClearQuery) }) },
                )
            }
        }
        items(state.rows, key = { it.id }, contentType = { "credit" }) { row ->
            CreditRow(row)
            Box(Modifier.padding(horizontal = MemixSpacing.space4).fillMaxWidth().height(MemixStroke.strokeHairline).background(MemixColors.hairline))
        }
        if (state.loadingMore) item(key = "more", contentType = "footer") { FooterText(stringResource(Res.string.credits_loading_more)) }
        if (state.pageFailed) item(key = "failed", contentType = "footer") { PageFailedFooter { onIntent(CreditsListIntent.Retry) } }
    }
}

@Composable
private fun NoteText() {
    Text(
        stringResource(Res.string.credits_note),
        MemixTheme.type.label,
        Modifier.padding(horizontal = MemixSpacing.space4, vertical = MemixSpacing.space2),
        color = MemixColors.textSecondary,
    )
}

/** Title, the stored credit, the license in words, and the Source link when the item has an https one. One merged node for a screen reader. */
@Composable
private fun CreditRow(row: CreditRowUi) {
    val uriHandler = LocalUriHandler.current
    val sourceLink: @Composable (Modifier) -> Unit = { linkModifier ->
        row.sourceUrl?.let { url ->
            val description = stringResource(Res.string.credits_source_a11y, row.title)
            Button(
                stringResource(Res.string.credits_source),
                { runCatching { uriHandler.openUri(url) } },
                linkModifier.semantics { contentDescription = description },
                variant = ButtonVariant.Quiet,
            )
        }
    }
    val stacked = LocalDensity.current.fontScale > STACKED_SOURCE_FONT_SCALE
    val text: @Composable (Modifier) -> Unit = { textModifier ->
        Column(textModifier.semantics(mergeDescendants = true) {}) {
            Text(row.title, MemixTheme.type.bodyStrong)
            Text(row.credit, MemixTheme.type.label, color = MemixColors.textSecondary)
            Text(licenseLabel(row.licenseType), MemixTheme.type.label, color = MemixColors.textMuted)
        }
    }
    if (stacked) {
        Column(Modifier.fillMaxWidth().padding(horizontal = MemixSpacing.space4, vertical = MemixSpacing.space2)) {
            text(Modifier)
            sourceLink(Modifier.align(Alignment.End))
        }
    } else {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = MemixSpacing.space4, vertical = MemixSpacing.space2),
            horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            text(Modifier.weight(1f))
            sourceLink(Modifier)
        }
    }
}

@Composable
private fun LoadingBody() {
    // Scrolls, so at 200% font the status line and the last bars stay reachable.
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
        NoteText()
        Text(
            stringResource(Res.string.credits_loading),
            MemixTheme.type.label,
            Modifier.padding(horizontal = MemixSpacing.space4).semantics { liveRegion = LiveRegionMode.Polite },
            color = MemixColors.textSecondary,
        )
        // Static bars, no shimmer (spec MOTION 2).
        Column(Modifier.padding(horizontal = MemixSpacing.space4), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3)) {
            repeat(PLACEHOLDER_ROWS) {
                Box(Modifier.fillMaxWidth().height(MemixSize.navRowHeight).clip(MemixShapes.radiusMd).background(MemixColors.surfaceRaised))
            }
        }
    }
}

@Composable
private fun ErrorBody(offline: Boolean, onRetry: () -> Unit) {
    EmptyState(
        title = stringResource(Res.string.credits_error_title),
        body = stringResource(if (offline) Res.string.credits_error_offline else Res.string.credits_error_other),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        action = { Button(stringResource(Res.string.credits_retry), onRetry) },
    )
}

@Composable
private fun FooterText(text: String) {
    Text(
        text,
        MemixTheme.type.label,
        Modifier.fillMaxWidth().padding(MemixSpacing.space4).semantics { liveRegion = LiveRegionMode.Polite },
        color = MemixColors.textSecondary,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun PageFailedFooter(onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(MemixSpacing.space4).semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(Res.string.credits_page_failed), MemixTheme.type.label, color = MemixColors.textSecondary, textAlign = TextAlign.Center)
        Button(stringResource(Res.string.credits_retry), onRetry, variant = ButtonVariant.Quiet)
    }
}
