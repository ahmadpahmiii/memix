package app.memix.feature.videoeditor

import app.memix.core.domain.project.CaptionBlockMeasure
import app.memix.core.domain.project.ReplaceFit
import app.memix.core.domain.project.replaceFit
import app.memix.core.domain.template.QuickFill
import app.memix.core.domain.template.QuickSlot
import app.memix.core.domain.template.pictureOf
import app.memix.core.domain.template.swapPicture
import app.memix.core.domain.template.wordsOf
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.Project
import app.memix.core.ui.quick.QuickChipUi
import app.memix.core.ui.quick.QuickFillIntent
import app.memix.core.ui.quick.QuickFillUi
import kotlinx.collections.immutable.toImmutableList

/**
 * The row of what to change first (spec docs/ux/specs/L-23-fast-memes.md → L-25): a draft made from a ready template or from another meme shows a chip
 * for every clip and caption worth changing. Words are typed by [captions]; a clip of the user's comes through Replace ([pickReplacement]).
 */
internal class QuickFillControl(
    private val host: EditorHost,
    private val captions: CaptionControl,
    private val measure: CaptionBlockMeasure,
    private val pickReplacement: (itemId: String) -> Unit,
) {
    private var fill: QuickFill? = null

    // What was typed in each place, to go on from there on a second tap.
    private val typed = HashMap<String, String>()

    fun open(quickFill: QuickFill?) {
        fill = quickFill
    }

    fun onIntent(intent: QuickFillIntent) {
        val fill = fill ?: return
        val choosing = host.uiState.quickFill?.choosingFor
        when (intent) {
            is QuickFillIntent.Words -> fill.slots.firstNotNullOfOrNull { slot -> (slot as? QuickSlot.Words)?.takeIf { it.itemId == intent.itemId } }?.let(::typeWords)
            is QuickFillIntent.Picture -> if (fill.cast.isEmpty()) replaceWithOwn(intent.itemId) else showChoicesFor(intent.itemId)
            QuickFillIntent.OwnPhoto -> choosing?.let(::replaceWithOwn)
            is QuickFillIntent.Cast -> if (choosing != null) {
                fill.cast.getOrNull(intent.index)?.let { media ->
                    if (host.currentProject()?.replaceFit(choosing, media) == ReplaceFit.FITS) host.commit(VideoEdit.REPLACE) { it.swapPicture(choosing, media) }
                }
            }
            QuickFillIntent.BackToChips -> showChoicesFor(null)
            QuickFillIntent.Close -> {
                this.fill = null
                host.updateUiState { it.copy(quickFill = null) }
            }
        }
    }

    /** Next or Skip while [slot]'s words were typed: the next words. */
    fun typeAfter(slot: QuickSlot.Words) {
        wordsAfter(slot)?.let(::typeWords)
    }

    fun uiOf(project: Project, choosingFor: String?): QuickFillUi? {
        val fill = fill ?: return null
        val chips = fill.slots.mapNotNull { slot ->
            when (slot) {
                is QuickSlot.Words -> project.wordsOf(slot.itemId)?.let { QuickChipUi(slot.itemId, words = it) }
                is QuickSlot.Picture -> project.pictureOf(slot.itemId)?.let { media -> QuickChipUi(slot.itemId, picturePath = media.cachedCopyPath.takeIf { media.kind == MediaKind.IMAGE }) }
            }
        }
        if (chips.isEmpty()) return null
        return QuickFillUi(chips.toImmutableList(), fill.cast.mapNotNull { it.cachedCopyPath }.toImmutableList(), choosingFor?.takeIf { id -> chips.any { it.itemId == id } })
    }

    private fun typeWords(slot: QuickSlot.Words) =
        captions.typeWords(slot, typed[slot.itemId].orEmpty(), hasNext = wordsAfter(slot) != null, measure) { typed[slot.itemId] = it }

    private fun wordsAfter(slot: QuickSlot.Words): QuickSlot.Words? {
        val project = host.currentProject() ?: return null
        return fill?.slots.orEmpty().filterIsInstance<QuickSlot.Words>().dropWhile { it.itemId != slot.itemId }.drop(1).firstOrNull { project.wordsOf(it.itemId) != null }
    }

    // Selected first, so the Replace that lands bonks on the clip the user meant.
    private fun replaceWithOwn(itemId: String) {
        host.select(itemId)
        pickReplacement(itemId)
    }

    private fun showChoicesFor(itemId: String?) = host.updateUiState { it.copy(quickFill = it.quickFill?.copy(choosingFor = itemId)) }
}
