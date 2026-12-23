package app.memix.feature.credits

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.semantics
import app.memix.core.designsystem.Icon
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.focusRing
import app.memix.core.designsystem.pressedColor
import app.memix.core.model.credits.NoticeKind
import app.memix.core.model.credits.NoticeSummary
import app.memix.core.ui.EmptyState
import memix.feature.credits.generated.resources.Res
import memix.feature.credits.generated.resources.credits_fonts
import memix.feature.credits.generated.resources.credits_license_name
import memix.feature.credits.generated.resources.credits_notice_none
import memix.feature.credits.generated.resources.credits_search_hint_software
import memix.feature.credits.generated.resources.credits_search_none
import memix.feature.credits.generated.resources.credits_software
import org.jetbrains.compose.resources.stringResource

/** The Fonts or Open-source software list (spec P5-07): always offline; the software list has a search. A tap opens the license text. */
@Composable
fun NoticeListScreen(
    kind: NoticeKind,
    state: NoticeListUiState,
    onQueryChange: (String) -> Unit,
    onOpen: (NoticeSummary) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(if (kind == NoticeKind.FONTS) Res.string.credits_fonts else Res.string.credits_software)
    Column(modifier.fillMaxSize().background(MemixColors.canvas).windowInsetsPadding(WindowInsets.safeDrawing)) {
        CreditsTopBar(title, onBack)
        if (kind == NoticeKind.SOFTWARE) {
            CreditsSearchField(state.query, stringResource(Res.string.credits_search_hint_software), onQueryChange)
        }
        when {
            !state.loaded -> Unit
            state.rows.isEmpty() && state.query.isNotBlank() ->
                EmptyState(stringResource(Res.string.credits_search_none), state.query.trim())
            state.rows.isEmpty() -> EmptyState(title, stringResource(Res.string.credits_notice_none))
            else -> LazyColumn(
                Modifier.fillMaxSize().semantics { collectionInfo = CollectionInfo(rowCount = state.rows.size, columnCount = 1) },
                contentPadding = PaddingValues(top = MemixSpacing.space2),
                verticalArrangement = Arrangement.spacedBy(MemixSpacing.space1),
            ) {
                items(state.rows, key = { it.id }, contentType = { "notice" }) { notice -> NoticeRow(notice, onClick = { onOpen(notice) }) }
            }
        }
    }
}

@Composable
private fun NoticeRow(notice: NoticeSummary, onClick: () -> Unit) {
    // "Apache-2.0 · 1.9.0": names and versions are licensed data and are never translated.
    val meta = if (notice.version == null) notice.licenseName else stringResource(Res.string.credits_license_name, notice.licenseName, notice.version.orEmpty())
    val interactionSource = remember { MutableInteractionSource() }
    val container = pressedColor(interactionSource, MemixColors.surfaceRaised.copy(alpha = 0f), MemixColors.surfaceRaised)
    Row(
        Modifier
            .fillMaxWidth()
            // The pressed fill and the focus ring stay whole at the screen edge; the text keeps its `space-4` margin.
            .padding(horizontal = MemixSpacing.space2)
            .focusRing(interactionSource, MemixShapes.radiusMd)
            .clip(MemixShapes.radiusMd)
            .drawBehind { drawRect(container.value) }
            .clickable(interactionSource, indication = null, role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = MemixSize.touchTarget)
            .padding(horizontal = MemixSpacing.space2, vertical = MemixSpacing.space2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space3),
    ) {
        Column(Modifier.weight(1f)) {
            Text(notice.name, MemixTheme.type.bodyStrong)
            Text(meta, MemixTheme.type.label, color = MemixColors.textSecondary)
        }
        Icon(MemixIcons.ChevronRight, contentDescription = null, tint = MemixColors.textSecondary, size = MemixSize.iconMedium)
    }
}

/** One font's or library's license text: the name, the copyright lines, then the license, selectable, wrapped and scrolling. */
@Composable
fun LicenseTextScreen(state: LicenseTextUiState, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().background(MemixColors.canvas).windowInsetsPadding(WindowInsets.safeDrawing)) {
        CreditsTopBar(state.text?.name.orEmpty(), onBack)
        val text = state.text ?: return@Column
        SelectionContainer(Modifier.weight(1f)) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = MemixSpacing.space4, vertical = MemixSpacing.space2)) {
                if (text.copyright.isNotBlank()) Text(text.copyright, MemixTheme.type.body, Modifier.padding(bottom = MemixSpacing.space4))
                Text(text.licenseText, MemixTheme.type.body)
            }
        }
    }
}
