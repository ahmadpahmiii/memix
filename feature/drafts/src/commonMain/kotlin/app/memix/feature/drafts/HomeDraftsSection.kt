package app.memix.feature.drafts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.focusRing
import app.memix.core.model.project.ProjectType
import memix.feature.drafts.generated.resources.Res
import memix.feature.drafts.generated.resources.drafts_empty_title
import memix.feature.drafts.generated.resources.drafts_see_all
import memix.feature.drafts.generated.resources.drafts_see_all_a11y
import memix.feature.drafts.generated.resources.drafts_title
import org.jetbrains.compose.resources.stringResource

private const val SHOWN = 8

/**
 * "Your drafts" on Home: the last edited ones as pictures. A tap opens a draft; See all opens the whole list. With no draft there is no row (P6-21), unless [showsWhenEmpty]:
 * while the Memes tab has the place of the Drafts tab (spec L-74 → The Memes tab), See all is the only way to the list, where a draft file is opened too.
 */
@Composable
fun HomeDraftsSection(state: DraftsUiState, onIntent: (DraftsIntent) -> Unit, onOpenDraft: (draftId: String, type: ProjectType) -> Unit, onSeeAll: () -> Unit, showsWhenEmpty: Boolean, modifier: Modifier = Modifier) {
    LifecycleEventEffect(Lifecycle.Event.ON_START) { onIntent(DraftsIntent.ShownOnHome) }
    OpenDraftWhenAsked(state.openDraftId, state.openDraftType, onOpenDraft, onIntent)
    // Nothing until the list was read once: the heading and its pictures come together.
    val rows = (state.list as? DraftsList.Loaded ?: return).rows
    if (rows.isEmpty() && !showsWhenEmpty) return
    Column(modifier.fillMaxWidth().padding(top = MemixSpacing.space6)) {
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = MemixSpacing.space4).defaultMinSize(minHeight = MemixSize.touchTarget),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.Center,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(Res.string.drafts_title), MemixTheme.type.title, Modifier.semantics { heading() })
            val spoken = stringResource(Res.string.drafts_see_all_a11y)
            Button(stringResource(Res.string.drafts_see_all), onSeeAll, Modifier.semantics { contentDescription = spoken }, variant = ButtonVariant.Quiet)
        }
        if (rows.isEmpty()) {
            Text(stringResource(Res.string.drafts_empty_title), MemixTheme.type.body, Modifier.padding(horizontal = MemixSpacing.space4), color = MemixColors.textSecondary)
        } else {
            val scroll = key(state.homeDraftGeneration) { rememberScrollState() }
            Row(Modifier.horizontalScroll(scroll).padding(horizontal = MemixSpacing.space4), horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space3)) {
                rows.take(SHOWN).forEach { row -> key(row.id) { HomeDraft(row, state.thumbnails) { onIntent(DraftsIntent.Open(row.id)) } } }
            }
        }
    }
}

@Composable
private fun HomeDraft(row: DraftRowUi, thumbnails: DraftThumbnailImages, onOpen: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val name = row.name.ifEmpty { untitledName(row.type) }
    Box(
        Modifier
            .focusRing(interactionSource, MemixShapes.radiusSm)
            .clickable(interactionSource, indication = null, role = Role.Button, onClick = onOpen)
            .semantics { contentDescription = name },
    ) { DraftThumbnail(row.thumbnailPath, row.type, thumbnails) }
}
