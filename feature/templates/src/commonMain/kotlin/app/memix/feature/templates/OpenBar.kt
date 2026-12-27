package app.memix.feature.templates

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixStroke
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.component.Button
import app.memix.core.designsystem.component.ButtonVariant
import app.memix.core.designsystem.component.ProgressBar
import memix.feature.templates.generated.resources.Res
import memix.feature.templates.generated.resources.a11y_template_ready
import memix.feature.templates.generated.resources.templates_assets_failed
import memix.feature.templates.generated.resources.templates_getting
import memix.feature.templates.generated.resources.templates_open_editor
import org.jetbrains.compose.resources.stringResource

/**
 * The pinned bottom bar (spec P4-05 → Open in editor): the one blue button. While the template's files are on their way and every clip slot is
 * filled it takes the busy look with the real percent and a bar under it, and turns blue by itself when they are in; after a failed download a
 * line above it says so and a tap tries again. [onClick] is also called while the files are offline, when the screen explains with a toast.
 */
@Composable
internal fun OpenBar(button: OpenButtonUi, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val hairline = MemixColors.hairline
    val strokePx = with(LocalDensity.current) { MemixStroke.strokeHairline.toPx() }
    Column(
        modifier
            .fillMaxWidth()
            .background(MemixColors.canvas)
            .drawBehind { drawLine(hairline, Offset(0f, strokePx / 2), Offset(size.width, strokePx / 2), strokePx) }
            .navigationBarsPadding()
            .padding(MemixSpacing.space4),
        verticalArrangement = Arrangement.spacedBy(MemixSpacing.space2),
    ) {
        if (button.failedLine) {
            Text(
                stringResource(Res.string.templates_assets_failed),
                MemixTheme.type.label,
                Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                color = MemixColors.textSecondary,
            )
        }
        val busy = button.look != OpenButtonLook.READY
        val label = if (button.look == OpenButtonLook.GETTING) stringResource(Res.string.templates_getting, button.percent) else stringResource(Res.string.templates_open_editor)
        // Once the files finish while the bar showed their progress, TalkBack hears "Template ready" with the button.
        var sawGetting by remember { mutableStateOf(false) }
        LaunchedEffect(button.look) { if (button.look == OpenButtonLook.GETTING) sawGetting = true }
        val ready = stringResource(Res.string.a11y_template_ready)
        val announceReady = sawGetting && button.look == OpenButtonLook.READY
        Box(
            Modifier.semantics(mergeDescendants = true) {
                if (announceReady) {
                    liveRegion = LiveRegionMode.Polite
                    stateDescription = ready
                }
            },
        ) {
            Button(label, onClick, Modifier.fillMaxWidth(), variant = ButtonVariant.Primary, busy = busy)
        }
        if (button.look == OpenButtonLook.GETTING) ProgressBar(button.percent / PERCENT, stateDescription = "${button.percent}%")
    }
}

private const val PERCENT = 100f
