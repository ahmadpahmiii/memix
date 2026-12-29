package app.memix.core.ui.look

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.component.Tabs
import app.memix.core.model.project.EffectCatalog
import app.memix.core.model.project.EffectTab
import app.memix.core.ui.panels.bleedPastPanelPadding
import memix.core.ui.generated.resources.Res
import memix.core.ui.generated.resources.filters_none
import org.jetbrains.compose.resources.stringResource

/** The tabs of the effects a photo can have (L-62), in the video sheet's order. */
val stillEffectTabs: List<EffectTab> = EffectTab.entries.filter { tab -> EffectCatalog.forStills.any { it.tab == tab } }

/** The effects a photo can have, tab by tab: None and the [tab]'s effects as tiles of the user's picture ([tiles]); effect [selectedId] is on (null: none). */
@Composable
fun EffectsStrip(selectedId: String?, tab: EffectTab, onTab: (EffectTab) -> Unit, tiles: FilterThumbnails, onPick: (String?) -> Unit) {
    Tabs(stillEffectTabs.map { stringResource(effectTabNameOf(it)) }, stillEffectTabs.indexOf(tab), { onTab(stillEffectTabs[it]) })
    val ids = listOf<String?>(null) + EffectCatalog.forStills.filter { it.tab == tab }.map { it.id }
    val listState = rememberLazyListState()
    // The selected tile scrolls into view when its tab opens (and after an undo brings another one back).
    LaunchedEffect(tab, selectedId) { listState.animateScrollToItem(ids.indexOf(selectedId).coerceAtLeast(0)) }
    LazyRow(
        Modifier.fillMaxWidth().bleedPastPanelPadding().selectableGroup(),
        state = listState,
        contentPadding = PaddingValues(horizontal = MemixSpacing.space4),
        horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
    ) {
        items(ids, key = { it ?: "none" }) { id ->
            val name = stringResource(id?.let(::effectNameOf) ?: Res.string.filters_none)
            FilterTile(name, tiles.effectTileOf(id), selected = selectedId == id, position = "${ids.indexOf(id) + 1} / ${ids.size}") { onPick(id) }
        }
    }
}
