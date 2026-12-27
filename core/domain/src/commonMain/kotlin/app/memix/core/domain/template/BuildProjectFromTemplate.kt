package app.memix.core.domain.template

import app.memix.core.domain.media.PHOTO_CLIP_DURATION_US
import app.memix.core.domain.media.newMainClip
import app.memix.core.domain.project.MAX_VOLUME
import app.memix.core.domain.project.addImageLayer
import app.memix.core.domain.project.addTextLayer
import app.memix.core.domain.project.effectRefusal
import app.memix.core.domain.project.photoCanvasFor
import app.memix.core.domain.project.setPhotoFormat
import app.memix.core.domain.project.tracks
import app.memix.core.domain.project.videoLengthUs
import app.memix.core.domain.project.withItemOnFreeLane
import app.memix.core.model.project.AudioClip
import app.memix.core.model.project.BubblesFormat
import app.memix.core.model.project.CaptionCatalog
import app.memix.core.model.project.CaptionBarFormat
import app.memix.core.model.project.ChromaKeyCatalog
import app.memix.core.model.project.ClassicFormat
import app.memix.core.model.project.DemotivationalFormat
import app.memix.core.model.project.EffectCatalog
import app.memix.core.model.project.EffectItem
import app.memix.core.model.project.FreezeReverseCatalog
import app.memix.core.model.project.FreezeSource
import app.memix.core.model.project.ImageLayer
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.OverlayCatalog
import app.memix.core.model.project.FormatSlot
import app.memix.core.model.project.Layer
import app.memix.core.model.project.PanelCell
import app.memix.core.model.project.PanelsFormat
import app.memix.core.model.project.PanelLayouts
import app.memix.core.model.project.PhotoFormat
import app.memix.core.model.project.PhotoScene
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.model.project.TextItem
import app.memix.core.model.project.TimelineItem
import app.memix.core.model.project.TrackKind
import app.memix.core.model.project.Transform
import app.memix.core.model.project.panelsFormatOf
import app.memix.core.model.project.slots
import app.memix.core.model.template.CaptionSlotSpec
import app.memix.core.model.template.MediaSlotSpec
import app.memix.core.model.template.Template
import app.memix.core.model.template.TemplateCatalog
import app.memix.core.model.template.TemplateKind
import app.memix.core.model.template.TemplateSide
import app.memix.core.model.text.takeGraphemes
import kotlin.uuid.Uuid

/*
 * Opening a template (spec P4-05 → What a template builds). The result is an ordinary Project with ordinary items, so every editor
 * tool works on it; nothing in it remembers the template. Pure: the files it points at are already in the project's folder.
 */

private const val MICROS_PER_MILLI = 1_000L
/** One frame at 30 fps, the shortest a template caption or held still lasts. */
internal const val ONE_FRAME_US = 33_333L

/** What [buildProjectFromTemplate] puts together, all of it already on the phone and measured. */
class TemplateBuildParts(
    val slotMedia: Map<String, MediaRef>,
    /** The template's own video (green screen, character) or picture (a ready photo), copied into the project; null when it has none. */
    val mainAsset: MediaRef?,
    /** The sound of cue number i (an index of `soundCues`), copied into the project; a cue whose sound is not on the phone is absent. */
    val cueSounds: Map<Int, MediaRef>,
    /** A picture of the last frame of the clip in a video slot, for slots longer than their clip ([holdUsOf]); absent when it could not be read. */
    val holdPictures: Map<String, MediaRef>,
    /** What the user typed, by caption slot id. */
    val captions: Map<String, String>,
)

/**
 * How long the clip [media] in [slot] must hold its last frame to fill the slot: the slot's length minus the clip's, or 0 when the
 * clip is as long, longer, a photo (a still is cut to the slot's length), or the slot has no length. A gap under
 * [FreezeReverseCatalog.NO_SLIVER_US] is not worth a clip of its own.
 */
fun holdUsOf(slot: MediaSlotSpec, media: MediaRef): Long {
    val slotUs = slot.lengthMs?.times(MICROS_PER_MILLI) ?: return 0L
    val clipUs = media.durationUs?.takeIf { media.kind == MediaKind.VIDEO } ?: return 0L
    return (slotUs - clipUs).takeIf { it >= FreezeReverseCatalog.NO_SLIVER_US } ?: 0L
}

/** [base] (an empty project of the template's editor, with the id its files were copied for) filled from [template] and [parts]. */
fun buildProjectFromTemplate(template: Template, base: Project, parts: TemplateBuildParts): Project =
    when (template.kind.side) {
        TemplateSide.VIDEO -> buildVideo(template, base, parts)
        TemplateSide.PHOTO -> buildPhoto(template, base, parts)
    }

// ---- Video ----

private fun buildVideo(template: Template, base: Project, parts: TemplateBuildParts): Project {
    val spec = template.spec
    val mainItems = mainTrackItems(template, parts)
    val withClips = base.copy(
        video = base.video?.let { timeline ->
            timeline.copy(tracks = timeline.tracks.map { if (it.kind == TrackKind.MAIN_VIDEO) it.copy(items = mainItems) else it })
        },
    )
    val lengthUs = withClips.videoLengthUs()
    var project = withClips
    if (template.kind != TemplateKind.VIDEO_PRESET) project = project.withTemplateOverlay(template, parts.mainAsset, lengthUs)
    spec.soundCues.forEachIndexed { index, cue ->
        val sound = parts.cueSounds[index] ?: return@forEachIndexed
        project = project.withCue(sound, cue.atMs * MICROS_PER_MILLI, cue.volume, lengthUs)
    }
    spec.effects.forEach { cue -> project = project.withEffect(cue.effectId, cue.atMs * MICROS_PER_MILLI, cue.durationMs?.times(MICROS_PER_MILLI), lengthUs) }
    spec.captionSlots.forEach { slot -> project = project.withCaption(slot, parts.captions[slot.id], lengthUs) }
    return project
}

// The user's clips in slot order, each cut at its slot's length; a clip shorter than its slot is followed by a still of its last frame.
private fun mainTrackItems(template: Template, parts: TemplateBuildParts): List<TimelineItem> {
    var startUs = 0L
    val items = mutableListOf<TimelineItem>()
    for (slot in template.spec.mediaSlots) {
        val media = parts.slotMedia[slot.id] ?: continue
        val clip = slotClip(slot, media, startUs)
        items += clip
        startUs += clip.durationUs
        val picture = parts.holdPictures[slot.id]
        val holdUs = holdUsOf(slot, media)
        if (picture != null && holdUs > 0) {
            val still = heldFrame(picture, clip, holdUs, startUs)
            items += still
            startUs += still.durationUs
        }
    }
    return items
}

private fun slotClip(slot: MediaSlotSpec, media: MediaRef, startUs: Long): MediaClip {
    val clip = newMainClip(media, Uuid.random().toString(), startUs)
    val slotUs = slot.lengthMs?.times(MICROS_PER_MILLI) ?: return clip
    val ownUs = if (media.kind == MediaKind.VIDEO) clip.trimOutUs else PHOTO_CLIP_DURATION_US
    return clip.copy(trimOutUs = if (media.kind == MediaKind.VIDEO) minOf(slotUs, ownUs) else slotUs)
}

private fun heldFrame(picture: MediaRef, clip: MediaClip, holdUs: Long, startUs: Long) = MediaClip(
    id = Uuid.random().toString(),
    startUs = startUs,
    source = picture,
    trimInUs = 0,
    trimOutUs = holdUs,
    freeze = FreezeSource((clip.trimOutUs - ONE_FRAME_US).coerceAtLeast(clip.trimInUs)),
)

// The template's video over the user's clips, its key color removed, where the template says (the whole frame unless it says otherwise).
private fun Project.withTemplateOverlay(template: Template, video: MediaRef?, mainLengthUs: Long): Project {
    if (video == null || mainLengthUs <= 0) return this
    val keying = template.spec.keying
    val lengthUs = minOf(video.durationUs ?: mainLengthUs, mainLengthUs)
    val overlay = MediaClip(
        id = Uuid.random().toString(),
        startUs = 0,
        source = video,
        trimInUs = 0,
        trimOutUs = lengthUs,
        transform = keying?.let {
            Transform(it.centerX, it.centerY, it.widthFraction.coerceIn(OverlayCatalog.SCALE_RANGE))
        } ?: Transform(),
        chromaKey = keying?.let { ChromaKeyCatalog.keyOf(parseRgb(it.color), it.strength, it.softness) },
    )
    return withItemOnFreeLane(overlay, TrackKind.OVERLAY, emptyList(), Uuid.random().toString())
}

private fun Project.withCue(sound: MediaRef, atUs: Long, volume: Float, lengthUs: Long): Project {
    val soundUs = sound.durationUs?.takeIf { it > 0 } ?: return this
    if (atUs >= lengthUs) return this
    val clip = AudioClip(Uuid.random().toString(), atUs, sound, trimInUs = 0, trimOutUs = soundUs, volume = volume.coerceIn(0f, MAX_VOLUME))
    return withItemOnFreeLane(clip, TrackKind.MEME_SOUND, tracks().filter { it.kind == TrackKind.MEME_SOUND }, Uuid.random().toString())
}

// An effect the build does not draw, or one a fourth overlap or the flash rule would refuse, is left out like any refused edit.
private fun Project.withEffect(effectId: String, atUs: Long, durationUs: Long?, lengthUs: Long): Project {
    if (atUs >= lengthUs) return this
    val def = EffectCatalog.of(effectId)?.takeIf { it.isBuilt } ?: return this
    val item = EffectItem(Uuid.random().toString(), atUs, (durationUs ?: def.defaultDurationUs).coerceAtMost(lengthUs - atUs), def.id, def.defaultIntensity)
    val added = withItemOnFreeLane(item, TrackKind.EFFECT, tracks().filter { it.kind == TrackKind.EFFECT }, Uuid.random().toString())
    return if (effectRefusal(this, added) == null) added else this
}

private fun Project.withCaption(slot: CaptionSlotSpec, typed: String?, lengthUs: Long): Project {
    val text = typed?.trim().orEmpty().takeGraphemes(slot.maxLength.coerceAtMost(TemplateCatalog.CAPTION_MAX_CHARACTERS))
    if (text.isEmpty() || lengthUs <= 0) return this
    val startUs = (slot.startMs * MICROS_PER_MILLI).coerceIn(0L, (lengthUs - ONE_FRAME_US).coerceAtLeast(0L))
    val untilEndUs = lengthUs - startUs
    val durationUs = slot.durationMs?.times(MICROS_PER_MILLI)?.coerceIn(minOf(ONE_FRAME_US, untilEndUs), untilEndUs) ?: untilEndUs
    val item = TextItem(
        id = Uuid.random().toString(),
        startUs = startUs,
        durationUs = durationUs,
        text = text,
        style = slot.style ?: TemplateCatalog.captionStyleOf(slot.styleId),
        transform = slot.transform(),
    )
    return withItemOnFreeLane(item, TrackKind.TEXT, tracks().filter { it.kind == TrackKind.TEXT }, Uuid.random().toString())
}

private fun parseRgb(hex: String): Int = hex.trim().removePrefix("#").toIntOrNull(HEX_RADIX)?.and(RGB_MASK) ?: ChromaKeyCatalog.GREEN_ARGB

private const val HEX_RADIX = 16
private const val RGB_MASK = 0xFFFFFF

// ---- Photo ----

private fun buildPhoto(template: Template, base: Project, parts: TemplateBuildParts): Project {
    val spec = template.spec
    val photos = buildList {
        if (template.kind == TemplateKind.PHOTO_TEMPLATE) parts.mainAsset?.let(::add)
        spec.mediaSlots.forEach { slot -> parts.slotMedia[slot.id]?.let(::add) }
    }
    val format = photoFormatOf(spec.photoFormat, photos)
    var project = if (format is PanelsFormat) base.withScene(format = format, layers = emptyList()) else base.withMainPhoto(photos.firstOrNull(), format)
    if (format !is PanelsFormat) photos.drop(1).forEach { project = project.addImageLayer(it, Uuid.random().toString()) }
    val slots = project.photo?.format.slots(PixelSize(project.canvas.widthPx, project.canvas.heightPx))
    spec.captionSlots.forEachIndexed { index, slot -> project = project.withPhotoCaption(slot, parts.captions[slot.id], slots.getOrNull(index)) }
    return project
}

// Panels: every photo is a cell, in slot order; any other format is the photo's own layout (photoFormat null is plain).
private fun photoFormatOf(id: String?, photos: List<MediaRef>): PhotoFormat? = when (id) {
    null -> null
    TemplateCatalog.PHOTO_FORMAT_CLASSIC -> ClassicFormat
    TemplateCatalog.PHOTO_FORMAT_CAPTION_BAR -> CaptionBarFormat
    TemplateCatalog.PHOTO_FORMAT_DEMOTIVATIONAL -> DemotivationalFormat
    TemplateCatalog.PHOTO_FORMAT_BUBBLES -> BubblesFormat
    else -> PanelLayouts.of(id)?.let { layout -> panelsFormatOf(layout, photos.map { PanelCell(source = it) }) }
}

private fun Project.withScene(format: PhotoFormat?, layers: List<Layer>): Project = copy(photo = PhotoScene(layers = layers, format = format))

// The first photo is the main layer and the canvas takes its shape (as a photo meme started from the gallery does); the format then places it.
private fun Project.withMainPhoto(photo: MediaRef?, format: PhotoFormat?): Project {
    if (photo == null) return withScene(format, emptyList())
    val canvas = photo.pixelSize?.let(::photoCanvasFor) ?: canvas
    val plain = copy(canvas = canvas, photo = PhotoScene(layers = listOf(ImageLayer(id = Uuid.random().toString(), source = photo))))
    return plain.setPhotoFormat(format, restoredPhotoId = Uuid.random().toString()).project
}

// A caption takes the format's own place for it (a bar, a title) and its look unless the template names one; else the slot's own place.
private fun Project.withPhotoCaption(slot: CaptionSlotSpec, typed: String?, formatSlot: FormatSlot?): Project {
    val text = typed?.trim().orEmpty().takeGraphemes(slot.maxLength.coerceAtMost(TemplateCatalog.CAPTION_MAX_CHARACTERS))
    if (text.isEmpty()) return this
    val style = slot.style ?: slot.styleId?.let { TemplateCatalog.captionStyleOf(it) } ?: formatSlot?.style ?: CaptionCatalog.defaultStyle
    val transform = formatSlot?.let { Transform(it.centerX, it.centerY, it.scale) } ?: slot.transform()
    return addTextLayer(text, style, Uuid.random().toString(), transform)
}

private fun CaptionSlotSpec.transform() = Transform(centerX, centerY, scale, rotation)
