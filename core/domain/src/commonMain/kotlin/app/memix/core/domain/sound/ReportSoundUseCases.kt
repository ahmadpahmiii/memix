package app.memix.core.domain.sound

import app.memix.core.domain.Analytics
import app.memix.core.domain.AnalyticsEvent
import app.memix.core.domain.Outcome
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** The sounds this phone has reported, so a sound shows "Reported. Thank you." in place of the Report row. */
class ObserveReportedSoundIdsUseCase(private val reports: SoundReports) {
    operator fun invoke(): Flow<Set<String>> = reports.observeReportedIds()
}

/**
 * Sends a report of a library sound (spec P3-10) and counts it as `sound_report` once the server has taken it, with the
 * reason's code and never the note. The note is limited here whatever the caller passed.
 */
class ReportSoundUseCase(private val reports: SoundReports, private val analytics: Analytics) {
    suspend operator fun invoke(soundId: String, reason: SoundReportReason, note: String): Outcome<Unit> {
        val outcome = reports.submit(SoundReport(ReportedKind.SOUND, soundId, reason, limitReportNote(note)))
        if (outcome is Outcome.Success) analytics.log(AnalyticsEvent.SoundReported(soundId, reason))
        return outcome
    }
}

/** Reports a template of the catalog (L-27): the reason only, counted as `template_report` once the server has taken it. */
class ReportTemplateUseCase(private val reports: SoundReports, private val analytics: Analytics) {
    suspend operator fun invoke(templateId: String, reason: SoundReportReason): Outcome<Unit> {
        val outcome = reports.submit(SoundReport(ReportedKind.TEMPLATE, templateId, reason, note = ""))
        if (outcome is Outcome.Success) analytics.log(AnalyticsEvent.TemplateReported(templateId, reason))
        return outcome
    }

    /** Whether this phone has reported [templateId] before. */
    fun observeReported(templateId: String): Flow<Boolean> = reports.observeReportedIds().map { templateId in it }
}

/** Reports a community sticker (L-33): the reason only, counted as `sticker_report` once the server has taken it. The Community tab leaves it out from then on. */
class ReportStickerUseCase(private val reports: SoundReports, private val analytics: Analytics) {
    suspend operator fun invoke(stickerId: String, reason: SoundReportReason): Outcome<Unit> {
        val outcome = reports.submit(SoundReport(ReportedKind.STICKER, stickerId, reason, note = ""))
        if (outcome is Outcome.Success) analytics.log(AnalyticsEvent.StickerReported(stickerId, reason))
        return outcome
    }
}
