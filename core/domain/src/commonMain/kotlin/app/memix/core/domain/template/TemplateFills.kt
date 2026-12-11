package app.memix.core.domain.template

import app.memix.core.model.project.MediaRef
import kotlin.uuid.Uuid

/**
 * What the user has put into one template so far (spec P4-05 → The slot area). The clips are already the app's own copies, in
 * the folder of the project that [projectId] reserves, so Open in editor only has to build the project around them.
 * [captions] holds what was typed, by slot id; a slot left out (or blank) adds no caption.
 */
data class TemplateFill(
    val projectId: String,
    val media: Map<String, MediaRef> = emptyMap(),
    val captions: Map<String, String> = emptyMap(),
)

/**
 * The fills of this app run, one per template: leaving the Template screen keeps them, and opening the template again restores
 * them (spec P4-05 → Forgiving). A process death loses them, and the launch cleanup then deletes the copies, because no saved
 * project owns them. Main thread only.
 */
class TemplateFills(private val files: TemplateFillFiles) {
    private val fills = HashMap<String, TemplateFill>()

    /** The fill of [templateId]; a first look reserves a project id for it. */
    fun of(templateId: String): TemplateFill = fills.getOrPut(templateId) { TemplateFill(projectId = Uuid.random().toString()) }

    /** Puts [media] into [slotId]; the copy it replaces is deleted. */
    suspend fun setMedia(templateId: String, slotId: String, media: MediaRef) {
        val fill = of(templateId)
        fills[templateId] = fill.copy(media = fill.media + (slotId to media))
        fill.media[slotId]?.let { files.delete(it) }
    }

    fun setCaption(templateId: String, slotId: String, text: String) {
        val fill = of(templateId)
        fills[templateId] = fill.copy(captions = fill.captions + (slotId to text))
    }

    /** The project was saved: the copies belong to it now, so only the entry goes. */
    fun finish(templateId: String) {
        fills.remove(templateId)
    }
}

/** The one thing [TemplateFills] needs from the phone: deleting the app's copy of a replaced clip. */
fun interface TemplateFillFiles {
    suspend fun delete(media: MediaRef)
}
