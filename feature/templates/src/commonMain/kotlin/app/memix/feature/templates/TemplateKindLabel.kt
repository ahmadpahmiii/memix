package app.memix.feature.templates

import androidx.compose.runtime.Composable
import app.memix.core.model.template.TemplateKind
import memix.feature.templates.generated.resources.Res
import memix.feature.templates.generated.resources.template_type_character
import memix.feature.templates.generated.resources.template_type_format
import memix.feature.templates.generated.resources.template_type_green_screen
import memix.feature.templates.generated.resources.template_type_photo
import memix.feature.templates.generated.resources.template_type_preset
import org.jetbrains.compose.resources.stringResource

/** The badge word of a kind: never color alone (spec P4-05 → The Templates tab). */
@Composable
internal fun templateKindLabel(kind: TemplateKind): String = stringResource(
    when (kind) {
        TemplateKind.VIDEO_OVERLAY -> Res.string.template_type_green_screen
        TemplateKind.VIDEO_CUTOUT -> Res.string.template_type_character
        TemplateKind.VIDEO_PRESET -> Res.string.template_type_preset
        TemplateKind.PHOTO_FORMAT -> Res.string.template_type_format
        TemplateKind.PHOTO_TEMPLATE -> Res.string.template_type_photo
    },
)
