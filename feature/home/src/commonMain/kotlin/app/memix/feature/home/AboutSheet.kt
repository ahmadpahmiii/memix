package app.memix.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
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
import app.memix.core.designsystem.component.Toggle
import app.memix.core.designsystem.focusRing
import app.memix.core.designsystem.pressedColor
import memix.feature.home.generated.resources.Res
import memix.feature.home.generated.resources.about_account
import memix.feature.home.generated.resources.about_ad_tracking
import memix.feature.home.generated.resources.about_ad_tracking_body
import memix.feature.home.generated.resources.about_analytics_body
import memix.feature.home.generated.resources.about_analytics_title
import memix.feature.home.generated.resources.about_credits
import memix.feature.home.generated.resources.about_credits_body
import memix.feature.home.generated.resources.about_group_privacy
import memix.feature.home.generated.resources.about_link_failed
import memix.feature.home.generated.resources.about_my_memes
import memix.feature.home.generated.resources.about_my_memes_body
import memix.feature.home.generated.resources.about_open_browser_a11y
import memix.feature.home.generated.resources.about_open_settings_a11y
import memix.feature.home.generated.resources.about_privacy_choices
import memix.feature.home.generated.resources.about_privacy_choices_body
import memix.feature.home.generated.resources.about_privacy_failed
import memix.feature.home.generated.resources.about_privacy_opening
import memix.feature.home.generated.resources.about_privacy_policy
import memix.feature.home.generated.resources.about_title
import memix.feature.home.generated.resources.about_version
import org.jetbrains.compose.resources.stringResource

/**
 * About Memix (spec P5-01): the privacy row, the policy link, Credits and the version. Place it at the root of the screen tree,
 * over the bottom nav, and put `coveredByModal` on what it covers while [AboutUiState.visible]. [onOpenCredits] opens the Credits screen (P5-07);
 * null draws no Credits row, so a host without that screen has no dead row. [onOpenMyMemes] opens what the user posted to the hub (L-73),
 * [onOpenAccount] the Google account they signed in with (L-76).
 */
@Composable
fun AboutSheet(
    state: AboutUiState,
    onIntent: (AboutIntent) -> Unit,
    onOpenCredits: (() -> Unit)?,
    onOpenMyMemes: () -> Unit,
    onOpenAccount: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uriHandler = LocalUriHandler.current
    Box(modifier) {
        Sheet(visible = state.visible, onDismiss = { onIntent(AboutIntent.Dismiss) }, title = stringResource(Res.string.about_title)) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3),
            ) {
                Text(
                    stringResource(Res.string.about_group_privacy),
                    MemixTheme.type.label,
                    Modifier.semantics { heading() },
                    color = MemixColors.textSecondary,
                )
                PrivacyRow(state.privacy, onIntent)
                if (state.showsAdTracking) AdTrackingRow(onClick = { onIntent(AboutIntent.OpenAdTrackingSettings) })
                state.privacyPolicyUrl?.let { url ->
                    PolicyRow(onClick = { runCatching { uriHandler.openUri(url) }.onFailure { onIntent(AboutIntent.PolicyLinkFailed) } })
                }
                // What was posted to the hub can be deleted here even while the hub is shut (L-73).
                if (state.showsMyMemes) {
                    AboutRow(stringResource(Res.string.about_my_memes), stringResource(Res.string.about_my_memes_body), opensInside = true, onClick = onOpenMyMemes)
                }
                state.accountEmail?.let { AboutRow(stringResource(Res.string.about_account), it, opensInside = true, onClick = onOpenAccount) }
                if (onOpenCredits != null) {
                    AboutRow(
                        title = stringResource(Res.string.about_credits),
                        subtitle = stringResource(Res.string.about_credits_body),
                        opensInside = true,
                        onClick = onOpenCredits,
                    )
                }
                Text(
                    stringResource(Res.string.about_version, state.versionLabel),
                    MemixTheme.type.timecode,
                    Modifier.fillMaxWidth().padding(vertical = MemixSpacing.space2),
                    color = MemixColors.textMuted,
                    textAlign = TextAlign.Center,
                )
            }
        }
        AboutToastHost(state.toast, Modifier.align(Alignment.BottomCenter).padding(MemixSpacing.space4))
    }
}

@Composable
private fun PrivacyRow(row: PrivacyRowUi, onIntent: (AboutIntent) -> Unit) {
    when (row) {
        is PrivacyRowUi.Choices -> ChoicesRow(row.opening, onIntent)
        is PrivacyRowUi.Switch -> StatisticsSwitch(row.on, onIntent)
        is PrivacyRowUi.ChoicesAndSwitch -> {
            ChoicesRow(row.opening, onIntent)
            StatisticsSwitch(row.on, onIntent)
        }
    }
}

@Composable
private fun ChoicesRow(opening: Boolean, onIntent: (AboutIntent) -> Unit) = AboutRow(
    title = stringResource(Res.string.about_privacy_choices),
    subtitle = stringResource(if (opening) Res.string.about_privacy_opening else Res.string.about_privacy_choices_body),
    opensInside = true,
    announcesSubtitle = opening,
    onClick = { onIntent(AboutIntent.OpenPrivacyChoices) },
)

@Composable
private fun StatisticsSwitch(on: Boolean, onIntent: (AboutIntent) -> Unit) = Toggle(
    label = stringResource(Res.string.about_analytics_title),
    checked = on,
    onCheckedChange = { onIntent(AboutIntent.SetUsageStatistics(it)) },
    modifier = Modifier.clip(MemixShapes.radiusMd).background(MemixColors.surfaceRaised),
    supportingText = stringResource(Res.string.about_analytics_body),
    contentPadding = PaddingValues(horizontal = MemixSpacing.space4, vertical = MemixSpacing.space2),
)

/** Leaves the app, so no chevron; the click label tells a screen reader it opens the browser. */
@Composable
private fun PolicyRow(onClick: () -> Unit) =
    AboutRow(
        title = stringResource(Res.string.about_privacy_policy),
        subtitle = null,
        opensInside = false,
        clickLabel = stringResource(Res.string.about_open_browser_a11y),
        onClick = onClick,
    )

/** iOS only, last in the Privacy group (spec P7 section 8): leaves the app for iOS Settings, so no chevron; the click label says so to a screen reader. */
@Composable
private fun AdTrackingRow(onClick: () -> Unit) =
    AboutRow(
        title = stringResource(Res.string.about_ad_tracking),
        subtitle = stringResource(Res.string.about_ad_tracking_body),
        opensInside = false,
        clickLabel = stringResource(Res.string.about_open_settings_a11y),
        onClick = onClick,
    )

/** One `surface-raised` row of the sheet: title, optional subtitle, and a chevron where it opens something inside Memix. */
@Composable
private fun AboutRow(
    title: String,
    subtitle: String?,
    opensInside: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    clickLabel: String? = null,
    announcesSubtitle: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val container by pressedColor(interactionSource, MemixColors.surfaceRaised, MemixColors.hairline)
    Row(
        modifier
            .fillMaxWidth()
            .focusRing(interactionSource, MemixShapes.radiusMd)
            .defaultMinSize(minHeight = MemixSize.navRowHeight)
            .clip(MemixShapes.radiusMd)
            .background(container)
            .clickable(interactionSource, indication = null, onClickLabel = clickLabel, role = Role.Button, onClick = onClick)
            .padding(horizontal = MemixSpacing.space4, vertical = MemixSpacing.space2),
        horizontalArrangement = Arrangement.spacedBy(MemixSpacing.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, MemixTheme.type.bodyStrong)
            if (subtitle != null) {
                // "Opening…" is a polite status message on the row, so a screen reader hears it without moving focus.
                val subtitleModifier = if (announcesSubtitle) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier
                Text(subtitle, MemixTheme.type.label, subtitleModifier, color = MemixColors.textSecondary)
            }
        }
        if (opensInside) Icon(MemixIcons.ChevronRight, contentDescription = null, tint = MemixColors.textSecondary)
    }
}

@Composable
private fun AboutToastHost(toast: AboutToast?, modifier: Modifier) {
    FadingToast(toast, modifier) { shown ->
        Toast(stringResource(if (shown == AboutToast.PrivacyChoicesFailed) Res.string.about_privacy_failed else Res.string.about_link_failed))
    }
}
