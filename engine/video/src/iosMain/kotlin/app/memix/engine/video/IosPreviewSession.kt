package app.memix.engine.video

import app.memix.core.domain.Logger
import app.memix.core.domain.video.PreviewPlayback
import app.memix.core.domain.video.PreviewSession
import app.memix.core.domain.project.videoLengthUs
import app.memix.core.domain.video.PreviewStatus
import app.memix.core.domain.video.ReverseFailure
import app.memix.engine.video.reverse.CopyOutcome
import app.memix.engine.video.reverse.IosReversedCopies
import app.memix.engine.video.reverse.ReversalKey
import app.memix.engine.video.reverse.reversalKeys
import app.memix.engine.video.reverse.reversedItems
import app.memix.engine.video.reverse.withReversedClips
import app.memix.core.domain.voiceover.ClockSample
import app.memix.core.model.project.ChromaKey
import app.memix.core.model.project.ClipLook
import app.memix.core.model.project.ClipMask
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.model.project.Transform
import app.memix.core.model.project.VideoCutOut
import app.memix.engine.video.audio.LiveAudio
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerActionAtItemEndPause
import platform.AVFoundation.AVPlayerItem
import platform.AVFoundation.AVPlayerItemDidPlayToEndTimeNotification
import platform.AVFoundation.AVPlayerItemStatusFailed
import platform.AVFoundation.AVPlayerItemStatusUnknown
import platform.AVFoundation.actionAtItemEnd
import platform.AVFoundation.audioMix
import platform.AVFoundation.volume
import platform.AVFoundation.removeTimeObserver
import platform.AVFoundation.pause
import platform.AVFoundation.replaceCurrentItemWithPlayerItem
import platform.AVFoundation.play
import platform.AVFoundation.rate
import platform.AVFoundation.currentTime
import platform.AVFoundation.seekToTime
import platform.AVFoundation.videoComposition
import platform.AVFoundation.forwardPlaybackEndTime
import platform.AVFoundation.addPeriodicTimeObserverForInterval
import platform.CoreMedia.CMTimeMake
import platform.Foundation.NSNotificationCenter
import platform.darwin.NSObjectProtocol
import platform.Foundation.NSOperationQueue

private const val TAG = "IosPreviewSession"
private const val POSITION_TICKS_PER_SECOND = 30
private const val ITEM_WATCH_INTERVAL_MS = 100L

/** While the timeline is dragged, a seek may land on a frame this far from the asked time (the nearest one that decodes fast), like Android's scrubbing mode. */
private const val SCRUB_TOLERANCE_US = 500_000L
private const val PERCENT = 100

/**
 * The iOS [PreviewSession]: an `AVPlayer` over the `AVMutableComposition` that [AvCompositionBuilder] makes from the shared [CompositionPlan], drawn by the
 * `AVPlayerLayer` that [VideoPreviewSurface] hosts. Main thread only, like the interface says; the composition is built on a background dispatcher and
 * shown from the main one.
 *
 * Playing, pausing, seeking (exact at rest, within [SCRUB_TOLERANCE_US] while scrubbing), edits through [update] (the last project wins; the old picture stays
 * until the new composition is ready) and the position flow work. What the compositor adds later is a call that logs once and does nothing,
 * each naming its ticket: it never throws.
 *
 * Memory: the player's periodic time observer and the end-of-item observer are removed on every item swap or [close], and the periodic block captures only a
 * [PositionSink], never this session, so no reference cycle runs through the player's retained block.
 */
@OptIn(ExperimentalForeignApi::class)
internal class IosPreviewSession(
    project: Project,
    private val logger: Logger,
    private val reversedCopies: IosReversedCopies,
    private val framing: VideoCompositionFactory = FitFillFraming,
) : PreviewSession {
    /** What the surface draws. */
    val player = AVPlayer()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutablePlayback = MutableStateFlow(PreviewPlayback.Preparing)
    private val mutablePosition = MutableStateFlow(0L)
    private val positionSink = PositionSink(mutablePosition)
    private val loggedUnsupported = HashSet<String>()

    // Taken when playback starts and given back about 3 s after it stops (and at once in close()), so the user's music isn't held paused by an idle editor.
    private val sessionHold = PlaybackHold(scope)
    private var liveAudio: Map<String, LiveAudio> = emptyMap()

    private var currentProject = project
    private var shownPlan: CompositionPlan? = null
    private var shownItem: AVPlayerItem? = null
    private var buildJob: Job? = null
    private var copyJob: Job? = null
    private var copyingKeys: Set<ReversalKey> = emptySet()
    private val failedCopies = HashMap<ReversalKey, CopyOutcome.Failed>()
    private var itemWatch: Job? = null
    private var timeObserver: Any? = null
    private var endObserver: NSObjectProtocol? = null
    private var wantsToPlay = false
    private var scrubbing = false
    private var closed = false

    override val playback: StateFlow<PreviewPlayback> = mutablePlayback
    override val positionUs: StateFlow<Long> = mutablePosition

    init {
        player.actionAtItemEnd = AVPlayerActionAtItemEndPause
        positionSink.lengthUs = project.videoLengthUs()
        val sink = positionSink
        // The block gets its time as an argument and writes into the sink: it holds nothing that leads back to the player or to this session.
        timeObserver = player.addPeriodicTimeObserverForInterval(CMTimeMake(1, POSITION_TICKS_PER_SECOND), null) { time -> sink.publish(cmTimeToMicros(time)) }
        scope.launch { IosAudioSession.events.collect(::onSessionEvent) }
        startBuild(project)
    }

    // A call, Siri or an alarm stopped the sound: the editor shows paused. After a media-services reset the player and its taps are gone too, so the same project
    // is built again (shownPlan is cleared, or the build would find nothing changed).
    private fun onSessionEvent(event: SessionEvent) {
        if (closed) return
        wantsToPlay = false
        publish { it.copy(isPlaying = false) }
        stopPlayer()
        if (event == SessionEvent.MEDIA_SERVICES_RESET) {
            shownPlan = null
            startBuild(currentProject)
        }
    }

    override fun play() {
        if (closed) return
        wantsToPlay = true
        publish { it.copy(isPlaying = true) }
        if (shownItem == null || scrubbing) return
        // At the end, play starts over from the start, as a player's play button does.
        if (mutablePosition.value >= positionSink.lengthUs) seekTo(0L)
        startPlayer()
    }

    override fun pause() {
        if (closed) return
        wantsToPlay = false
        publish { it.copy(isPlaying = false) }
        stopPlayer()
    }

    override fun seekTo(positionUs: Long) {
        if (closed) return
        val clampedUs = positionUs.coerceIn(0L, positionSink.lengthUs)
        mutablePosition.value = clampedUs
        if (shownItem != null) seekPlayer(clampedUs, exact = !scrubbing) { }
    }

    override fun setScrubbing(scrubbing: Boolean) {
        if (closed || this.scrubbing == scrubbing) return
        this.scrubbing = scrubbing
        // Back at rest the picture must be the exact frame of the last seek, not the nearest fast one.
        if (!scrubbing) {
            redrawFrame()
            if (wantsToPlay && shownItem != null) startPlayer()
        }
    }

    override fun update(project: Project) {
        if (closed || project == currentProject) return
        currentProject = project
        // The new length bounds seeks at once; the composition that plays it follows.
        positionSink.lengthUs = project.videoLengthUs()
        mutablePosition.value = mutablePosition.value.coerceIn(0L, positionSink.lengthUs)
        publish { it.copy(isCatchingUp = true) }
        startBuild(project)
    }

    // The sliders of the Volume and Audio effects panels: the item's tap reads these values on the audio thread, so the change is heard at once with no rebuild,
    // also when a 0% item is raised. The next [update] builds new taps from the project's values, which replaces them.
    override fun previewVolume(itemId: String, volume: Float) {
        liveAudio[itemId]?.volume = volume
    }

    override fun previewFades(itemId: String, fadeInUs: Long, fadeOutUs: Long) {
        liveAudio[itemId]?.let {
            it.fadeInUs = fadeInUs
            it.fadeOutUs = fadeOutUs
        }
    }

    override fun previewBass(itemId: String, bassBoost: Float, distortion: Float) {
        liveAudio[itemId]?.setBass(bassBoost, distortion)
    }

    override fun redrawFrame() {
        if (closed || shownItem == null) return
        seekPlayer(mutablePosition.value, exact = true) { }
    }

    override fun setSilent(silent: Boolean) {
        if (closed) return
        player.volume = if (silent) 0f else 1f
    }

    // The player's time is what it is rendering now; the sound reaches the ear [IosAudioSession.outputLatencyUs] later (a few ms from the speaker, about 200 over
    // Bluetooth), and the voiceover is placed by what the user hears. The clock is the one the recorder stamps its first sample with.
    override fun sampleClock(): ClockSample? {
        if (closed || shownItem == null) return null
        val renderedUs = cmTimeToMicros(player.currentTime())
        return ClockSample((renderedUs - IosAudioSession.outputLatencyUs()).coerceAtLeast(0L), MonotonicClock.nowNanos())
    }

    override fun close() {
        if (closed) return
        closed = true
        scope.cancel()
        copyJob = null
        positionSink.publishing = false
        timeObserver?.let { player.removeTimeObserver(it) }
        timeObserver = null
        removeEndObserver()
        player.pause()
        player.replaceCurrentItemWithPlayerItem(null)
        shownItem = null
        liveAudio = emptyMap()
        sessionHold.closeNow()
        AudioTaps.reportTiming()
    }

    // The calls below belong to the compositor (P7-04a1, P7-04a2). Each logs once and does nothing: no call may crash the editor.

    // TODO(P7-04a1): a whole-source composition of the clip, framed as the project frames it.
    override fun showTrimFrame(clip: MediaClip, sourceTimeUs: Long) = unsupported("showTrimFrame", "P7-04a1")
    override fun endTrimFrames() = Unit

    // TODO(P7-04a1): the compositor reads these live per frame.
    override fun hideCaption(itemId: String?) = unsupported("hideCaption", "P7-04a1")
    override fun hideOverlay(itemId: String?) = unsupported("hideOverlay", "P7-04a1")
    override fun previewOpacity(itemId: String, opacity: Float?) = unsupported("previewOpacity", "P7-04a1")
    override fun previewChromaKey(itemId: String, key: ChromaKey) = unsupported("previewChromaKey", "P7-04a1")
    override fun previewMask(itemId: String, mask: ClipMask) = unsupported("previewMask", "P7-04a1")
    override fun previewClipFraming(itemId: String, framing: Transform?) = unsupported("previewClipFraming", "P7-04a1")
    override fun armClipFraming(itemId: String?) = unsupported("armClipFraming", "P7-04a1")
    override fun showOnlyClip(itemId: String?) = unsupported("showOnlyClip", "P7-04a1")
    override fun previewCutOut(itemId: String, settings: VideoCutOut?) = unsupported("previewCutOut", "P7-04a1")
    override fun previewLook(itemId: String, look: ClipLook) = unsupported("previewLook", "P7-04a1")
    override fun previewEffectIntensity(itemId: String, intensity: Float) = unsupported("previewEffectIntensity", "P7-04a2")

    private fun unsupported(call: String, ticket: String) {
        if (loggedUnsupported.add(call)) logger.debug(TAG, "$call does nothing on iOS until $ticket")
    }

    private fun startBuild(project: Project) {
        buildJob?.cancel()
        val previousPlan = shownPlan
        buildJob = scope.launch {
            val prepared = withContext(Dispatchers.Default) { prepare(project, previousPlan) }
            show(prepared)
        }
    }

    // A reversed clip plays black and silent until its copy is made (spec P4-10 shows its first frame on Android; photos and stills are drawn by P7-04a1 here),
    // and the preview is rebuilt when the copies are ready. Copies are made one at a time, off the main thread; the ones already being made keep going
    // through an edit that doesn't change which ranges are needed.
    private fun makeMissingCopies(missing: Set<ReversalKey>, items: List<Pair<String, ReversalKey>>) {
        val wanted = missing - failedCopies.keys
        if (wanted == copyingKeys) return
        copyJob?.cancel()
        copyingKeys = wanted
        if (wanted.isEmpty()) {
            copyJob = null
            publish { it.copy(reversePercent = null, reverseFailures = failuresOf(items)) }
            return
        }
        copyJob = scope.launch {
            val keys = wanted.toList()
            for ((index, key) in keys.withIndex()) {
                val outcome = reversedCopies.make(key) { fraction -> publishReversePercent(((index + fraction) / keys.size * PERCENT).toInt()) }
                if (outcome is CopyOutcome.Failed) failedCopies[key] = outcome
            }
            copyingKeys = emptySet()
            publish { it.copy(reversePercent = null, reverseFailures = failuresOf(items)) }
            // The copies are on disk now: the same project builds again, this time with them.
            startBuild(currentProject)
        }
    }

    private fun failuresOf(items: List<Pair<String, ReversalKey>>): List<ReverseFailure> =
        items.mapNotNull { (itemId, key) -> failedCopies[key]?.let { ReverseFailure(itemId, it.noSpace, it.tooLong) } }

    private fun publishReversePercent(percent: Int) = publish { if (it.reversePercent == percent) it else it.copy(reversePercent = percent) }

    // Runs on a background thread: reads the media files.
    private suspend fun prepare(project: Project, previousPlan: CompositionPlan?): Prepared = try {
        when (val planned = CompositionPlanner.plan(project, keepSilentItems = true)) {
            is PlanResult.Unplayable -> Prepared.Failed("the project can't be played: ${planned.problem}")
            // An edit the plan doesn't see (beat markers, a rename) needs no new composition.
            is PlanResult.Ready -> {
                val keys = planned.plan.reversalKeys()
                val pieces = keys.associateWith { reversedCopies.readyCopy(it) }
                val plan = planned.plan.withReversedClips { pieces[it] }
                if (plan == previousPlan) {
                    Prepared.Unchanged(keys.filterTo(HashSet()) { pieces[it] == null }, planned.plan.reversedItems())
                } else {
                    Prepared.Ready(plan, AvCompositionBuilder(plan, framing, liveAudio = true).build(), keys.filterTo(HashSet()) { pieces[it] == null }, planned.plan.reversedItems())
                }
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Any failure of the build is a failed preview the editor can show, never a crash of the app.
        Prepared.Failed("the composition couldn't be built: ${e.message}")
    }

    private fun show(prepared: Prepared) {
        if (closed) return
        when (prepared) {
            is Prepared.Unchanged -> {
                makeMissingCopies(prepared.missingCopies, prepared.reversedItems)
                publish {
                // A failed build earlier leaves the old composition on screen: an equal plan means that picture is right again.
                    it.copy(isCatchingUp = false, status = if (shownItem != null) PreviewStatus.READY else it.status)
                }
            }
            is Prepared.Failed -> fail(prepared.reason)
            is Prepared.Ready -> {
                makeMissingCopies(prepared.missingCopies, prepared.reversedItems)
                showComposition(prepared.plan, prepared.built)
            }
        }
    }

    private fun showComposition(plan: CompositionPlan, built: BuiltComposition) {
        built.notRendered.forEach { logger.debug(TAG, "Not drawn on iOS yet: $it") }
        positionSink.lengthUs = built.durationUs
        positionSink.publishing = false
        val item = AVPlayerItem(built.composition)
        built.videoComposition?.let { item.videoComposition = it }
        item.audioMix = built.audio?.mix
        liveAudio = built.audio?.live.orEmpty()
        // A guard: nothing past the plan's length plays, whatever the tracks hold.
        item.forwardPlaybackEndTime = microsToCMTime(built.durationUs)
        swapItem(item)
        shownPlan = plan
        val atUs = mutablePosition.value.coerceIn(0L, built.durationUs)
        mutablePosition.value = atUs
        seekPlayer(atUs, exact = true) { _ -> onFirstPictureReady(item, plan, built) }
    }

    private fun onFirstPictureReady(item: AVPlayerItem, plan: CompositionPlan, built: BuiltComposition) {
        if (closed || item !== shownItem) return
        if (item.status == AVPlayerItemStatusFailed) return fail("the player item failed: ${item.error?.localizedDescription}")
        val overlayIds = plan.overlays.flatMap { it.segments }.filterIsInstance<OverlayClip>().map { it.itemId }.toSet()
        publish {
            it.copy(
                status = PreviewStatus.READY,
                firstFrameShown = true,
                isCatchingUp = false,
                missingMedia = built.missingItemIds.isNotEmpty(),
                onlyOverlaysMissing = built.missingItemIds.isNotEmpty() && built.missingItemIds.all { id -> id in overlayIds },
                skippedOverlayIds = plan.skippedOverlayIds,
                shownCanvasSize = PixelSize(plan.canvasWidthPx, plan.canvasHeightPx),
            )
        }
        if (wantsToPlay && !scrubbing) startPlayer()
    }

    private fun swapItem(item: AVPlayerItem) {
        removeEndObserver()
        itemWatch?.cancel()
        // The old item must not play on while the new one waits for its first seek; onFirstPictureReady plays again through wantsToPlay.
        stopPlayer()
        player.replaceCurrentItemWithPlayerItem(item)
        shownItem = item
        endObserver = NSNotificationCenter.defaultCenter.addObserverForName(AVPlayerItemDidPlayToEndTimeNotification, item, NSOperationQueue.mainQueue) { _ -> onPlayedToEnd() }
        itemWatch = scope.launch {
            // No KVO: poll the item's status until it is known; a failure arrives here and not through a seek's completion.
            while (item.status == AVPlayerItemStatusUnknown) delay(ITEM_WATCH_INTERVAL_MS)
            if (item.status == AVPlayerItemStatusFailed && item === shownItem) fail("the player item failed: ${item.error?.localizedDescription}")
        }
    }

    private fun removeEndObserver() {
        endObserver?.let { NSNotificationCenter.defaultCenter.removeObserver(it) }
        endObserver = null
    }

    private fun onPlayedToEnd() {
        if (closed) return
        wantsToPlay = false
        positionSink.publishing = false
        mutablePosition.value = positionSink.lengthUs
        publish { it.copy(isPlaying = false) }
        sessionHold.release()
    }

    private fun startPlayer() {
        positionSink.publishing = true
        sessionHold.hold()
        player.play()
    }

    private fun stopPlayer() {
        val wasPlaying = player.rate > 0f
        positionSink.publishing = false
        player.pause()
        sessionHold.release()
        if (wasPlaying && shownItem != null) mutablePosition.value = cmTimeToMicros(player.currentTime()).coerceIn(0L, positionSink.lengthUs)
    }

    private fun seekPlayer(timeUs: Long, exact: Boolean, onDone: (Boolean) -> Unit) {
        val tolerance = microsToCMTime(if (exact) 0L else SCRUB_TOLERANCE_US)
        player.seekToTime(microsToCMTime(timeUs), tolerance, tolerance, onDone)
    }

    private fun fail(reason: String) {
        logger.error(TAG, "Preview failed: $reason")
        stopPlayer()
        wantsToPlay = false
        publish { it.copy(status = PreviewStatus.FAILED, isPlaying = false, isCatchingUp = false) }
    }

    private fun publish(change: (PreviewPlayback) -> PreviewPlayback) = mutablePlayback.update(change)

    private sealed interface Prepared {
        class Unchanged(val missingCopies: Set<ReversalKey>, val reversedItems: List<Pair<String, ReversalKey>>) : Prepared
        class Failed(val reason: String) : Prepared
        class Ready(val plan: CompositionPlan, val built: BuiltComposition, val missingCopies: Set<ReversalKey>, val reversedItems: List<Pair<String, ReversalKey>>) : Prepared
    }

    /** What the player's periodic block writes to; holds no reference to the player or the session. */
    private class PositionSink(private val position: MutableStateFlow<Long>) {
        var publishing = false
        var lengthUs = 0L

        fun publish(timeUs: Long) {
            if (publishing) position.value = timeUs.coerceIn(0L, lengthUs)
        }
    }
}
