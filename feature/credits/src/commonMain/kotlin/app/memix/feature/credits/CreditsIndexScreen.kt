package app.memix.feature.credits

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixSpacing
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import app.memix.core.model.credits.CreditSection
import app.memix.core.model.credits.NoticeKind
import memix.feature.credits.generated.resources.Res
import memix.feature.credits.generated.resources.credits_fonts
import memix.feature.credits.generated.resources.credits_fonts_body
import memix.feature.credits.generated.resources.credits_intro
import memix.feature.credits.generated.resources.credits_software
import memix.feature.credits.generated.resources.credits_software_body
import memix.feature.credits.generated.resources.credits_sounds
import memix.feature.credits.generated.resources.credits_sounds_body
import memix.feature.credits.generated.resources.credits_stickers
import memix.feature.credits.generated.resources.credits_stickers_body
import memix.feature.credits.generated.resources.credits_templates
import memix.feature.credits.generated.resources.credits_templates_body
import memix.feature.credits.generated.resources.credits_title
import org.jetbrains.compose.resources.stringResource

/** Credits and licenses (spec P5-07): the intro and five rows, one per section. Fits 360 x 640 at 100% font and scrolls at 200%. */
@Composable
fun CreditsIndexScreen(
    onOpenSection: (CreditSection) -> Unit,
    onOpenNotices: (NoticeKind) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize().background(MemixColors.canvas).windowInsetsPadding(WindowInsets.safeDrawing)) {
        CreditsTopBar(stringResource(Res.string.credits_title), onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = MemixSpacing.space4, vertical = MemixSpacing.space2),
            verticalArrangement = Arrangement.spacedBy(MemixSpacing.space3),
        ) {
            Text(stringResource(Res.string.credits_intro), MemixTheme.type.body, color = MemixColors.textSecondary)
            CreditsNavRow(stringResource(Res.string.credits_sounds), stringResource(Res.string.credits_sounds_body), { onOpenSection(CreditSection.SOUNDS) })
            CreditsNavRow(stringResource(Res.string.credits_templates), stringResource(Res.string.credits_templates_body), { onOpenSection(CreditSection.TEMPLATES) })
            CreditsNavRow(stringResource(Res.string.credits_stickers), stringResource(Res.string.credits_stickers_body), { onOpenSection(CreditSection.STICKER_PACKS) })
            CreditsNavRow(stringResource(Res.string.credits_fonts), stringResource(Res.string.credits_fonts_body), { onOpenNotices(NoticeKind.FONTS) })
            CreditsNavRow(stringResource(Res.string.credits_software), stringResource(Res.string.credits_software_body), { onOpenNotices(NoticeKind.SOFTWARE) })
        }
    }
}
