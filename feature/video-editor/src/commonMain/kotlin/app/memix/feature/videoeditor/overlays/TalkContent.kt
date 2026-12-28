package app.memix.feature.videoeditor.overlays

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixStroke
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.Chip
import app.memix.core.ui.formatTimecode
import app.memix.core.ui.panels.keptInViewWhen
import app.memix.core.ui.scene.SceneImageSource
import app.memix.feature.stickers.StickerTilePicture
import app.memix.feature.videoeditor.MouthTileUi
import app.memix.feature.videoeditor.TalkUi
import app.memix.feature.videoeditor.VideoEditorIntent
import app.memix.feature.videoeditor.timeline.TimelineUi
import app.memix.feature.videoeditor.timeline.nameOf
import app.memix.feature.videoeditor.timeline.spokenName
import memix.feature.video_editor.generated.resources.Res
import memix.feature.video_editor.generated.resources.mouth_beak
import memix.feature.video_editor.generated.resources.mouth_fangs
import memix.feature.video_editor.generated.resources.mouth_lips
import memix.feature.video_editor.generated.resources.mouth_muzzle
import memix.feature.video_editor.generated.resources.mouth_smile
import memix.feature.video_editor.generated.resources.mouth_teeth
import memix.feature.video_editor.generated.resources.talk_hint
import memix.feature.video_editor.generated.resources.talk_mouths
import memix.feature.video_editor.generated.resources.talk_says
import memix.feature.video_editor.generated.resources.tool_meme_sounds
import memix.feature.video_editor.generated.resources.voiceover_record
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The Talk panel (L-38, spec docs/ux/specs/L-38-make-it-talk.md): what the mouth says first (it is what a new mouth is missing), then which mouth it is. Every tap applies at once
 * and plays.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TalkContent(talk: TalkUi, timeline: TimelineUi, imageSource: SceneImageSource, onIntent: (VideoEditorIntent) -> Unit) {
    val says = stringResource(Res.string.talk_says)
    val mouths = stringResource(Res.string.talk_mouths)
    // The row opens with the chosen mouth in view, one tile before it.
    val chosenAt = with(LocalDensity.current) { (talk.mouths.indexOfFirst { it.id == talk.mouthId } - 1).coerceAtLeast(0) * (MemixSize.filterTileSize + MemixSpacing.space2).roundToPx() }
    Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3)) {
        if (talk.soundIds.isNotEmpty()) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).selectableGroup().semantics { contentDescription = says },
                horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
            ) {
                for (soundId in talk.soundIds) {
                    val name = timeline.nameOf(soundId) ?: continue
                    val startUs = timeline.item(soundId)?.startUs ?: continue
                    Chip(
                        // Its time tells two recordings apart.
                        "${spokenName(name).replaceFirstChar { it.uppercaseChar() }} · ${formatTimecode(startUs)}",
                        selected = soundId == talk.soundId,
                        onClick = { onIntent(VideoEditorIntent.TalkSoundPicked(soundId)) },
                        modifier = Modifier.keptInViewWhen(soundId == talk.soundId, margin = MemixSpacing.space4),
                    )
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
            Button(stringResource(Res.string.voiceover_record), { onIntent(VideoEditorIntent.TalkRecord) }, leadingIcon = MemixIcons.Mic)
            Button(stringResource(Res.string.tool_meme_sounds), { onIntent(VideoEditorIntent.TalkSounds) }, leadingIcon = MemixIcons.Sounds)
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState(chosenAt)).selectableGroup().semantics { contentDescription = mouths },
            horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
        ) {
            for (mouth in talk.mouths) MouthTile(mouth, mouth.id == talk.mouthId, imageSource) { onIntent(VideoEditorIntent.TalkMouthPicked(mouth.id)) }
        }
        Text(stringResource(Res.string.talk_hint), MemixTheme.type.label, color = MemixColors.textSecondary)
    }
}

// Like a transition's tile: a square picture, the name under it, a white ring when it is the one. The square is light, because some mouths are only a dark line while shut.
@Composable
private fun MouthTile(mouth: MouthTileUi, selected: Boolean, imageSource: SceneImageSource, onClick: () -> Unit) {
    val name = mouthNameOf(mouth.id)?.let { stringResource(it) }.orEmpty()
    val label = MemixTheme.type.label
    // Auto hyphens and heading line breaks keep a long name from splitting mid-word at 200% font.
    val nameStyle = remember(label) { label.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Heading) }
    Column(
        Modifier
            .width(MemixSize.filterTileSize)
            .selectable(selected, role = Role.RadioButton, onClick = { if (!selected) onClick() }),
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space1),
    ) {
        Box(
            Modifier
                .size(MemixSize.filterTileSize)
                .clip(MemixShapes.radiusMd)
                .background(MemixColors.textSecondary)
                .then(if (selected) Modifier.border(MemixStroke.strokeSelection, MemixColors.selection, MemixShapes.radiusMd) else Modifier),
        ) {
            mouth.picturePath?.let { StickerTilePicture(it, imageSource, Modifier.fillMaxSize().padding(MemixSpacing.space2)) }
        }
        Text(name, nameStyle, Modifier.fillMaxWidth(), color = MemixColors.text, textAlign = TextAlign.Center)
    }
}

private fun mouthNameOf(id: String): StringResource? = when (id) {
    "mouth-smile" -> Res.string.mouth_smile
    "mouth-lips" -> Res.string.mouth_lips
    "mouth-teeth" -> Res.string.mouth_teeth
    "mouth-fangs" -> Res.string.mouth_fangs
    "mouth-muzzle" -> Res.string.mouth_muzzle
    "mouth-beak" -> Res.string.mouth_beak
    else -> null
}
