package app.memix.feature.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.designsystem.focusRing
import app.memix.core.designsystem.pressedColor
import app.memix.core.model.AppLanguage
import memix.feature.onboarding.generated.resources.Res
import memix.feature.onboarding.generated.resources.about_open_settings_a11y
import memix.feature.onboarding.generated.resources.region_heading_language
import memix.feature.onboarding.generated.resources.region_language_settings
import memix.feature.onboarding.generated.resources.region_language_settings_a11y
import memix.feature.onboarding.generated.resources.region_note_language
import org.jetbrains.compose.resources.stringResource

/**
 * The Language group on iOS (spec iOS adaptations → Language): the language the app shows, in its own script, and a line
 * saying it changes in Settings. Tapping leaves the app for Memix's page there, so the row has no chevron.
 */
@Composable
internal fun LanguageSettingsGroup(current: AppLanguage, phoneLanguageNote: String?, onOpenSettings: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val container by pressedColor(interactionSource, MemixColors.surfaceRaised, MemixColors.hairline)
    val rowLabel = stringResource(Res.string.region_language_settings_a11y, current.nativeName)
    Column(Modifier.padding(top = MemixSpacing.space6)) {
        Text(stringResource(Res.string.region_heading_language), MemixTheme.type.label, color = MemixColors.textSecondary)
        Column(
            Modifier
                .padding(top = MemixSpacing.space2)
                .fillMaxWidth()
                .focusRing(interactionSource, MemixShapes.radiusMd)
                .defaultMinSize(minHeight = MemixSize.navRowHeight)
                .clip(MemixShapes.radiusMd)
                .background(container)
                .clickable(interactionSource, indication = null, onClickLabel = stringResource(Res.string.about_open_settings_a11y), role = Role.Button, onClick = onOpenSettings)
                .padding(horizontal = MemixSpacing.space4, vertical = MemixSpacing.space2)
                .clearAndSetSemantics { contentDescription = rowLabel },
        ) {
            Text(current.nativeName, MemixTheme.type.bodyStrong)
            Text(stringResource(Res.string.region_language_settings), MemixTheme.type.label, color = MemixColors.textSecondary)
        }
        phoneLanguageNote?.let {
            Text(
                stringResource(Res.string.region_note_language, it),
                MemixTheme.type.label,
                Modifier.fillMaxWidth().padding(top = MemixSpacing.space2),
                color = MemixColors.textSecondary,
            )
        }
    }
}
