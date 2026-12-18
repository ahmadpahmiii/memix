package app.memix.engine.video

import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.Retime
import app.memix.core.model.project.SpeedSegments
import kotlin.coroutines.resume
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.AVFoundation.AVAssetTrack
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

/**
 * Translates a [CompositionPlan] into an `AVMutableComposition`, the iOS twin of `Media3CompositionBuilder`. One builder builds one composition.
 *
 * What it places (all by time in µs, never by index):
 * - the main video clips on one video track, trimmed, with speed as `scaleTimeRange` per speed piece, and the clip's own sound on a main audio track;
 * - each overlay layer's clips on a track of their own (placed here, drawn by the compositor of P7-04a1) and their sound;
 * - each audio lane (meme sounds, audio, voiceover) on an audio track of its own, at its trim, speed and start.
 *
 * What it leaves out, each logged in [BuiltComposition.notRendered]: photos (no video track to read: the stills stay empty, black, until P7-04a1
 * draws them), reversed clips with no copy yet (the plan swaps a reversed clip for its copy before it gets here, `IosReversedCopies`; a clip whose copy isn't made plays as black and silence), volume, fades, pitch and the effects' tail (the `AVAudioMix` of P7-06a),
 * transitions, partner sequences, captions, stickers and effects (P7-04a1, P7-04a2). A missing or unreadable file plays as black and silence.
 *
 * Loads each file's tracks and duration with the asset's asynchronous key loading, then reads them without waiting; the placing itself is quick but not
 * free, so call it off the main thread.
 */
@OptIn(ExperimentalForeignApi::class)
internal class AvCompositionBuilder(
    private val plan: CompositionPlan,
    private val framing: VideoCompositionFactory,
) {
    private val composition = AVMutableComposition()
    private val sources = HashMap<String, OpenedSource?>()
    private val missingItemIds = LinkedHashSet<String>()
    private val notRendered = plan.notRendered.toMutableList()

    suspend fun build(): BuiltComposition {
        val mainTrack = newVideoWriter()
        val mainAudio by lazy { newAudioWriter() }
        val main = ArrayList<PlacedMain>()
        val stills = ArrayList<PlacedStill>()
        var cursorUs = 0L
        for (segment in plan.mainVideo) {
            when (segment) {
                is Gap -> main += PlacedMain(cursorUs, segment.durationUs, null, null)
                is VisualClip -> main += placeVisual(segment, cursorUs, mainTrack, { mainAudio }, stills)
            }
            cursorUs += segment.durationUs
        }
        // A project that ends on a photo or a gap still lasts as long as the plan says.
        mainTrack.padTo(plan.durationUs)
        val overlays = placeOverlays()
        placeAudioLanes()
        noteWhatIsNotDrawn()
        val video = ComposedVideo(plan, composition, mainTrack.track, main, stills, overlays, maxOf(plan.durationUs, cmTimeToMicros(composition.duration)))
        return BuiltComposition(composition, framing.create(video), plan.durationUs, missingItemIds, notRendered)
    }

    private suspend fun placeVisual(
        clip: VisualClip,
        startUs: Long,
        mainTrack: AvTrackWriter,
        mainAudio: () -> AvTrackWriter,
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
        if (clip.playsOwnAudio && clip.audibleAtAll()) source.audio?.let { mainAudio().append(it, range.startUs, range.lengthUs, startUs, clip.durationUs, range.pieces) }
        return PlacedMain(startUs, clip.durationUs, clip, videoTrack)
    }

    private suspend fun placeOverlays(): List<PlacedOverlay> = plan.overlays.flatMap { layer ->
        val writer = newVideoWriter()
        var audio: AvTrackWriter? = null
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
                            if (segment.playsOwnAudio) source.audio?.let { sound ->
                                audio = audio ?: newAudioWriter()
                                audio?.append(sound, range.startUs, range.lengthUs, cursorUs, segment.durationUs, range.pieces)
                            }
                        } else {
                            missingItemIds += segment.itemId
                            notRendered += "Overlay ${segment.itemId} refused by AVFoundation: ${writer.lastError}"
                        }
                    }
                } else if (segment is OverlayClip) {
                    notRendered += "Overlay ${segment.itemId}: a photo is drawn by P7-04a1, a reversed overlay waits for its copy"
                }
                cursorUs += segment.durationUs
            }
        }
    }

    private suspend fun placeAudioLanes() {
        for (lane in plan.audioLanes) {
            val writer = newAudioWriter()
            var cursorUs = 0L
            for (segment in lane.segments) {
                if (segment is SoundClip && segment.audibleAtAll()) placeSound(segment, cursorUs, writer)
                cursorUs += segment.durationUs
            }
        }
    }

    private suspend fun placeSound(sound: SoundClip, startUs: Long, writer: AvTrackWriter) {
        val source = open(sound.itemId, sound.source) ?: return
        val audioTrack = source.audio ?: return
        val wantedUs = sound.trimOutUs - sound.trimInUs
        val availableUs = minOf(wantedUs, source.durationUs - sound.trimInUs)
        if (availableUs <= 0) {
            missingItemIds += sound.itemId
            return
        }
        // The effects' speed is constant for a sound (no curve); a file shorter than its trim plays what there is at the same speed.
        val timelineLengthUs = sound.effects.timelineLengthOf(availableUs)
        if (!writer.append(audioTrack, sound.trimInUs, availableUs, startUs, timelineLengthUs, listOf(SpeedPiece(0, availableUs, timelineLengthUs)))) {
            missingItemIds += sound.itemId
            notRendered += "Sound ${sound.itemId} refused by AVFoundation: ${writer.lastError}"
        }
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

    private fun newAudioWriter(): AvTrackWriter =
        AvTrackWriter(checkNotNull(composition.addMutableTrackWithMediaType(AVMediaTypeAudio, AUTOMATIC_TRACK_ID)) { "AVFoundation gave no audio track" })

    private fun noteWhatIsNotDrawn() {
        if (plan.hasTransitions) notRendered += "Transitions: P7-04a2"
        if (plan.captions.isNotEmpty()) notRendered += "Captions: P7-04a1"
        if (plan.stickers.isNotEmpty()) notRendered += "Stickers: P7-04a1"
        if (plan.hasEffects) notRendered += "Effects: P7-04a2"
        if (plan.hasOverlays) notRendered += "Overlays are placed in the composition but not drawn: P7-04a1"
        notRendered += "Volume, fades, pitch and echo tails: P7-06a (AVAudioMix)"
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

    // A 0% item plays silent until the AVAudioMix of P7-06a can raise it live; until then it is left out rather than heard at full level.
    private fun VisualClip.audibleAtAll(): Boolean = keyframes.isNotEmpty() || volume > 0f

    private fun SoundClip.audibleAtAll(): Boolean = keyframes.isNotEmpty() || volume > 0f

    // True when every key loaded; a file that is missing, damaged or not media fails one of them, and plays as black and silence.
    private suspend fun AVURLAsset.loadKeys(keys: List<String>): Boolean {
        suspendCancellableCoroutine { continuation -> loadValuesAsynchronouslyForKeys(keys) { continuation.resume(Unit) } }
        return keys.all { statusOfValueForKey(it, error = null) == AVKeyValueStatusLoaded }
    }
}
