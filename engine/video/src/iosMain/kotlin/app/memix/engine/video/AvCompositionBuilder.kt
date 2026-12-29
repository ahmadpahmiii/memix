package app.memix.engine.video

import app.memix.core.model.project.AudioEffects
import app.memix.core.model.project.Keyframe
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.Retime
import app.memix.core.model.project.SoundCleanUp
import app.memix.core.model.project.SpeedSegments
import app.memix.core.model.project.VoiceRecipes
import app.memix.engine.video.audio.ItemAudioSpec
import app.memix.engine.video.audio.LiveAudio
import app.memix.engine.video.voice.VoiceChoice
import kotlin.coroutines.resume
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.AVFoundation.AVAssetTrack
import platform.CoreMedia.CMTimeMaximum
import platform.AVFoundation.AVMutableAudioMix
import platform.AVFoundation.AVMediaTypeAudio
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVMutableComposition
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.AVKeyValueStatusLoaded
import platform.AVFoundation.AVURLAssetPreferPreciseDurationAndTimingKey
import platform.AVFoundation.loadValuesAsynchronouslyForKeys
import platform.AVFoundation.statusOfValueForKey
import platform.AVFoundation.addMutableTrackWithMediaType
import platform.AVFoundation.tracksWithMediaType

/** Lets AVFoundation pick the track's id; the persistent id of an automatic track is what `kCMPersistentTrackID_Invalid` (0) asks for. */
private const val AUTOMATIC_TRACK_ID = 0

private const val KEY_TRACKS = "tracks"
private const val KEY_DURATION = "duration"

/** The least a sound with pitch or a limiter rings on, so the delay of those stages is played out (P7-06a). */
private const val MIN_FLUSH_TAIL_US = 25_000L

/** A range shorter than this gets no black filler (a stretch of a few µs is not worth a segment). */
private const val MIN_FILL_US = 1_000L

/**
 * Translates a [CompositionPlan] into an `AVMutableComposition`, the iOS twin of `Media3CompositionBuilder`. One builder builds one composition.
 *
 * What it places (all by time in µs, never by index):
 * - the main video clips on one video track, trimmed, with speed as `scaleTimeRange` per speed piece, and the clip's own sound on a main audio track;
 * - each overlay layer's clips on a track of their own (placed here, drawn by the compositor of P7-04a1a) and their sound;
 * - each audio lane (meme sounds, audio, voiceover) on an audio track of its own, at its trim, speed and start.
 *
 * What it leaves out, each logged in [BuiltComposition.notRendered]: reversed clips with no copy yet (the plan swaps a reversed clip for its copy before it gets here, `IosPreparedCopies`; a clip whose copy isn't made plays as black and silence),
 * A missing or unreadable file plays as black and silence. The cut of a removed background is drawn by the compositor from the masks `:engine:segmentation` caches (P7-07a).
 *
 * The sound is mixed by an `AVAudioMix` ([BuiltAudio]): each audio track gets a tap that applies its items' volume, fades, pitch, voice, bass, distortion, echo,
 * limiter and speed-curve joins ([LaneTapState], the same kernels as Android's audio chain). An echo's or a voice's tail is real filler samples after the
 * sound, which the tap silences. With [liveAudio] (the preview) every item with sound gets a tap and a [LiveAudio], so the sliders are heard as they move and a
 * 0% item stays in the composition to be raised; an export builds a tap only for a track with something to apply.
 *
 * Loads each file's tracks and duration with the asset's asynchronous key loading, then reads them without waiting; the placing itself is quick but not
 * free, so call it off the main thread.
 */
@OptIn(ExperimentalForeignApi::class)
internal class AvCompositionBuilder(
    private val plan: CompositionPlan,
    private val framing: VideoCompositionFactory,
    private val liveAudio: Boolean = false,
) {
    private val composition = AVMutableComposition()
    private val sources = HashMap<String, OpenedSource?>()
    private val missingItemIds = LinkedHashSet<String>()
    private val notRendered = plan.notRendered.toMutableList()
    private val audioTracks = ArrayList<AudioTrackItems>()
    private val liveItems = HashMap<String, LiveAudio>()
    private val heldFrames = IosHeldFrames()

    suspend fun build(): BuiltComposition {
        val mainTrack = newVideoWriter()
        val mainAudio by lazy { newAudioTrack() }
        val main = ArrayList<PlacedMain>()
        val stills = ArrayList<PlacedStill>()
        // Real (black) media under the time that has none of its own, so the export's reader always has video to run the compositor on.
        val filler = BlackFiller.open()
        var cursorUs = 0L
        for (segment in plan.mainVideo) {
            val placed = when (segment) {
                is Gap -> PlacedMain(cursorUs, segment.durationUs, null, null)
                is VisualClip -> placeVisual(segment, cursorUs, mainTrack, { mainAudio }, stills)
            }
            main += placed
            if (placed.sourceTrack == null && filler != null) fillWithBlack(mainTrack, filler, cursorUs, segment.durationUs)
            cursorUs += segment.durationUs
        }
        // A project that ends on a photo or a gap still lasts as long as the plan says.
        mainTrack.padTo(plan.durationUs)
        val overlayStills = ArrayList<PlacedOverlayStill>()
        val overlays = placeOverlays(overlayStills)
        val partner = placePartnerLayer()
        placeAudioLanes()
        val endTime = CMTimeMaximum(microsToCMTime(plan.durationUs), composition.duration)
        // A cut next to a clip that plays black has no transition (Android's `withGapsFor`): the window would be drawn from two pictures and one is missing.
        val lost = windowsNextToMissing()
        val playedPlan = if (lost.isEmpty()) plan else plan.copy(mainVideo = plan.mainVideo.map { if (it is VisualClip) it.copy(transitions = it.transitions - lost) else it })
        val playedMain = if (lost.isEmpty()) main else main.map { PlacedMain(it.startUs, it.durationUs, it.clip?.copy(transitions = it.clip.transitions - lost), it.sourceTrack) }
        val video = ComposedVideo(playedPlan, composition, mainTrack.track, playedMain, stills, overlays, overlayStills, partner.track?.track, partner.pieces, maxOf(plan.durationUs, cmTimeToMicros(composition.duration)), endTime)
        return BuiltComposition(composition, framing.create(video), plan.durationUs, missingItemIds, notRendered, audioMixOf())
    }

    // The filler's few frames stretched over [lengthUs] (a photo's or a gap's time). Failing leaves the time empty, which the compositor draws all the same.
    private fun fillWithBlack(track: AvTrackWriter, filler: BlackFiller.Source, startUs: Long, lengthUs: Long) {
        if (lengthUs < MIN_FILL_US) return
        track.append(filler.track, 0L, filler.durationUs, startUs, lengthUs, listOf(SpeedPiece(0L, filler.durationUs, lengthUs)))
    }

    private suspend fun placeVisual(
        clip: VisualClip,
        startUs: Long,
        mainTrack: AvTrackWriter,
        mainAudio: () -> AudioTrackItems,
        stills: MutableList<PlacedStill>,
    ): PlacedMain {
        if (clip.isStill) {
            stills += PlacedStill(startUs, clip.durationUs, clip)
            return PlacedMain(startUs, clip.durationUs, clip, null)
        }
        if (clip.reversed) {
            notRendered += "Reversed clip ${clip.itemId}: plays as black and silence until its reversed copy is made"
            return PlacedMain(startUs, clip.durationUs, clip, null)
        }
        val source = open(clip.itemId, clip.source)
        val videoTrack = source?.video
        if (source == null || videoTrack == null) return PlacedMain(startUs, clip.durationUs, clip, null)
        val range = SourceRange.of(clip.trimInUs, clip.trimOutUs, clip.durationUs, clip.retime, source.durationUs)
        if (!mainTrack.append(videoTrack, range.startUs, range.lengthUs, startUs, clip.durationUs, range.pieces)) {
            missingItemIds += clip.itemId
            notRendered += "Clip ${clip.itemId} refused by AVFoundation: ${mainTrack.lastError}"
            return PlacedMain(startUs, clip.durationUs, clip, null)
        }
        if (clip.playsOwnAudio) ownSound(source, range, clip.voice, clip.retime, clip.durationUs)?.let { sound ->
            val track = mainAudio()
            if (track.writer.append(sound.track, sound.range.startUs, sound.range.lengthUs, startUs, clip.durationUs, sound.range.pieces)) {
                track.items += LaneItem(clip.itemId, startUs, clip.durationUs, 0L, clipSpec(clip.volume, clip.keyframes, clip.retime, clip.durationUs, clip.cleanUp), liveFor(clip.itemId), sound.range.pieces)
            }
        }
        return PlacedMain(startUs, clip.durationUs, clip, videoTrack)
    }

    private class OwnSound(val track: AVAssetTrack, val range: SourceRange)

    // A clip's own sound: from its file, or from the one made for it when only its voice or only the rest plays (L-61), which holds a part of the original file, backward for a clip that plays backward.
    private suspend fun ownSound(source: OpenedSource, range: SourceRange, voice: VoiceChoice?, retime: Retime, timelineLengthUs: Long): OwnSound? {
        val made = voice?.let { preparedSound(it) } ?: return source.audio?.let { OwnSound(it, range) }
        val part = checkNotNull(voice.prepared).range
        val fromUs = if (part.reversed) part.endUs - voice.span.trimOutUs else voice.span.trimInUs - part.startUs
        return OwnSound(checkNotNull(made.audio), SourceRange.of(fromUs, fromUs + voice.span.trimOutUs - voice.span.trimInUs, timelineLengthUs, retime, made.durationUs))
    }

    private suspend fun preparedSound(voice: VoiceChoice): OpenedSource? {
        val path = voice.prepared?.path ?: return null
        return sources.getOrPut(path) { openFile(path, MediaKind.AUDIO) }?.takeIf { it.audio != null }.also { if (it == null) notRendered += "A prepared sound can't be opened: all of the clip's sound plays" }
    }

    private suspend fun placeOverlays(stills: MutableList<PlacedOverlayStill>): List<PlacedOverlay> = plan.overlays.flatMap { layer ->
        val writer = newVideoWriter()
        var audio: AudioTrackItems? = null
        var cursorUs = 0L
        buildList {
            for (segment in layer.segments) {
                if (segment is OverlayClip && !segment.reversed && !segment.isStill) {
                    val source = open(segment.itemId, segment.source)
                    val videoTrack = source?.video
                    if (source != null && videoTrack != null) {
                        val range = SourceRange.of(segment.trimInUs, segment.trimOutUs, segment.durationUs, segment.retime, source.durationUs)
                        if (writer.append(videoTrack, range.startUs, range.lengthUs, cursorUs, segment.durationUs, range.pieces)) {
                            add(PlacedOverlay(layer, writer.track, segment, cursorUs, videoTrack))
                            if (segment.playsOwnAudio) ownSound(source, range, segment.voice, segment.retime, segment.durationUs)?.let { sound ->
                                val track = audio ?: newAudioTrack().also { audio = it }
                                if (track.writer.append(sound.track, sound.range.startUs, sound.range.lengthUs, cursorUs, segment.durationUs, sound.range.pieces)) {
                                    track.items += LaneItem(segment.itemId, cursorUs, segment.durationUs, 0L, clipSpec(segment.volume, segment.keyframes, segment.retime, segment.durationUs, segment.cleanUp), liveFor(segment.itemId), sound.range.pieces)
                                }
                            }
                        } else {
                            missingItemIds += segment.itemId
                            notRendered += "Overlay ${segment.itemId} refused by AVFoundation: ${writer.lastError}"
                        }
                    }
                } else if (segment is OverlayClip && segment.isStill) {
                    stills += PlacedOverlayStill(layer, segment, cursorUs)
                } else if (segment is OverlayClip) {
                    notRendered += "Overlay ${segment.itemId}: a reversed overlay waits for its copy"
                }
                cursorUs += segment.durationUs
            }
        }
    }

    private fun windowsNextToMissing(): Set<TransitionWindow> =
        plan.mainVideo.filterIsInstance<VisualClip>().filter { it.itemId in missingItemIds }.flatMap { it.transitions }.toSet()

    private class PlacedPartnerLayer(val track: AvTrackWriter?, val pieces: List<PlacedPartner>)

    /**
     * The partner layer of the transitions (P4-08), placed as Android's partner sequence is: the plan gives each window's pieces in time order with gaps between, so each piece
     * goes on one video track of its own at its place in the composition and nothing changes in the main track's time, the audio or the captions. A held frame becomes a
     * still (a JPEG, [IosHeldFrames]); one that can't be read is left out and that side of the cut has nothing beneath it (the compositor draws black there, as Android's).
     */
    private suspend fun placePartnerLayer(): PlacedPartnerLayer {
        val layer = plan.transitionLayer ?: return PlacedPartnerLayer(null, emptyList())
        var writer: AvTrackWriter? = null
        val pieces = ArrayList<PlacedPartner>()
        var cursorUs = 0L
        for (segment in layer.segments) {
            when (segment) {
                is Gap -> Unit
                is PartnerHold -> placeHeldFrame(segment, cursorUs)?.let { pieces += it }
                is PartnerClip -> {
                    val clip = segment.clip
                    if (clip.isStill) {
                        pieces += PlacedPartner(cursorUs, segment.durationUs, clip, null)
                    } else {
                        val track = writer ?: newVideoWriter().also { writer = it }
                        placePartnerFootage(clip, cursorUs, track)?.let { pieces += it }
                    }
                }
            }
            cursorUs += segment.durationUs
        }
        return PlacedPartnerLayer(writer, pieces)
    }

    private suspend fun placePartnerFootage(clip: VisualClip, startUs: Long, track: AvTrackWriter): PlacedPartner? {
        val source = open(clip.itemId, clip.source)
        val videoTrack = source?.video ?: return null
        val range = SourceRange.of(clip.trimInUs, clip.trimOutUs, clip.durationUs, clip.retime, source.durationUs)
        if (!track.append(videoTrack, range.startUs, range.lengthUs, startUs, clip.durationUs, range.pieces)) {
            notRendered += "Transition partner of ${clip.itemId} refused by AVFoundation: ${track.lastError}"
            return null
        }
        return PlacedPartner(startUs, clip.durationUs, clip, videoTrack)
    }

    private fun placeHeldFrame(hold: PartnerHold, startUs: Long): PlacedPartner? {
        val held = heldFrames.still(hold.clip.source, hold.atUs)
        if (held == null) {
            notRendered += "Transition hold of ${hold.clip.itemId}: the frame couldn't be read, nothing is drawn beneath that side of the cut"
            return null
        }
        // As Android's heldItem: the clip's own framing around a photo of its edge frame; the JPEG is the upright frame, and its real size is the sizing hint (as Android keeps the source's).
        val still = hold.clip.copy(
            source = hold.clip.source.copy(kind = MediaKind.IMAGE, durationUs = null, hasAudio = false, cachedCopyPath = held.path, pixelSize = held.size),
            trimInUs = 0,
            trimOutUs = hold.durationUs,
        )
        return PlacedPartner(startUs, hold.durationUs, still, null)
    }

    private suspend fun placeAudioLanes() {
        for (lane in plan.audioLanes) {
            val track = newAudioTrack()
            var cursorUs = 0L
            for ((index, segment) in lane.segments.withIndex()) {
                // Empty time after the sound (a gap, or the rest of the video after the last one) is where a flush tail may go; a sound that is followed by another has none.
                val roomUs = when (val next = lane.segments.getOrNull(index + 1)) {
                    null -> plan.durationUs - cursorUs - segment.durationUs
                    is Gap -> next.durationUs
                    else -> 0L
                }
                if (segment is SoundClip) placeSound(segment, cursorUs, track, roomUs.coerceAtLeast(0L))
                cursorUs += segment.durationUs
            }
        }
    }

    private suspend fun placeSound(sound: SoundClip, startUs: Long, track: AudioTrackItems, roomAfterUs: Long) {
        val writer = track.writer
        val made = sound.voice?.let { preparedSound(it) }
        val source = made ?: open(sound.itemId, sound.source) ?: return
        val audioTrack = source.audio ?: return
        val fromUs = if (made == null) sound.trimInUs else sound.trimInUs - checkNotNull(sound.voice?.prepared).range.startUs
        val wantedUs = sound.trimOutUs - sound.trimInUs
        val availableUs = minOf(wantedUs, source.durationUs - fromUs)
        if (availableUs <= 0) {
            missingItemIds += sound.itemId
            return
        }
        // The effects' speed is constant for a sound (no curve); a file shorter than its trim plays what there is at the same speed.
        val timelineLengthUs = sound.effects.timelineLengthOf(availableUs)
        if (!writer.append(audioTrack, fromUs, availableUs, startUs, timelineLengthUs, listOf(SpeedPiece(0, availableUs, timelineLengthUs)))) {
            missingItemIds += sound.itemId
            notRendered += "Sound ${sound.itemId} refused by AVFoundation: ${writer.lastError}"
            return
        }
        // The tail rings on after the sound: real filler samples the tap silences, so the effects have frames to ring out in.
        var tailUs = maxOf(sound.tailUs, flushTailUs(sound, roomAfterUs))
        if (tailUs > 0 && !writer.appendFiller(audioTrack, source.durationUs, startUs + timelineLengthUs, tailUs)) {
            notRendered += "Sound ${sound.itemId}: the echo's tail couldn't be placed (${writer.lastError ?: "AVFoundation refused the filler"}); it ends with the sound"
            tailUs = 0L
        }
        val spec = ItemAudioSpec(sound.volume, sound.keyframes, sound.effects, sound.clipLengthUs, cleanUp = sound.cleanUp)
        track.items += LaneItem(sound.itemId, startUs, timelineLengthUs, tailUs, spec, liveFor(sound.itemId, sound.effects), listOf(SpeedPiece(0, availableUs, timelineLengthUs)))
    }

    // The cleaning, the pitch shifter and the limiter hold sound back by their delay; a short silent tail lets them play it out instead of cutting it. Only where there is room.
    private fun flushTailUs(sound: SoundClip, roomAfterUs: Long): Long {
        val recipePitch = VoiceRecipes.of(sound.effects.voice)?.pitchSemitones ?: 0
        val delays = sound.effects.pitchSemitones != 0 || recipePitch != 0 || sound.effects.needsLimiter || sound.cleanUp != null
        return if (delays) minOf(MIN_FLUSH_TAIL_US, roomAfterUs) else 0L
    }

    /** Opens each file once per build. A file that isn't there, or has no usable tracks, marks [itemId] missing and returns null. */
    private suspend fun open(itemId: String, ref: MediaRef): OpenedSource? {
        val path = ref.cachedCopyPath ?: return null.also { missingItemIds += itemId }
        if (!sources.containsKey(path)) sources[path] = openFile(path, ref.kind)
        val opened = sources[path]
        if (opened == null) missingItemIds += itemId
        return opened
    }

    private suspend fun openFile(path: String, kind: MediaKind): OpenedSource? {
        val url = IosAppFiles.existingFile(path) ?: return null
        val asset = AVURLAsset(url, mapOf(AVURLAssetPreferPreciseDurationAndTimingKey to true))
        // The system reads the file's header and the tracks now, on its own queue; the reads below then return what was loaded at once.
        if (!asset.loadKeys(listOf(KEY_TRACKS, KEY_DURATION))) return null
        val video = if (kind == MediaKind.VIDEO) asset.tracksWithMediaType(AVMediaTypeVideo).firstOrNull() as? AVAssetTrack else null
        val audio = asset.tracksWithMediaType(AVMediaTypeAudio).firstOrNull() as? AVAssetTrack
        if (video == null && audio == null) return null
        return OpenedSource(video, audio, cmTimeToMicros(asset.duration))
    }

    private fun newVideoWriter(): AvTrackWriter =
        AvTrackWriter(checkNotNull(composition.addMutableTrackWithMediaType(AVMediaTypeVideo, AUTOMATIC_TRACK_ID)) { "AVFoundation gave no video track" })

    private fun newAudioTrack(): AudioTrackItems {
        val writer = AvTrackWriter(checkNotNull(composition.addMutableTrackWithMediaType(AVMediaTypeAudio, AUTOMATIC_TRACK_ID)) { "AVFoundation gave no audio track" })
        return AudioTrackItems(writer).also { audioTracks += it }
    }

    private fun liveFor(itemId: String, effects: AudioEffects = AudioEffects()): LiveAudio? =
        if (liveAudio) liveItems.getOrPut(itemId) { LiveAudio(effects) } else null

    // A video clip's own sound has no Audio effects, only its cleaning (L-53); its speed curve's joins are dipped like Android's JoinSmootherProcessor does.
    private fun clipSpec(volume: Float, keyframes: List<Keyframe>, retime: Retime, lengthUs: Long, cleanUp: SoundCleanUp?): ItemAudioSpec {
        val segments = retime as? SpeedSegments ?: return ItemAudioSpec(volume, keyframes, AudioEffects(), lengthUs, cleanUp = cleanUp)
        return ItemAudioSpec(volume, keyframes, AudioEffects(), lengthUs, segments.joinTimesUs, FloatArray(segments.count - 1) { segments.speeds[it] }, cleanUp)
    }

    // The mix has one input per audio track that has sound on it; the tap is on the tracks with something to apply (all of them in the preview).
    private fun audioMixOf(): BuiltAudio? {
        val inputs = audioTracks.filter { it.writer.track.hasContent() }.map { track ->
            val items = if (liveAudio) track.items else track.items.filter { !it.spec.isPlain }
            AudioTaps.parametersFor(track.writer.track, if (items.isEmpty()) null else LaneTapState(items))
        }
        if (inputs.isEmpty()) return null
        val mix = AVMutableAudioMix()
        mix.setInputParameters(inputs)
        return BuiltAudio(mix, liveItems)
    }

    private class AudioTrackItems(val writer: AvTrackWriter) {
        val items = ArrayList<LaneItem>()
    }

    /** Where in the file a clip plays from and how long, with the speed pieces that fit what the file really holds. */
    private class SourceRange(val startUs: Long, val lengthUs: Long, val pieces: List<SpeedPiece>) {
        companion object {
            fun of(trimInUs: Long, trimOutUs: Long, timelineLengthUs: Long, retime: Retime, fileDurationUs: Long): SourceRange {
                val wantedUs = trimOutUs - trimInUs
                val availableUs = minOf(wantedUs, fileDurationUs - trimInUs).coerceAtLeast(0L)
                if (availableUs == wantedUs) return SourceRange(trimInUs, wantedUs, piecesOf(retime, timelineLengthUs))
                // The file is shorter than its trim says (a damaged copy): play what there is at the same speed, and the timeline keeps its length.
                return SourceRange(trimInUs, availableUs, listOf(SpeedPiece(0, availableUs, timelineLengthUs * availableUs / wantedUs.coerceAtLeast(1L))))
            }

            private fun piecesOf(retime: Retime, timelineLengthUs: Long): List<SpeedPiece> {
                if (retime !is SpeedSegments) return listOf(SpeedPiece(0, retime.pictureSpanUs, timelineLengthUs))
                return List(retime.count) { index ->
                    SpeedPiece(
                        sourceOffsetUs = retime.sourceStartsUs[index],
                        sourceLengthUs = retime.sourceStartsUs[index + 1] - retime.sourceStartsUs[index],
                        timelineLengthUs = retime.timelineStartsUs[index + 1] - retime.timelineStartsUs[index],
                    )
                }
            }
        }
    }

    private class OpenedSource(val video: AVAssetTrack?, val audio: AVAssetTrack?, val durationUs: Long)

    // True when every key loaded; a file that is missing, damaged or not media fails one of them, and plays as black and silence.
    private suspend fun AVURLAsset.loadKeys(keys: List<String>): Boolean {
        suspendCancellableCoroutine { continuation -> loadValuesAsynchronouslyForKeys(keys) { continuation.resume(Unit) } }
        return keys.all { statusOfValueForKey(it, error = null) == AVKeyValueStatusLoaded }
    }
}
