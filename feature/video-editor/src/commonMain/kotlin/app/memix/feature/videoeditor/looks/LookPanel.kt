package app.memix.feature.videoeditor.looks

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.ToolPanel
import app.memix.core.domain.image.autoAdjust
import app.memix.core.domain.project.EditPhotoTab
import app.memix.core.domain.project.changedTabs
import app.memix.core.model.project.ImageAdjust
import app.memix.core.model.project.ImageEdit
import app.memix.core.model.project.ImportedLook
import app.memix.core.ui.look.AdjustTools
import app.memix.core.ui.look.ColorMixTools
import app.memix.core.ui.look.ColorTabs
import app.memix.core.ui.look.CompareButton
import app.memix.core.ui.look.CurveTools
import app.memix.core.ui.look.FilterThumbnails
import app.memix.core.ui.look.FiltersStrip
import app.memix.core.ui.look.WheelTools
import app.memix.feature.videoeditor.LookUi
import app.memix.feature.videoeditor.VideoEditorIntent
import kotlinx.collections.immutable.ImmutableList
import memix.core.ui.generated.resources.Res as UiRes
import memix.core.ui.generated.resources.edit_photo_reset
import memix.core.ui.generated.resources.panel_done
import memix.feature.video_editor.generated.resources.Res
import memix.feature.video_editor.generated.resources.filters_mixed_hint
import memix.feature.video_editor.generated.resources.filters_scope_all
import memix.feature.video_editor.generated.resources.filters_title_all
import memix.feature.video_editor.generated.resources.tool_filters
import org.jetbrains.compose.resources.stringResource

/**
 * The Color panel (specs docs/ux/specs/P4-07-video-filters-addendum.md → The panel, L-19-color.md): Filters, Adjust, Color mix, Curve and
 * Wheels under the title, the photo editor's tools (`:core:ui`), with hold to compare and Reset in the header. A ToolPanel over the timeline
 * and tool bar, shown while [panel] isn't null; the tabs stay pinned unless they would take more than 40% of the panel (the 360 x 640 phone),
 * where they scroll with the content. The line under the title says the scope. A tile is one undo step; the tools move the picture live and commit on
 * release. [tiles] are made from [LookUi.frame].
 */
@Composable
internal fun LookPanel(panel: LookUi?, imported: ImmutableList<ImportedLook>, tiles: FilterThumbnails, onAddLook: () -> Unit, onIntent: (VideoEditorIntent) -> Unit, modifier: Modifier = Modifier) {
    // The last values stay on screen while the panel slides away.
    val held = remember { arrayOfNulls<LookUi>(1) }
    if (panel != null) held[0] = panel
    val shown = panel ?: held[0]
    val frame = panel?.frame
    LaunchedEffect(frame?.key, imported) { if (frame != null) tiles.showPicture(frame.key, frame.picture, frame.geometry, imported) }
    LaunchedEffect(panel == null) { if (panel == null) tiles.release() }
    val tab = shown?.tab ?: EditPhotoTab.FILTERS
    val allClips = shown?.isAllClips == true
    // An edit shows the edited picture again, so comparing is over; so it is when the panel closes.
    var comparing by remember(shown?.adjust, shown?.filter, panel == null) { mutableStateOf(false) }
    ToolPanel(
        visible = panel != null,
        title = stringResource(Res.string.tool_filters),
        doneLabel = stringResource(UiRes.string.panel_done),
        onDone = { onIntent(VideoEditorIntent.CloseLook) },
        modifier = modifier,
        scope = if (allClips) stringResource(Res.string.filters_scope_all) else null,
        spokenTitle = stringResource(if (allClips) Res.string.filters_title_all else Res.string.tool_filters),
        headerActions = {
            CompareButton(comparing) {
                comparing = it
                onIntent(VideoEditorIntent.LookCompare(it))
            }
            Button(stringResource(UiRes.string.edit_photo_reset), { onIntent(VideoEditorIntent.LookReset) }, variant = ButtonVariant.Quiet)
        },
        pinned = {
            if (shown != null) {
                val marked = remember(shown.adjust, shown.filter) { ImageEdit(adjust = shown.adjust, filter = shown.filter).changedTabs() }
                ColorTabs(tab.ordinal, marked, { onIntent(VideoEditorIntent.LookTabSelected(EditPhotoTab.entries[it])) })
            }
        },
    ) {
        if (shown == null) return@ToolPanel
        if (shown.mixed) Text(stringResource(Res.string.filters_mixed_hint), MemixTheme.type.label, color = MemixColors.textSecondary)
        val onChange = { adjust: ImageAdjust -> onIntent(VideoEditorIntent.LookAdjustChanged(adjust)) }
        val onEnd = { onIntent(VideoEditorIntent.LookAdjustReleased) }
        when (tab) {
            EditPhotoTab.FILTERS -> FiltersStrip(
                filter = shown.filter,
                mixed = shown.mixed,
                imported = imported,
                tiles = tiles,
                onPick = { onIntent(VideoEditorIntent.LookFilterPicked(it)) },
                onAdd = onAddLook,
                onRemove = { onIntent(VideoEditorIntent.LookRemoved(it)) },
                onIntensityChange = { onIntent(VideoEditorIntent.LookIntensityChanged(it)) },
                onIntensityEnd = { onIntent(VideoEditorIntent.LookIntensityReleased) },
            )
            EditPhotoTab.ADJUST -> AdjustTools(shown.adjust, onChange, onEnd, canAuto = tiles.tileOf(null) != null, onAuto = { tiles.picturePixels()?.let { onIntent(VideoEditorIntent.LookAuto(autoAdjust(it, shown.adjust))) } })
            EditPhotoTab.COLOR_MIX -> ColorMixTools(shown.adjust, onChange, onEnd)
            EditPhotoTab.CURVE -> CurveTools(shown.adjust, onChange, onEnd)
            // Deep-fry is a photo tool and has no tab in video.
            EditPhotoTab.WHEELS, EditPhotoTab.DEEP_FRY -> WheelTools(shown.adjust, onChange, onEnd)
        }
    }
}
