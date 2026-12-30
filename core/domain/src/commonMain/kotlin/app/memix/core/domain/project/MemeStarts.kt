package app.memix.core.domain.project

import app.memix.core.domain.Analytics
import app.memix.core.domain.AnalyticsEvent
import app.memix.core.domain.ProjectSource
import app.memix.core.model.project.Project
import app.memix.core.model.project.TrackKind
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * The memes started since the app opened: where each came from and when (P6-16). One per process and in memory only, so nothing about a draft is written down for
 * statistics; a draft exported on a later start of the app is just a `draft`.
 */
class MemeStarts(private val analytics: Analytics) {
    private class Start(val source: ProjectSource, val at: TimeMark)

    private val starts = MutableStateFlow<Map<String, Start>>(emptyMap())

    /** Logs `project_create`. [templateId] is the catalog's id. */
    fun started(project: Project, source: ProjectSource, templateId: String? = null) {
        starts.update { it + (project.id to Start(source, TimeSource.Monotonic.markNow())) }
        analytics.log(AnalyticsEvent.ProjectCreate(project.type, source, templateId))
    }

    /** What `export_complete` says about how [project] was made. */
    fun storyOf(project: Project): MemeStory {
        val start = starts.value[project.id]
        return MemeStory(
            source = start?.source,
            sounds = project.video?.tracks?.filter { it.kind == TrackKind.MEME_SOUND }?.sumOf { it.items.size },
            editSeconds = start?.at?.elapsedNow()?.inWholeSeconds,
        )
    }
}

/** [source] is null for a draft from an earlier start of the app, and so is [editSeconds], the time from its start to its export; [sounds] is null for a photo. */
data class MemeStory(val source: ProjectSource?, val sounds: Int?, val editSeconds: Long?)
