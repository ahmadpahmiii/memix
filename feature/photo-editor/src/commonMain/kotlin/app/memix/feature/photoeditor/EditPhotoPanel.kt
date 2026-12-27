package app.memix.feature.photoeditor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.Slider
import app.memix.core.designsystem.component.ToolPanel
import app.memix.core.domain.image.autoAdjust
import app.memix.core.domain.project.EditPhotoTab
import app.memix.core.domain.project.changedTabs
import app.memix.core.ui.look.AdjustTools
import app.memix.core.ui.look.ColorMixTools
import app.memix.core.ui.look.ColorTabs
import app.memix.core.ui.look.CompareButton
import app.memix.core.ui.look.CurveTools
import app.memix.core.ui.look.WheelTools
import app.memix.core.ui.look.FilterThumbnails
import app.memix.core.ui.look.FiltersStrip
import app.memix.core.ui.look.percentText
import app.memix.core.model.project.FilterRef
import app.memix.core.model.project.ImageAdjust
import app.memix.core.model.project.ImageEdit
import app.memix.core.model.project.ImportedLook
import memix.core.ui.generated.resources.edit_photo_reset
import memix.core.ui.generated.resources.panel_done
import memix.feature.photo_editor.generated.resources.Res
import memix.feature.photo_editor.generated.resources.deep_fry_amount
import memix.feature.photo_editor.generated.resources.deep_fry_hint
import memix.feature.photo_editor.generated.resources.edit_photo_hidden
import memix.feature.photo_editor.generated.resources.edit_photo_tab_deep_fry
import memix.feature.photo_editor.generated.resources.edit_photo_title
import org.jetbrains.compose.resources.stringResource
import memix.core.ui.generated.resources.Res as UiRes

/**
 * The Edit photo panel (specs docs/ux/specs/P2-04-image-tools.md → The Edit photo panel, L-19-color.md): the video editor's color tabs and
 * Deep-fry on the selected image layer. Hold the compare button to see the picture without them. Reset acts on the open tab. A slider moves the picture live through [live] (read in the draw phase) and commits one step on
 * release; a filter tile commits at once. The tab isn't kept: it opens on Filters.
 */
@Composable
internal fun EditPhotoPanel(state: PhotoEditorUiState, live: PhotoLive, thumbnails: FilterThumbnails, maxHeight: Dp, onAddLook: () -> Unit, onIntent: (PhotoEditorIntent) -> Unit, modifier: Modifier = Modifier, initialTab: EditPhotoTab = EditPhotoTab.FILTERS) {
    val layer = state.selectedLayer?.takeIf { it.kind == LayerKind.IMAGE }
    val visible = state.panel == PhotoPanel.EDIT_PHOTO && layer != null
    var tab by remember { mutableStateOf(initialTab) }
    var comparing by remember { mutableStateOf(false) }
    fun endCompare() {
        if (!comparing) return
        comparing = false
        live.clearEdit()
    }
    // Anything the panel does ends a compare a screen reader left on.
    val act = { intent: PhotoEditorIntent ->
        endCompare()
        onIntent(intent)
    }
    LaunchedEffect(layer?.id) { endCompare() }
    LaunchedEffect(visible) {
        if (!visible) {
            endCompare()
            tab = initialTab
            thumbnails.release()
        }
    }
    ToolPanel(
        visible,
        stringResource(Res.string.edit_photo_title),
        stringResource(UiRes.string.panel_done),
        { act(PhotoEditorIntent.ClosePanel) },
        modifier,
        contentMaxHeight = maxHeight,
        headerActions = {
            CompareButton(comparing) { before ->
                comparing = before
                val saved = layer?.edit
                if (before && saved != null) live.setEdit(layer.id, saved.copy(adjust = ImageAdjust(), filter = null, deepFry = 0f)) else live.clearEdit()
            }
            Button(stringResource(UiRes.string.edit_photo_reset), { act(PhotoEditorIntent.ResetEditTab(tab)) }, variant = ButtonVariant.Quiet)
        },
    ) {
        if (layer != null) {
            val edit = live.editOverride()?.takeIf { it.first == layer.id && !comparing }?.second ?: layer.edit ?: ImageEdit.NONE
            if (layer.hidden) Text(stringResource(Res.string.edit_photo_hidden), MemixTheme.type.label, color = MemixColors.textSecondary)
            ColorTabs(tab.ordinal, remember(edit) { edit.changedTabs() }, { tab = EditPhotoTab.entries[it] }, extra = listOf(stringResource(Res.string.edit_photo_tab_deep_fry)))
            // The tiles are made from the picture with its geometry; a crop or turn made it different, so they start again. Auto reads the first one.
            val geometry = edit.copy(adjust = ImageAdjust(), filter = null, deepFry = 0f)
            LaunchedEffect(layer.path, geometry, state.importedLooks) {
                val path = layer.path
                val size = layer.pictureSize
                if (path != null && size != null) thumbnails.show(path, size, geometry, state.importedLooks)
            }
            val onMove = { moved: ImageEdit ->
                comparing = false
                live.setEdit(layer.id, moved)
            }
            val onChange = { adjust: ImageAdjust -> onMove(edit.copy(adjust = adjust)) }
            // While comparing, the live edit is the picture without its colors: a finger that lets go of a slider then must not save that.
            val released = { if (comparing) null else live.releaseEdit() }
            val onEnd = { released()?.let { act(PhotoEditorIntent.SetAdjust(it.adjust)) } ?: Unit }
            when (tab) {
                EditPhotoTab.FILTERS -> FiltersTab(edit, state.importedLooks, thumbnails, onMove, released, onAddLook, act)
                EditPhotoTab.ADJUST -> AdjustTools(edit.adjust, onChange, onEnd, canAuto = thumbnails.tileOf(null) != null, onAuto = { thumbnails.picturePixels()?.let { act(PhotoEditorIntent.SetAdjust(autoAdjust(it, edit.adjust), isAuto = true)) } })
                EditPhotoTab.COLOR_MIX -> ColorMixTools(edit.adjust, onChange, onEnd)
                EditPhotoTab.CURVE -> CurveTools(edit.adjust, onChange, onEnd)
                EditPhotoTab.WHEELS -> WheelTools(edit.adjust, onChange, onEnd)
                EditPhotoTab.DEEP_FRY -> DeepFryTab(edit, onMove, released, act)
            }
        }
    }
}

@Composable
private fun FiltersTab(edit: ImageEdit, imported: List<ImportedLook>, thumbnails: FilterThumbnails, onMove: (ImageEdit) -> Unit, released: () -> ImageEdit?, onAddLook: () -> Unit, onIntent: (PhotoEditorIntent) -> Unit) {
    val filter = edit.filter
    FiltersStrip(
        filter = filter,
        mixed = false,
        imported = imported,
        tiles = thumbnails,
        onPick = { onIntent(PhotoEditorIntent.SetFilter(it)) },
        onAdd = onAddLook,
        onRemove = { onIntent(PhotoEditorIntent.LookRemoved(it)) },
        onIntensityChange = { if (filter != null) onMove(edit.copy(filter = FilterRef(filter.id, it))) },
        onIntensityEnd = { released()?.filter?.let { onIntent(PhotoEditorIntent.SetFilterIntensity(it.intensity)) } },
    )
}

@Composable
private fun DeepFryTab(edit: ImageEdit, onMove: (ImageEdit) -> Unit, released: () -> ImageEdit?, onIntent: (PhotoEditorIntent) -> Unit) {
    Slider(
        label = stringResource(Res.string.deep_fry_amount),
        value = edit.deepFry,
        onValueChange = { onMove(edit.copy(deepFry = it)) },
        valueText = percentText(edit.deepFry),
        defaultValue = 0f,
        step = SLIDER_STEP,
        onValueChangeFinished = { released()?.let { onIntent(PhotoEditorIntent.SetDeepFry(it.deepFry)) } },
    )
    Text(stringResource(Res.string.deep_fry_hint), MemixTheme.type.label, color = MemixColors.textSecondary)
}

private const val SLIDER_STEP = 0.1f
