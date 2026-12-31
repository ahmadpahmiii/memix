package app.memix.feature.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import app.memix.core.designsystem.Icon
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixIcons
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.IconButton
import app.memix.core.domain.hub.HUB_COMMENT_LENGTH
import app.memix.core.domain.hub.HubComment
import app.memix.core.domain.hub.HubCommentText
import app.memix.core.ui.appLanguageCode
import app.memix.core.ui.person.Avatar
import kotlinx.coroutines.flow.drop
import memix.feature.hub.generated.resources.Res
import memix.feature.hub.generated.resources.hub_comment_as
import memix.feature.hub.generated.resources.hub_comment_contact
import memix.feature.hub.generated.resources.hub_comment_field
import memix.feature.hub.generated.resources.hub_comment_more_a11y
import memix.feature.hub.generated.resources.hub_comment_note
import memix.feature.hub.generated.resources.hub_comment_send
import memix.feature.hub.generated.resources.hub_comment_waiting
import memix.feature.hub.generated.resources.hub_comments
import memix.feature.hub.generated.resources.hub_comments_failed
import memix.feature.hub.generated.resources.hub_comments_none
import memix.feature.hub.generated.resources.hub_post_sending
import memix.feature.hub.generated.resources.hub_replies
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource

private const val FIELD_MAX_LINES = 4

/** What a comment says, in the reader's language when it is one of the ready-made replies. */
@Composable
internal fun wordsOf(comment: HubComment): String = comment.words ?: stringArrayResource(Res.array.hub_replies).getOrElse(comment.ready ?: -1) { "" }

/** "Comments" of a post (spec L-74 → Comments): the ready-made replies, the field for one's own words, then what people said, newest first. */
internal fun LazyListScope.comments(talk: HubTalkUiState, isMyMeme: Boolean, onIntent: (HubPostIntent) -> Unit) {
    val comments = talk.comments
    item(key = "comments") {
        SectionTitle(
            Res.string.hub_comments,
            when {
                comments == null -> Res.string.hub_comments_failed
                comments.isEmpty() -> Res.string.hub_comments_none
                else -> null
            },
        )
    }
    item(key = "say") { SaySomething(talk, onIntent) }
    items(comments.orEmpty(), key = { it.comment.id }, contentType = { "comment" }) { row ->
        CommentRow(row) { onIntent(HubPostIntent.Do(HubAction.More(HubSubject.Said(row.comment), row.isMine, canDelete = row.isMine || isMyMeme))) }
    }
}

@Composable
private fun SaySomething(talk: HubTalkUiState, onIntent: (HubPostIntent) -> Unit) {
    val language = appLanguageCode()
    Column(verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3)) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = MemixSpacing.space4), horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
            stringArrayResource(Res.array.hub_replies).forEachIndexed { number, reply ->
                Button(reply, { onIntent(HubPostIntent.Comment(HubCommentText.Ready(number), language)) }, singleLineLabel = true)
            }
        }
        Column(Modifier.padding(horizontal = MemixSpacing.space4), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2)) {
            OwnWords(talk, onIntent) { onIntent(HubPostIntent.Comment(HubCommentText.Words(it), language)) }
        }
    }
}

@Composable
private fun OwnWords(talk: HubTalkUiState, onIntent: (HubPostIntent) -> Unit, onSend: (String) -> Unit) {
    val field = rememberTextFieldState()
    var emptiedAfter by remember { mutableIntStateOf(talk.sentCount) }
    LaunchedEffect(talk.sentCount) {
        if (talk.sentCount == emptiedAfter) return@LaunchedEffect
        emptiedAfter = talk.sentCount
        field.clearText()
    }
    LaunchedEffect(field) { snapshotFlow { field.text.toString() }.drop(1).collect { onIntent(HubPostIntent.CommentEdited) } }
    val label = stringResource(Res.string.hub_comment_field)
    BasicTextField(
        state = field,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = MemixSize.touchTarget)
            .clip(MemixShapes.radiusMd)
            .background(MemixColors.surfaceRaised)
            .semantics { contentDescription = label },
        enabled = !talk.sending,
        inputTransformation = InputTransformation {
            val text = asCharSequence().toString()
            val limited = text.firstCharacters(HUB_COMMENT_LENGTH)
            if (limited != text) replace(0, length, limited)
        },
        textStyle = MemixTheme.type.body.copy(color = if (talk.sending) MemixColors.textSecondary else MemixColors.text),
        cursorBrush = SolidColor(MemixColors.text),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = FIELD_MAX_LINES),
        decorator = { inner ->
            Box(Modifier.padding(MemixSpacing.space3), contentAlignment = Alignment.CenterStart) {
                if (field.text.isEmpty()) Text(label, MemixTheme.type.body, color = MemixColors.textSecondary)
                inner()
            }
        },
    )
    if (talk.hasContact) Text(stringResource(Res.string.hub_comment_contact), MemixTheme.type.body, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    // At large font the button goes under the line.
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.padding(end = MemixSpacing.space3).weight(1f, fill = false)) {
            talk.name?.let { Text(stringResource(Res.string.hub_comment_as, nameOf(it, talk.person)), MemixTheme.type.label, color = MemixColors.textSecondary) }
            Text(stringResource(Res.string.hub_comment_note), MemixTheme.type.label, color = MemixColors.textSecondary)
        }
        Button(stringResource(if (talk.sending) Res.string.hub_post_sending else Res.string.hub_comment_send), { onSend(field.text.toString()) }, busy = talk.sending)
    }
}

/** The first [count] characters without cutting a letter made of two code units in half. */
private fun String.firstCharacters(count: Int): String = when {
    length <= count -> this
    this[count - 1].isHighSurrogate() -> take(count - 1)
    else -> take(count)
}

@Composable
private fun CommentRow(row: HubCommentUi, onMore: () -> Unit) {
    val name = nameOf(row.comment.name, row.comment.person)
    Row(
        Modifier.fillMaxWidth().padding(start = MemixSpacing.space4, end = MemixSpacing.space1),
        horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space3),
        verticalAlignment = Alignment.Top,
    ) {
        Avatar(name, row.comment.person?.photoUrl, Modifier.padding(top = MemixSpacing.space2))
        Column(Modifier.weight(1f).padding(vertical = MemixSpacing.space2).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(MemixSpacing.space1)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space2), itemVerticalAlignment = Alignment.CenterVertically) {
                Text(name, MemixTheme.type.bodyStrong)
                Text(timeOf(row.time), MemixTheme.type.label, color = MemixColors.textSecondary)
            }
            Text(wordsOf(row.comment), MemixTheme.type.body)
            if (row.isWaiting) Text(stringResource(Res.string.hub_comment_waiting), MemixTheme.type.label, color = MemixColors.textSecondary)
        }
        IconButton(MemixIcons.More, stringResource(Res.string.hub_comment_more_a11y, name), onMore, tint = MemixColors.textSecondary)
    }
}
