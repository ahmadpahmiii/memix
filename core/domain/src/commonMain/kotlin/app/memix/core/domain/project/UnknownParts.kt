package app.memix.core.domain.project

import app.memix.core.model.project.AudioClip
import app.memix.core.model.project.EffectCatalog
import app.memix.core.model.project.EffectItem
import app.memix.core.model.project.ImageLayer
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.Project
import app.memix.core.model.project.StickerItem
import app.memix.core.model.project.TextAnim
import app.memix.core.model.project.TextAnimKind
import app.memix.core.model.project.TextAnimationCatalog
import app.memix.core.model.project.TextAnimationSet
import app.memix.core.model.project.TextItem
import app.memix.core.model.project.TransitionCatalog

/**
 * Whether this draft uses an effect, transition or animation this build doesn't know: it came from a newer Memix, as a file. They stay in the draft, but the
 * preview and the export leave them out, so the editor says so (P6-14). A newer format, tool or shape doesn't get this far: such a draft doesn't open.
 */
fun Project.hasUnknownParts(): Boolean {
    val items = video?.tracks.orEmpty().flatMap { it.items }
    return items.any { item ->
        when (item) {
            is EffectItem -> !EffectCatalog.isBuilt(item.effectId)
            is MediaClip -> item.transitionOut?.let { !TransitionCatalog.isBuilt(it.id) } == true || item.animation.isUnknown()
            is TextItem -> TextAnimationSet(item.animIn, item.animOut, item.animLoop).isUnknown()
            is StickerItem -> item.animation.isUnknown()
            is AudioClip -> false
        }
    } || layers().any { layer -> (layer as? ImageLayer)?.edit?.effect?.let { !EffectCatalog.isBuilt(it.id) } == true }
}

private fun TextAnimationSet?.isUnknown(): Boolean {
    fun TextAnim?.isUnknown(kind: TextAnimKind) = this != null && !TextAnimationCatalog.isKnown(kind, id)
    return this != null && (animIn.isUnknown(TextAnimKind.IN) || animOut.isUnknown(TextAnimKind.OUT) || animLoop.isUnknown(TextAnimKind.LOOP))
}
