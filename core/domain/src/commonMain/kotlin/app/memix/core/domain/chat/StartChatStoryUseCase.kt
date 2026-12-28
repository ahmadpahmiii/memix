package app.memix.core.domain.chat

import app.memix.core.domain.Analytics
import app.memix.core.domain.AnalyticsEvent
import app.memix.core.domain.AppError
import app.memix.core.domain.Outcome
import app.memix.core.domain.ProjectSource
import app.memix.core.domain.media.withMediaAppended
import app.memix.core.domain.project.CreateVideoProjectUseCase
import app.memix.core.domain.project.SaveProjectUseCase
import app.memix.core.domain.template.ReadyTemplates
import app.memix.core.model.project.ProjectType

/** Create → Chat story (L-39): a new video draft that is only our backdrop, ready for the messages. Returns its id. */
class StartChatStoryUseCase(
    private val templates: ReadyTemplates,
    private val createVideoProject: CreateVideoProjectUseCase,
    private val saveProject: SaveProjectUseCase,
    private val analytics: Analytics,
) {
    suspend operator fun invoke(): Outcome<String> {
        val backdrop = templates.chatBackdrop() ?: return Outcome.Failure(AppError.NotFound)
        val project = createVideoProject().withMediaAppended(listOf(backdrop))
        return when (val saved = saveProject(project)) {
            is Outcome.Failure -> saved
            is Outcome.Success -> {
                analytics.log(AnalyticsEvent.ProjectCreate(editor = ProjectType.VIDEO, source = ProjectSource.CHAT))
                Outcome.Success(project.id)
            }
        }
    }
}
