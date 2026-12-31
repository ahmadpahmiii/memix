package app.memix.feature.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import app.memix.core.designsystem.Icon
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.FadingToast
import app.memix.core.designsystem.component.Sheet
import app.memix.core.designsystem.component.Toast
import app.memix.core.designsystem.component.ToastAction
import app.memix.core.designsystem.focusRing
import app.memix.core.designsystem.pressedColor
import app.memix.core.domain.hub.HubReaction
import app.memix.core.domain.hub.HubReportReason
import app.memix.core.ui.AgeQuestion
import memix.feature.hub.generated.resources.Res
import memix.feature.hub.generated.resources.hub_age_body
import memix.feature.hub.generated.resources.hub_age_title
import memix.feature.hub.generated.resources.hub_blocked
import memix.feature.hub.generated.resources.hub_comment_deleted
import memix.feature.hub.generated.resources.hub_comment_hidden
import memix.feature.hub.generated.resources.hub_comment_limit
import memix.feature.hub.generated.resources.hub_comment_reported
import memix.feature.hub.generated.resources.hub_comment_waiting_toast
import memix.feature.hub.generated.resources.hub_failed
import memix.feature.hub.generated.resources.hub_hidden
import memix.feature.hub.generated.resources.hub_menu_block
import memix.feature.hub.generated.resources.hub_menu_comment_title
import memix.feature.hub.generated.resources.hub_menu_delete_comment
import memix.feature.hub.generated.resources.hub_menu_hide
import memix.feature.hub.generated.resources.hub_menu_hide_comment
import memix.feature.hub.generated.resources.hub_menu_mine
import memix.feature.hub.generated.resources.hub_menu_report
import memix.feature.hub.generated.resources.hub_menu_report_comment
import memix.feature.hub.generated.resources.hub_menu_title
import memix.feature.hub.generated.resources.hub_no_space
import memix.feature.hub.generated.resources.hub_offline
import memix.feature.hub.generated.resources.hub_person_reported
import memix.feature.hub.generated.resources.hub_post_sending
import memix.feature.hub.generated.resources.hub_react_title
import memix.feature.hub.generated.resources.hub_report_child
import memix.feature.hub.generated.resources.hub_report_hate
import memix.feature.hub.generated.resources.hub_report_info
import memix.feature.hub.generated.resources.hub_report_me
import memix.feature.hub.generated.resources.hub_report_other
import memix.feature.hub.generated.resources.hub_report_person
import memix.feature.hub.generated.resources.hub_report_rights
import memix.feature.hub.generated.resources.hub_report_sexual
import memix.feature.hub.generated.resources.hub_report_title
import memix.feature.hub.generated.resources.hub_reported
import memix.feature.hub.generated.resources.hub_too_young
import memix.feature.hub.generated.resources.hub_undo
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The sheets of [HubActions], over a screen of the hub. Put `coveredByModal` on what they cover while [HubActionsUiState.sheet] is there. */
@Composable
fun BoxScope.HubSheets(state: HubActionsUiState, onAction: (HubAction) -> Unit, onOpenMine: () -> Unit) {
    // What was up stays drawn while its sheet slides away.
    var last by remember { mutableStateOf<HubSheet?>(null) }
    SideEffect { state.sheet?.let { last = it } }
    val close = { onAction(HubAction.CloseSheet) }

    val react = (state.sheet ?: last) as? HubSheet.React
    Sheet(state.sheet is HubSheet.React, close, stringResource(Res.string.hub_react_title)) {
        SheetRows {
            react?.let { sheet -> HubReaction.entries.forEach { kind -> ActionRow(kind.icon(filled = false), kind.label()) { onAction(HubAction.React(sheet.post, kind)) } } }
        }
    }

    val menu = (state.sheet ?: last) as? HubSheet.Menu
    val said = menu?.subject as? HubSubject.Said
    Sheet(state.sheet is HubSheet.Menu, close, stringResource(if (said == null) Res.string.hub_menu_title else Res.string.hub_menu_comment_title)) {
        SheetRows {
            if (menu == null) return@SheetRows
            if (said != null && menu.canDelete) ActionRow(MemixIcons.Delete, Res.string.hub_menu_delete_comment) { onAction(HubAction.DeleteComment(said.comment)) }
            if (menu.isMine) {
                ActionRow(MemixIcons.Photo, Res.string.hub_menu_mine) {
                    close()
                    onOpenMine()
                }
            } else {
                ActionRow(MemixIcons.Flag, if (said == null) Res.string.hub_menu_report else Res.string.hub_menu_report_comment) { onAction(HubAction.AskReport(menu.subject)) }
                ActionRow(MemixIcons.EyeOff, if (said == null) Res.string.hub_menu_hide else Res.string.hub_menu_hide_comment) { onAction(HubAction.Hide(menu.subject)) }
                ActionRow(MemixIcons.Close, Res.string.hub_menu_block) { onAction(HubAction.Block(menu.subject)) }
            }
        }
    }

    val report = (state.sheet ?: last) as? HubSheet.Report
    Sheet(state.sheet is HubSheet.Report, close, stringResource(Res.string.hub_report_title)) {
        SheetRows {
            report?.let { sheet ->
                HubReportReason.entries.forEach { reason -> ActionRow(null, reason.label(), enabled = !sheet.sending) { onAction(HubAction.Report(sheet.subject, reason)) } }
                if (sheet.subject.person != null) ActionRow(null, Res.string.hub_report_person, enabled = !sheet.sending) { onAction(HubAction.ReportPerson(sheet.subject)) }
                Text(
                    stringResource(if (sheet.sending) Res.string.hub_post_sending else Res.string.hub_report_info),
                    MemixTheme.type.label,
                    Modifier.padding(top = MemixSpacing.space2),
                    color = MemixColors.textSecondary,
                )
            }
        }
    }

    val age = (state.sheet ?: last) as? HubSheet.Age
    Sheet(state.sheet is HubSheet.Age, close, stringResource(Res.string.hub_age_title), Modifier.imePadding()) {
        SheetRows { if (age != null) AgeQuestion(stringResource(Res.string.hub_age_body), age.wrong) { onAction(HubAction.BirthYear(it)) } }
    }
}

/** The message of [HubActions]. [modifier] places it above what is at the bottom of the screen. */
@Composable
fun HubToastHost(toast: HubToast?, modifier: Modifier = Modifier, onUndo: () -> Unit = {}) {
    FadingToast(toast, modifier.padding(MemixSpacing.space4)) { shown ->
        val undo = ToastAction(stringResource(Res.string.hub_undo), onUndo).takeIf { shown == HubToast.HIDDEN || shown == HubToast.COMMENT_HIDDEN || shown == HubToast.BLOCKED }
        Toast(stringResource(shown.text()), action = undo)
    }
}

private fun HubToast.text(): StringResource = when (this) {
    HubToast.REPORTED -> Res.string.hub_reported
    HubToast.HIDDEN -> Res.string.hub_hidden
    HubToast.BLOCKED -> Res.string.hub_blocked
    HubToast.OFFLINE -> Res.string.hub_offline
    HubToast.FAILED -> Res.string.hub_failed
    HubToast.NO_SPACE -> Res.string.hub_no_space
    HubToast.TOO_YOUNG -> Res.string.hub_too_young
    HubToast.COMMENT_WAITING -> Res.string.hub_comment_waiting_toast
    HubToast.COMMENT_LIMIT -> Res.string.hub_comment_limit
    HubToast.COMMENT_DELETED -> Res.string.hub_comment_deleted
    HubToast.COMMENT_REPORTED -> Res.string.hub_comment_reported
    HubToast.COMMENT_HIDDEN -> Res.string.hub_comment_hidden
    HubToast.PERSON_REPORTED -> Res.string.hub_person_reported
}

private fun HubReportReason.label(): StringResource = when (this) {
    HubReportReason.SEXUAL -> Res.string.hub_report_sexual
    HubReportReason.CHILD -> Res.string.hub_report_child
    HubReportReason.ME -> Res.string.hub_report_me
    HubReportReason.HATE -> Res.string.hub_report_hate
    HubReportReason.RIGHTS -> Res.string.hub_report_rights
    HubReportReason.OTHER -> Res.string.hub_report_other
}

@Composable
private fun ColumnScope.SheetRows(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2), content = content)

@Composable
private fun ActionRow(icon: DrawableResource?, label: StringResource, enabled: Boolean = true, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val container by pressedColor(interactionSource, MemixColors.surfaceRaised, MemixColors.hairline)
    Row(
        Modifier
            .fillMaxWidth()
            .focusRing(interactionSource, MemixShapes.radiusMd)
            .defaultMinSize(minHeight = MemixSize.navRowHeight)
            .clip(MemixShapes.radiusMd)
            .background(container)
            .clickable(interactionSource, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = MemixSpacing.space4, vertical = MemixSpacing.space2),
        horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = MemixColors.textSecondary)
        Text(stringResource(label), MemixTheme.type.bodyStrong, color = if (enabled) MemixColors.text else MemixColors.textMuted)
    }
}
