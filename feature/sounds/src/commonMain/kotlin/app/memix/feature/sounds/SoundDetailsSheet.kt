package app.memix.feature.sounds

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.memix.core.designsystem.Icon
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixMotion
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.focusRing
import app.memix.core.designsystem.pressedColor
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.FadingToast
import app.memix.core.designsystem.component.IconButton
import app.memix.core.designsystem.component.Sheet
import app.memix.core.designsystem.component.SoundFavoriteHeart
import app.memix.core.designsystem.component.SoundPlayDisc
import app.memix.core.designsystem.component.SoundRowLook
import app.memix.core.designsystem.component.SoundRail
import app.memix.core.designsystem.component.SoundWaveform
import app.memix.core.ui.HideRow
import app.memix.core.ui.appLanguageCode
import app.memix.core.ui.soundPositionText
import memix.core.ui.generated.resources.Res as UiRes
import memix.core.ui.generated.resources.sound_dl_downloading
import memix.core.ui.generated.resources.sound_dl_failed
import memix.core.ui.generated.resources.sound_dl_failed_storage
import memix.feature.sounds.generated.resources.Res
import memix.feature.sounds.generated.resources.sound_detail_offline_note
import memix.feature.sounds.generated.resources.mysound_rename_back_a11y
import memix.feature.sounds.generated.resources.mysound_rename_title
import memix.feature.sounds.generated.resources.sound_detail_report
import memix.feature.sounds.generated.resources.sound_license_community
import memix.feature.sounds.generated.resources.sound_report_back_a11y
import memix.feature.sounds.generated.resources.sound_detail_use
import memix.feature.sounds.generated.resources.sound_detail_not_saved_now
import memix.feature.sounds.generated.resources.sound_detail_saved
import memix.feature.sounds.generated.resources.sound_detail_unavailable_note
import memix.feature.sounds.generated.resources.sound_detail_category
import memix.feature.sounds.generated.resources.sound_detail_credit
import memix.feature.sounds.generated.resources.sound_detail_device
import memix.feature.sounds.generated.resources.sound_detail_hidden
import memix.feature.sounds.generated.resources.sound_detail_hide
import memix.feature.sounds.generated.resources.sound_detail_included
import memix.feature.sounds.generated.resources.sound_detail_license
import memix.feature.sounds.generated.resources.sound_detail_not_saved
import memix.feature.sounds.generated.resources.sound_detail_source
import memix.feature.sounds.generated.resources.sound_detail_source_a11y
import memix.feature.sounds.generated.resources.sound_license_cc0
import memix.feature.sounds.generated.resources.sound_license_cc_by
import memix.feature.sounds.generated.resources.sound_license_licensed
import memix.feature.sounds.generated.resources.sound_license_own
import memix.feature.sounds.generated.resources.sound_license_royalty_free
import memix.feature.sounds.generated.resources.sound_share_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The sound details sheet (spec P3-03): the name and heart, a player with the large waveform, and where the sound
 * comes from (credit, license, source) so a CC BY credit is always one tap away. The app places it over the bottom nav,
 * as it does the other sheets. It is always composed, so opening it animates; its content is kept while it slides out.
 *
 * The Report pane (P3-10) swaps in for the body of this sheet over 200 ms, with a back arrow in the title row; [DetailsBody]
 * is the part it replaces. "Use in a video meme" (P3-15) is the sheet's one blue action, under the body, and the Report row
 * sits under it. A My sound's Share pane (L-22) swaps in the same way.
 */
@Composable
fun SoundDetailsSheet(
    state: State<SoundsUiState>,
    clock: PlaybackClock,
    onIntent: (SoundsIntent) -> Unit,
    modifier: Modifier = Modifier,
    /** Opens the photo picker for a shared sound's picture (L-22); its result comes back as [SoundsIntent.SharePhotoPicked]. */
    onPickPhoto: () -> Unit = {},
) {
    // Each input is derived, so the sheet recomposes only when one of them changes, not on every keystroke in the search.
    val current by remember(state) { derivedStateOf { state.value.details } }
    val open = current != null
    val lastShown = remember { LastShown() }
    SideEffect { current?.let { lastShown.details = it } }
    val details = current ?: lastShown.details
    val soundId = details?.id
    val isFavorite by remember(state, soundId) { derivedStateOf { soundId != null && soundId in state.value.favoriteIds } }
    val playback by remember(state, soundId) { derivedStateOf { soundId?.let { state.value.playbackOf(it) } ?: RowPlayback.IDLE } }
    val peaks by remember(state, soundId) { derivedStateOf { soundId?.let { state.value.waveforms[it] } } }
    val look by remember(state, soundId) { derivedStateOf { soundId?.let { state.value.lookOf(it) } ?: SoundRowLook.NORMAL } }
    val downloadProgress by remember(state, soundId) { derivedStateOf { soundId?.let { state.value.downloadProgressOf(it) } } }
    val onPhone by remember(state, soundId) { derivedStateOf { soundId?.let { state.value.onPhoneOf(it) } ?: SoundOnPhone.NOT_SAVED } }
    val reportOpenNow by remember(state) { derivedStateOf { state.value.reportOpen } }
    val renameOpenNow by remember(state) { derivedStateOf { state.value.renameOpen } }
    val renameEmptyCount by remember(state) { derivedStateOf { state.value.renameEmptyCount } }
    val shareOpenNow by remember(state) { derivedStateOf { state.value.shareOpen } }
    val shareNow by remember(state) { derivedStateOf { state.value.share } }
    val canShare by remember(state) { derivedStateOf { state.value.hasCommunity } }
    val formNow by remember(state) { derivedStateOf { state.value.report } }
    val reported by remember(state, soundId) { derivedStateOf { soundId != null && soundId in state.value.reportedIds } }
    val hidden by remember(state, soundId) { derivedStateOf { soundId != null && soundId in state.value.hiddenIds } }
    val activeId by remember(state) { derivedStateOf { state.value.activeId } }
    val isPlaying by remember(state) { derivedStateOf { state.value.playingId != null } }
    val toast by remember(state) { derivedStateOf { state.value.toast.takeIf { open } } }
    // Closing empties the form and shuts the pane; the sheet keeps showing what it had while it slides out.
    SideEffect {
        if (open) {
            lastShown.reportOpen = reportOpenNow
            lastShown.renameOpen = renameOpenNow
            lastShown.shareOpen = shareOpenNow
            lastShown.share = shareNow
            lastShown.form = formNow
        }
    }
    val reportOpen = if (open) reportOpenNow else lastShown.reportOpen
    val renameOpen = if (open) renameOpenNow else lastShown.renameOpen
    val shareOpen = if (open) shareOpenNow else lastShown.shareOpen
    val pane = when {
        reportOpen -> DetailsPane.REPORT
        shareOpen -> DetailsPane.SHARE
        renameOpen -> DetailsPane.RENAME
        else -> DetailsPane.DETAILS
    }
    val form = if (open) formNow else lastShown.form
    val share = if (open) shareNow else lastShown.share
    val language = appLanguageCode()
    val name = details?.nameIn(language).orEmpty()
    // The sheet ticks only while it is up; the list behind it runs its own.
    val position = rememberPlaybackPosition(clock, activeId.takeIf { open }, isPlaying = open && isPlaying)
    val haptics = LocalHapticFeedback.current
    val titleFocus = remember { FocusRequester() }
    ReportTitleFocus(reportOpen || shareOpen, titleFocus)
    Box(modifier.fillMaxSize()) {
        Sheet(
            visible = open,
            onDismiss = { onIntent(SoundsIntent.CloseDetails) },
            title = when (pane) {
                DetailsPane.REPORT -> stringResource(Res.string.sound_detail_report)
                DetailsPane.RENAME -> stringResource(Res.string.mysound_rename_title)
                DetailsPane.SHARE -> stringResource(Res.string.sound_share_title)
                DetailsPane.DETAILS -> name
            },
            titleMaxLines = TITLE_MAX_LINES,
            titleFocus = titleFocus,
            // Back from the Report pane returns to the details first; the close button, scrim and a drag down close the sheet.
            onBack = {
                onIntent(
                    when (pane) {
                        DetailsPane.REPORT -> SoundsIntent.CloseReport
                        DetailsPane.RENAME -> SoundsIntent.CloseRename
                        DetailsPane.SHARE -> SoundsIntent.CloseShare
                        DetailsPane.DETAILS -> SoundsIntent.CloseDetails
                    },
                )
            },
            titleLeading = when (pane) {
                DetailsPane.REPORT -> {
                    { IconButton(MemixIcons.ArrowBack, stringResource(Res.string.sound_report_back_a11y), { onIntent(SoundsIntent.CloseReport) }) }
                }
                DetailsPane.RENAME -> {
                    { IconButton(MemixIcons.ArrowBack, stringResource(Res.string.mysound_rename_back_a11y), { onIntent(SoundsIntent.CloseRename) }) }
                }
                DetailsPane.SHARE -> {
                    { IconButton(MemixIcons.ArrowBack, stringResource(Res.string.sound_report_back_a11y), { onIntent(SoundsIntent.CloseShare) }) }
                }
                DetailsPane.DETAILS -> null
            },
            // A My sound has no heart: it has its own tab (spec P3-07).
            titleTrailing = details?.takeIf { pane == DetailsPane.DETAILS && it.mine == null }?.let { shown ->
                {
                    SoundFavoriteHeart(name, isFavorite, { on ->
                        if (on) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onIntent(SoundsIntent.ToggleFavorite(shown.id))
                    })
                }
            },
        ) {
            if (details != null) {
                val reportRow = remember { FocusRequester() }
                ReportFocusReturn(reportOpen, reported, reportRow)
                // A My sound has nothing to report: it is the user's own file.
                val reportEntry = if (details.mine != null) ({}) else reportEntryOf(look, reported, hidden.takeIf { details.fromCommunity }, reportRow, onIntent)
                Crossfade(
                    pane,
                    Modifier.weight(1f, fill = false),
                    animationSpec = tween(if (MemixTheme.reduceMotion) MemixMotion.durationPress else MemixMotion.durationSheet),
                    label = "details-pane",
                ) { shown ->
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space4)) {
                        when (shown) {
                            DetailsPane.REPORT -> ReportPane(name, form, onIntent)
                            DetailsPane.RENAME -> RenamePane(name, renameEmptyCount) { typed -> onIntent(SoundsIntent.SaveRename(typed)) }
                            DetailsPane.SHARE -> SharePane(details, share, onPickPhoto, onIntent) {
                                PlayerRow(details, name, playback, peaks, look, downloadProgress, position, onIntent)
                            }
                            DetailsPane.DETAILS -> {
                                DetailsBody(details, name, playback, peaks, look, downloadProgress, onPhone, position, language, onIntent, reportEntry)
                                UseInMemeButton(look, onIntent)
                                if (details.mine != null) MineActions(canShare, onIntent) else if (!reportScrollsWithContent()) reportEntry()
                            }
                        }
                    }
                }
            }
        }
        FadingToast(toast, Modifier.align(Alignment.BottomCenter).padding(MemixSpacing.space4)) { shown ->
            SoundsToastItem(shown, state.value.addedName)
        }
    }
}

// Not state: it only keeps the last details for the slide-out, and nothing reads it to draw.
private class LastShown {
    var details: SoundDetailsUi? = null
    var reportOpen = false
    var renameOpen = false
    var form = SoundReportUi()
    var shareOpen = false
    var share = SoundShareUi()
}

internal const val TITLE_MAX_LINES = 2

/** What the details sheet's body shows: the sound's facts, the Report pane (P3-10), or the Rename (P3-07) or Share pane (L-22) of a My sound. */
private enum class DetailsPane { DETAILS, REPORT, RENAME, SHARE }

@Composable
internal fun ColumnScope.DetailsBody(
    details: SoundDetailsUi,
    name: String,
    playback: RowPlayback,
    peaks: List<Float>?,
    look: SoundRowLook,
    downloadProgress: Float?,
    onPhone: SoundOnPhone,
    position: State<Long>,
    language: String,
    onIntent: (SoundsIntent) -> Unit,
    /** The Report row (P3-10). At a large font it ends the scrolling facts here; otherwise the caller puts it under the Primary. */
    reportEntry: @Composable () -> Unit,
) {
    PlayerRow(details, name, playback, peaks, look, downloadProgress, position, onIntent)
    Column(
        Modifier.weight(1f, fill = false).padding(top = MemixSpacing.space2).verticalScroll(rememberScrollState()).padding(bottom = MemixSpacing.space4),
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3),
    ) {
        if (details.mine != null) {
            // No category, license, source or Report: the user's own file (spec P3-07).
            Fact(Res.string.sound_detail_credit) { Text(mineOrigin(details.mine), MemixTheme.type.body) }
            return@Column
        }
        details.categoryName?.let { Fact(Res.string.sound_detail_category) { Text(it.inLanguage(language), MemixTheme.type.body) } }
        details.credit?.let { Fact(Res.string.sound_detail_credit) { Text(it, MemixTheme.type.body) } }
        Fact(Res.string.sound_detail_license) { Text(licenseText(details.licenseType), MemixTheme.type.body) }
        if (details.sourceUrl != null && details.sourceHost != null) {
            SourceFact(details.sourceUrl, details.sourceHost) { onIntent(SoundsIntent.SourceOpenFailed) }
        }
        Fact(Res.string.sound_detail_device) { OnPhone(onPhone, look) }
        if (reportScrollsWithContent()) reportEntry()
    }
}

/** Play, the waveform or the rail, and the time; under it, words when a download, a failure or no connection is in the way. */
@Composable
private fun ColumnScope.PlayerRow(
    details: SoundDetailsUi,
    name: String,
    playback: RowPlayback,
    peaks: List<Float>?,
    look: SoundRowLook,
    downloadProgress: Float?,
    position: State<Long>,
    onIntent: (SoundsIntent) -> Unit,
) {
    val isActive = playback != RowPlayback.IDLE
    val played = remember(isActive, position, details.durationUs) {
        { if (isActive) playedFraction(position.value, details.durationUs) else 0f }
    }
    val timeBelow = LocalDensity.current.fontScale > LARGE_FONT_SCALE
    // A download, a failure or a missing connection replaces the time with a line of words under the player (spec P3-04).
    val status = playerStatusText(look)
    val statusColor = if (look == SoundRowLook.FAILED || look == SoundRowLook.FAILED_STORAGE) MemixColors.danger else MemixColors.textSecondary
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(MemixSpacing.space3), Alignment.CenterVertically) {
        SoundPlayDisc(name, playback == RowPlayback.PLAYING, { onIntent(SoundsIntent.ToggleDetailsPlay) }, look = look, disabledReason = status, picture = rememberSoundPicture(details.id, details.pictureUrl))
        Box(Modifier.weight(1f)) {
            when {
                // The rail under the player row is the download's progress.
                look == SoundRowLook.DOWNLOADING -> SoundRail({ downloadProgress ?: 0f }, Modifier.align(Alignment.Center))
                peaks.isNullOrEmpty() -> SoundRail(played, Modifier.align(Alignment.Center))
                else -> SoundWaveform(peaks, played, large = true)
            }
        }
        if (!timeBelow && status == null) ElapsedTime(position, isActive, details.length)
    }
    when {
        status != null -> Text(
            status,
            MemixTheme.type.label,
            Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            color = statusColor,
        )
        timeBelow -> ElapsedTime(position, isActive, details.length, Modifier.align(Alignment.End))
    }
}

/**
 * The Report row, or "Reported. Thank you." once this phone has reported the sound; a sound the catalog dropped has nothing to report. Above it "Hide this sound" or its
 * way back, for a sound another person shared (L-71); [hidden] is null for any other.
 */
internal fun reportEntryOf(
    look: SoundRowLook,
    reported: Boolean,
    hidden: Boolean?,
    focus: FocusRequester,
    onIntent: (SoundsIntent) -> Unit,
): @Composable () -> Unit = {
    if (look != SoundRowLook.UNAVAILABLE) {
        Column(Modifier.fillMaxWidth()) {
            if (hidden != null) HideRow(stringResource(if (hidden) Res.string.sound_detail_hidden else Res.string.sound_detail_hide), hidden, { onIntent(SoundsIntent.ToggleHidden) })
            ReportEntry(reported, { onIntent(SoundsIntent.OpenReport) }, focus)
        }
    }
}

/** "0:01 / 0:02". Only the whole second is read in composition, so this recomposes once a second, not per tick. */
@Composable
private fun ElapsedTime(position: State<Long>, isActive: Boolean, length: String, modifier: Modifier = Modifier) {
    val elapsed by remember(isActive, position) { derivedStateOf { soundPositionText(if (isActive) position.value else 0L) } }
    Text("$elapsed / $length", MemixTheme.type.timecode, modifier, color = MemixColors.textSecondary)
}

/** A label over its value; the two read as one stop ("Credit, Sad trombone by Name, Freesound"). */
@Composable
private fun Fact(label: StringResource, value: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Text(stringResource(label), MemixTheme.type.label, color = MemixColors.textSecondary)
        value()
    }
}

/** Label and host are one 48 dp block, so the whole thing is the link; it shows a focus ring and a pressed value step. */
@Composable
private fun SourceFact(url: String, host: String, onOpenFailed: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    val description = stringResource(Res.string.sound_detail_source_a11y, host)
    val interactionSource = remember { MutableInteractionSource() }
    val background = pressedColor(interactionSource, Color.Transparent, MemixColors.surfaceRaised)
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = MemixSize.touchTarget)
            .focusRing(interactionSource, MemixShapes.radiusMd)
            .clip(MemixShapes.radiusMd)
            .drawBehind { drawRect(background.value) }
            .clickable(interactionSource, indication = null, role = Role.Button) {
                runCatching { uriHandler.openUri(url) }.onFailure { onOpenFailed() }
            }
            .semantics { contentDescription = description },
        verticalArrangement = Arrangement.Center,
    ) {
        Text(stringResource(Res.string.sound_detail_source), MemixTheme.type.label, color = MemixColors.textSecondary)
        Text(host, MemixTheme.type.body, color = MemixColors.primary)
    }
}

/**
 * "Use in a video meme" (spec P3-15): starts a new video meme with this sound. A sound that is not on the phone downloads
 * first, and the label says so and ignores taps. It is one button throughout, so screen-reader focus stays on it while the
 * label cross-fades. A sound that cannot be had offline, or was removed, has no button: the line under the player says why.
 */
@Composable
private fun UseInMemeButton(look: SoundRowLook, onIntent: (SoundsIntent) -> Unit) {
    if (look == SoundRowLook.OFFLINE_NOT_SAVED || look == SoundRowLook.UNAVAILABLE) return
    val downloading = look == SoundRowLook.DOWNLOADING
    Button(
        stringResource(if (downloading) UiRes.string.sound_dl_downloading else Res.string.sound_detail_use),
        { onIntent(SoundsIntent.UseFromDetails) },
        Modifier.fillMaxWidth(),
        variant = ButtonVariant.Primary,
        busy = downloading || look == SoundRowLook.FAILED_STORAGE,
    )
}

/** The words that replace the time while the sound can't just play; null when it plays as normal. */
@Composable
private fun playerStatusText(look: SoundRowLook): String? = when (look) {
    SoundRowLook.NORMAL -> null
    SoundRowLook.DOWNLOADING -> stringResource(UiRes.string.sound_dl_downloading)
    SoundRowLook.FAILED -> stringResource(UiRes.string.sound_dl_failed)
    SoundRowLook.FAILED_STORAGE -> stringResource(UiRes.string.sound_dl_failed_storage)
    SoundRowLook.OFFLINE_NOT_SAVED -> stringResource(Res.string.sound_detail_offline_note)
    SoundRowLook.UNAVAILABLE -> stringResource(Res.string.sound_detail_unavailable_note)
}

@Composable
private fun OnPhone(onPhone: SoundOnPhone, look: SoundRowLook) {
    val saved = onPhone != SoundOnPhone.NOT_SAVED
    val words = when {
        onPhone == SoundOnPhone.INCLUDED -> stringResource(Res.string.sound_detail_included)
        onPhone == SoundOnPhone.SAVED -> stringResource(Res.string.sound_detail_saved)
        // "Saves when you play or add it" would be untrue here: say what is in the way.
        look == SoundRowLook.FAILED_STORAGE -> stringResource(UiRes.string.sound_dl_failed_storage)
        look == SoundRowLook.OFFLINE_NOT_SAVED || look == SoundRowLook.UNAVAILABLE -> stringResource(Res.string.sound_detail_not_saved_now)
        else -> stringResource(Res.string.sound_detail_not_saved)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2), verticalAlignment = Alignment.CenterVertically) {
        if (saved) Icon(MemixIcons.Check, contentDescription = null, tint = MemixColors.success, size = MemixSize.iconSmall)
        Text(words, MemixTheme.type.body, color = if (saved) MemixColors.text else MemixColors.textSecondary)
    }
}

/** The license in one plain sentence; a type the app has no sentence for shows as the catalog spells it. */
@Composable
private fun licenseText(licenseType: String): String {
    val sentence = when (licenseType) {
        "CC0" -> Res.string.sound_license_cc0
        "CC-BY" -> Res.string.sound_license_cc_by
        "royalty-free" -> Res.string.sound_license_royalty_free
        "own" -> Res.string.sound_license_own
        "licensed" -> Res.string.sound_license_licensed
        COMMUNITY_LICENSE -> Res.string.sound_license_community
        else -> return licenseType
    }
    return stringResource(sentence)
}
