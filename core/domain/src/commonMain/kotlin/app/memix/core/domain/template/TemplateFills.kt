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
 * The fill of the template the user is working on in this app run: leaving the Template screen keeps it, and opening the template again
 * restores it (spec P4-05 → Forgiving). Starting to fill a different template drops the older fill and deletes its copies, so the copies
 * on the phone are bounded to one template's slots (a template being opened keeps its fill until it is done). A process death loses
 * everything, and the launch cleanup then deletes the copies, because no saved project owns them. Main thread only.
 */
class TemplateFills(private val files: TemplateFillFiles) {
    private val fills = HashMap<String, TemplateFill>()
    private val opening = HashSet<String>()

    /** The fill of [templateId], or null when nothing was reserved for it (or its project was saved). Never creates an entry: screens read with this. */
    fun peek(templateId: String): TemplateFill? = fills[templateId]

    /** The fill of [templateId]; a first look reserves a project id for it. */
    fun of(templateId: String): TemplateFill = fills.getOrPut(templateId) { TemplateFill(projectId = Uuid.random().toString()) }

    /** Puts [media] into [slotId]; the copy it replaces is deleted, and so is any other template's fill (see the class comment). */
    suspend fun setMedia(templateId: String, slotId: String, media: MediaRef) {
        dropOthers(templateId)
        val fill = of(templateId)
        fills[templateId] = fill.copy(media = fill.media + (slotId to media))
        fill.media[slotId]?.let { files.delete(it) }
    }

    fun setCaption(templateId: String, slotId: String, text: String) {
        val fill = of(templateId)
        fills[templateId] = fill.copy(captions = fill.captions + (slotId to text))
    }

    /** Open in editor started for [templateId]: its fill is kept even if another template is filled meanwhile. */
    fun beginOpen(templateId: String) {
        opening += templateId
    }

    /** Open in editor ended, saved or not. */
    fun endOpen(templateId: String) {
        opening -= templateId
    }

    /** The project was saved: the copies belong to it now, so only the entry goes. */
    fun finish(templateId: String) {
        fills.remove(templateId)
    }

    private suspend fun dropOthers(templateId: String) {
        val others = fills.keys.filter { it != templateId && it !in opening }
        others.forEach { other ->
            val dropped = fills.remove(other) ?: return@forEach
            dropped.media.values.forEach { files.delete(it) }
        }
    }
}

/** The one thing [TemplateFills] needs from the phone: deleting the app's copy of a replaced clip. */
fun interface TemplateFillFiles {
    suspend fun delete(media: MediaRef)
}
