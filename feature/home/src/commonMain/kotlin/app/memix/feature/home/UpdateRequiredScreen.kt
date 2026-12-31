package app.memix.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.ui.EmptyState
import memix.feature.home.generated.resources.Res
import memix.feature.home.generated.resources.update_action
import memix.feature.home.generated.resources.update_body
import memix.feature.home.generated.resources.update_title
import org.jetbrains.compose.resources.stringResource

/** Stands in the place of the tabs while this version may not be used any more (spec P6-17). The only way on is the store; Back leaves the app. */
@Composable
fun UpdateRequiredScreen(storePage: String, modifier: Modifier = Modifier) {
    val uriHandler = LocalUriHandler.current
    val title = stringResource(Res.string.update_title)
    Box(
        // Named as a pane, so TalkBack says it when it comes up over a tab.
        modifier.fillMaxSize().background(MemixColors.canvas).windowInsetsPadding(WindowInsets.safeDrawing).semantics { paneTitle = title },
        contentAlignment = Alignment.Center,
    ) {
        EmptyState(title, stringResource(Res.string.update_body), Modifier.verticalScroll(rememberScrollState())) {
            Button(
                stringResource(Res.string.update_action),
                // A phone without the store and without a browser can't open it; the screen stays as it is.
                onClick = { runCatching { uriHandler.openUri(storePage) } },
                modifier = Modifier.fillMaxWidth(),
                variant = ButtonVariant.Primary,
            )
        }
    }
}
