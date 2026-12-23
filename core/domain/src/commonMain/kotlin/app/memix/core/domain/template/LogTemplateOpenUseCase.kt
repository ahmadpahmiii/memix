package app.memix.core.domain.template

import app.memix.core.domain.Analytics
import app.memix.core.domain.AnalyticsEvent
import app.memix.core.model.template.TemplateKind

/** Logs the PRD's `template_open`: a card tap opened the Template screen. */
class LogTemplateOpenUseCase(private val analytics: Analytics) {
    operator fun invoke(templateId: String, kind: TemplateKind) = analytics.log(AnalyticsEvent.TemplateOpen(templateId, kind))
}
