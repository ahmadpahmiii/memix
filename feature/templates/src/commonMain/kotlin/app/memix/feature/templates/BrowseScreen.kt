package app.memix.feature.templates

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.ui.EmptyState
import memix.feature.templates.generated.resources.Res
import memix.feature.templates.generated.resources.templates_browse_failed_body
import memix.feature.templates.generated.resources.templates_browse_failed_title
import memix.feature.templates.generated.resources.templates_browse_getting
import memix.feature.templates.generated.resources.templates_browse_hint
import memix.feature.templates.generated.resources.templates_browse_no_space
import memix.feature.templates.generated.resources.templates_browse_none_open
import memix.feature.templates.generated.resources.templates_browse_not_usable
import memix.feature.templates.generated.resources.templates_browse_offline
import memix.feature.templates.generated.resources.templates_browse_opening
import memix.feature.templates.generated.resources.templates_browse_title
import memix.feature.templates.generated.resources.templates_browse_use
import memix.feature.templates.generated.resources.templates_retry
import org.jetbrains.compose.resources.stringResource

/**
 * The picture search inside Memix (spec L-35): Google's page with one button of ours under it. [onBack] goes back in the page first and then leaves; [onUse] asks
 * the page for the picture that is open. [page] draws the page, which is the phone's own web view.
 */
@Composable
fun BrowseScreen(state: BrowseUiState, onIntent: (BrowseIntent) -> Unit, onBack: () -> Unit, onUse: () -> Unit, modifier: Modifier = Modifier, page: @Composable (Modifier) -> Unit) {
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = true) { onBack() }
    Column(modifier.fillMaxSize().background(MemixColors.canvas).windowInsetsPadding(WindowInsets.statusBars).imePadding()) {
        TopBar(stringResource(Res.string.templates_browse_title), onBack, maxLines = 2)
        if (state.page == BrowsePage.FAILED) {
            EmptyState(
                stringResource(Res.string.templates_browse_failed_title),
                stringResource(Res.string.templates_browse_failed_body),
                Modifier.verticalScroll(rememberScrollState()).semantics { liveRegion = LiveRegionMode.Polite },
                action = { Button(stringResource(Res.string.templates_retry), { onIntent(BrowseIntent.Retry) }, variant = ButtonVariant.Primary) },
            )
        } else {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                page(Modifier.fillMaxSize())
                // Over the page, which is a white sheet until its first picture is there.
                if (state.page == BrowsePage.OPENING) Opening()
            }
            // While you type in the page, it gets all the room the keyboard leaves.
            if (WindowInsets.ime.getBottom(LocalDensity.current) == 0) UseBar(state, onUse)
        }
    }
}

@Composable
private fun Opening() {
    Box(Modifier.fillMaxSize().background(MemixColors.canvas).padding(MemixSpacing.space4), contentAlignment = Alignment.Center) {
        Text(
            stringResource(Res.string.templates_browse_opening),
            MemixTheme.type.body,
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = MemixColors.textSecondary,
        )
    }
}

@Composable
private fun UseBar(state: BrowseUiState, onUse: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(MemixColors.canvas).navigationBarsPadding().padding(MemixSpacing.space4), verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3)) {
        Text(
            stringResource(
                when (state.message) {
                    null -> Res.string.templates_browse_hint
                    BrowseMessage.NONE_OPEN -> Res.string.templates_browse_none_open
                    BrowseMessage.OFFLINE -> Res.string.templates_browse_offline
                    BrowseMessage.NOT_USABLE -> Res.string.templates_browse_not_usable
                    BrowseMessage.NO_SPACE -> Res.string.templates_browse_no_space
                },
            ),
            MemixTheme.type.label,
            Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            color = if (state.message == null) MemixColors.textSecondary else MemixColors.text,
        )
        Button(
            stringResource(if (state.getting) Res.string.templates_browse_getting else Res.string.templates_browse_use),
            onUse,
            Modifier.fillMaxWidth(),
            variant = ButtonVariant.Primary,
            busy = state.getting,
        )
    }
}
