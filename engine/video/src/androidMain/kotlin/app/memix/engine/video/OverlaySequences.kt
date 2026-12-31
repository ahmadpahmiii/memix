package app.memix.engine.video

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.OverlaySettings
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import app.memix.core.model.project.ClipBlend
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.PixelSize

/**
 * The overlay half of a Media3 composition (P4-01; TECHNICAL_DESIGN → Overlays). Media3 composites several video sequences with
 * a compositor whose primary input (the first one registered) paces the output and is drawn last, so on top. The main video must be
 * the bottom layer, so the sequences go in this order and [OverlayCompositorSettings] relies on it:
 *
 * 1. the **stage**: a gap as long as the video, drawn invisible. It only gives the output its steady 30 fps pace and its time;
 * 2. the **overlay layers**, top layer first, each as long as the video, with gaps between its clips (drawn invisible);
 * 3. the **main video** sequence, the bottom.
 *
 * A layer's clips are scaled to the size they're drawn at, drawn by [OverlayPlacement], and play their own sound at their volume (P4-01b). Only video overlays hold a
 * decoder, and only while they show: the plan's decoder budget ([OverlayAdmission]) already left out what doesn't fit.
 */
@OptIn(UnstableApi::class)
internal class OverlaySequences(
    private val plan: CompositionPlan,
    private val uriByMedia: Map<MediaRef, Uri>,
    /** The size every frame is drawn at, the canvas's shape. */
    private val frame: PixelSize,
    private val frameRate: Int,
    /** The preview's live volume per overlay video that plays sound (heard while the Volume slider moves); empty for exports. */
    private val liveGains: Map<String, LiveGainProcessor> = emptyMap(),
    /** The preview's live green screen per keyed overlay; an overlay not listed gets its own fixed key. */
    private val liveKeys: Map<String, LiveChromaKey> = emptyMap(),
    /** The preview's live mask per masked overlay; an overlay not listed gets its own fixed mask. */
    private val liveMasks: Map<String, LiveMask> = emptyMap(),
    /** The preview's live look per overlay with one; an overlay not listed gets its own fixed look. */
    private val liveLooks: Map<String, LiveLook> = emptyMap(),
    private val lutTables: LutTables? = null,
    /** Where the removed backgrounds' cut is read from (P4-13); null draws every overlay whole. */
    private val cutOutMasks: CutOutMaskSource? = null,
    /** See [Media3CompositionBuilder]: false in a preview, where the cap would drop the frames of a layer's later clips. */
    private val capsVideoFrameRate: Boolean = true,
) {
    private val layersTopFirst: List<OverlayLayer> = plan.overlays.asReversed()

    // The editor's hand on the overlays (one hidden, one's opacity moving), read by the compositor's settings and by the blend pass.
    private val visibility = OverlayVisibility()

    /**
     * The video sequences in compositing order: the stage, the layers top first, [main], then the transitions' [partner] beneath it (P4-08), which
     * [partnerLayer] describes for the compositor settings.
     */
    fun videoSequences(main: EditedMediaItemSequence, partner: EditedMediaItemSequence?, partnerLayer: TransitionLayer?): List<EditedMediaItemSequence> {
        this.partnerLayer = partnerLayer
        return listOf(stage()) + layersTopFirst.map(::layerSequence) + main + listOfNotNull(partner)
    }

    fun compositorSettings(): OverlayCompositorSettings = OverlayCompositorSettings(layersTopFirst.map(::timelineOf), frame, visibility, partnerLayer?.let(::partnerTimelineOf))

    // Set when the sequences are listed; the settings are made from the same layer.
    private var partnerLayer: TransitionLayer? = null

    // Where the partner shows: its pieces (not its gaps), which the compositor draws and hides the rest.
    private fun partnerTimelineOf(layer: TransitionLayer): OverlayCompositorSettings.PartnerTimeline {
        val starts = mutableListOf<Long>()
        val ends = mutableListOf<Long>()
        var cursorUs = 0L
        for (segment in layer.segments) {
            if (segment !is Gap) {
                starts += cursorUs
                ends += cursorUs + segment.durationUs
            }
            cursorUs += segment.durationUs
        }
        return OverlayCompositorSettings.PartnerTimeline(starts.toLongArray(), ends.toLongArray())
    }

    private fun stage(): EditedMediaItemSequence =
        EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_VIDEO)).addGap(plan.durationUs).build()

    // A layer with a clip that plays sound has an audio track too; Media3 fills photos, gaps and silenced clips with silence, as on the main sequence.
    private fun layerSequence(layer: OverlayLayer): EditedMediaItemSequence {
        val trackTypes = if (layer.hasAudio) setOf(C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_AUDIO) else setOf(C.TRACK_TYPE_VIDEO)
        val sequence = EditedMediaItemSequence.Builder(trackTypes)
        var startUs = 0L
        for (segment in layer.segments) {
            when (segment) {
                is Gap -> sequence.addGap(segment.durationUs)
                is OverlayClip -> sequence.addItem(clipItem(segment, startUs))
            }
            startUs += segment.durationUs
        }
        return sequence.build()
    }

    // [startUs] is where the clip starts in its layer's sequence: the time its effects see for the clip's first frame.
    private fun clipItem(clip: OverlayClip, startUs: Long): EditedMediaItem {
        val mediaItem = MediaItem.Builder().setUri(uriByMedia.getValue(clip.source))
        if (clip.isStill) mediaItem.setImageDurationMs(roundedMs(clip.durationUs)) else mediaItem.setClippingConfiguration(clipping(clip.trimInUs, clip.trimOutUs))
        // The turns, mirrors and crop run first (P4-16), then the key (spec P4-04 → Pipeline position); its alpha then reaches the compositor.
        // Scaled to the size it is drawn at before it is composited, so a 4K video costs a frame-sized pass, not more.
        val size = OverlayPlacement.of(clip, frame).textureSize
        val scaled = Presentation.createForWidthAndHeight(size.widthPx, size.heightPx, Presentation.LAYOUT_STRETCH_TO_FIT)
        val audioProcessors = if (clip.playsOwnAudio) AudioChain.forClip(clip.voice, clip.cleanUp, clip.retime, clip.volume, clip.keyframes, liveGains[clip.itemId]) else emptyList()
        val item = EditedMediaItem.Builder(mediaItem.build())
            .setRemoveAudio(!clip.playsOwnAudio)
            .apply { if (clip.isStill || capsVideoFrameRate) setFrameRate(frameRate) }
            .setClipSpeed(clip.speed, clip.retime)
            // The look and the mask come after the scaling: its numbers are fractions of the box, so it costs a pass over the drawn size, not the video's.
            .setEffects(Effects(audioProcessors, eyeEffects(clip, startUs) + censorEffects(clip, startUs) + cutOutEffects(clip, startUs) + steadyEffects(clip, startUs) + geometryEffects(clip.geometry) + keyEffects(clip) + scaled + lookEffects(clip) + maskEffects(clip) + blendEffects(clip, startUs)))
        if (!clip.isStill) item.setSourceDuration(clip.source, clip.trimOutUs)
        return item.build()
    }

    // The look runs on the picture at the size it is drawn at, as the photo path does, and its vignette and sharpen radius are shares of that
    // picture's own size, so it is the look the spec puts before the scaling, at the cost of a frame-sized pass instead of the video's (P4-07).
    private fun lookEffects(clip: OverlayClip): List<Effect> {
        val tables = lutTables ?: return emptyList()
        if (clip.look.isNeutral) return emptyList()
        return lookEffectsOf(liveLooks[clip.itemId] ?: LiveLook(clip.look), tables)
    }

    // The person looks at the camera (L-68): first of all, so a censor still covers the eyes.
    private fun eyeEffects(clip: OverlayClip, startUs: Long): List<Effect> = listOfNotNull(clip.eyes?.let { EyeContactEffect(it, clip.retime, startUs) })

    // What is hidden (L-46) goes before all the rest, so nothing that follows sees it.
    private fun censorEffects(clip: OverlayClip, startUs: Long): List<Effect> = listOfNotNull(clip.censors?.let { CensorEffect(it, clip.retime, startUs) })

    // The removed background (P4-13) runs next, on the file's own picture, before the turns and crop.
    private fun cutOutEffects(clip: OverlayClip, startUs: Long): List<Effect> =
        clip.cutOut?.let { cutOutEffectOf(it, clip.retime, startUs, cutOutMasks) }?.let(::listOf).orEmpty()

    // The camera's shake taken out (L-58), last on the file's own picture.
    private fun steadyEffects(clip: OverlayClip, startUs: Long): List<Effect> = listOfNotNull(clip.steady?.let { SteadyEffect(it, clip.retime, startUs) })

    private fun maskEffects(clip: OverlayClip): List<Effect> =
        clip.mask?.let { listOf(MaskEffect(liveMasks[clip.itemId] ?: LiveMask(it))) }.orEmpty()

    // Last: how it mixes with what is beneath it (P4-03a), its opacity included.
    private fun blendEffects(clip: OverlayClip, startUs: Long): List<Effect> {
        if (clip.blend == ClipBlend.NORMAL) return emptyList()
        return listOf(BlendEffect(clip.blend, startUs) { relativeUs -> visibility.liveOpacity?.takeIf { it.itemId == clip.itemId }?.opacity ?: clip.lookAt(relativeUs).opacity })
    }

    private fun keyEffects(clip: OverlayClip): List<Effect> =
        clip.chromaKey?.let { listOf(ChromaKeyEffect(liveKeys[clip.itemId] ?: LiveChromaKey(it))) }.orEmpty()

    private fun timelineOf(layer: OverlayLayer): OverlayCompositorSettings.LayerTimeline {
        val starts = mutableListOf<Long>()
        val ends = mutableListOf<Long>()
        val settings = mutableListOf<OverlaySettings>()
        val itemIds = mutableListOf<String>()
        val placements = mutableListOf<OverlayPlacement>()
        val clips = mutableListOf<OverlayClip>()
        var cursorUs = 0L
        for (segment in layer.segments) {
            if (segment is OverlayClip) {
                starts += cursorUs
                ends += cursorUs + segment.durationUs
                val placement = OverlayPlacement.of(segment, frame)
                settings += OverlayCompositorSettings.settingsOf(placement, segment.blend)
                placements += placement
                clips += segment
                itemIds += segment.itemId
            }
            cursorUs += segment.durationUs
        }
        return OverlayCompositorSettings.LayerTimeline(starts.toLongArray(), ends.toLongArray(), settings, itemIds, placements, clips)
    }

    companion object {
        /** The compositor input of the stage sequence: it must register first to be the primary (unverified on a device). */
        const val STAGE_INPUT = 0

        /** The compositor input of the top overlay layer; each layer below has the next one, and the main video the last. */
        const val FIRST_LAYER_INPUT = 1
    }
}
