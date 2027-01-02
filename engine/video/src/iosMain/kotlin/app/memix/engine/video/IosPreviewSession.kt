package app.memix.engine.video

import app.memix.core.domain.Logger
import app.memix.core.domain.video.CopyFailure
import app.memix.core.domain.video.CopyKind
import app.memix.core.domain.video.PreviewPlayback
import app.memix.core.domain.video.PreviewSession
import app.memix.core.domain.project.videoLengthUs
import app.memix.core.domain.video.PreviewStatus
import app.memix.engine.video.copies.CopyOutcome
import app.memix.engine.video.copies.IosPreparedCopies
import app.memix.engine.video.copies.CopyKey
import app.memix.engine.video.copies.copyKeys
import app.memix.engine.video.copies.preparedItems
import app.memix.engine.video.copies.withPreparedClips
import app.memix.core.domain.voiceover.ClockSample
import app.memix.core.domain.video.ExportSettings
import app.memix.core.model.project.ChromaKey
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.Track
import app.memix.core.model.project.TrackKind
import app.memix.core.model.project.VideoTimeline
import app.memix.engine.video.compositor.CompositorAssets
import app.memix.engine.video.compositor.CompositorFraming
import app.memix.engine.video.compositor.LiveClipCutOuts
import app.memix.engine.video.compositor.LiveHidden
import app.memix.engine.video.compositor.LiveClipKey
import app.memix.engine.video.compositor.LiveClipLooks
import app.memix.engine.video.compositor.LiveClipMask
import app.memix.engine.video.compositor.IOS_VIDEO_DECODER_BUDGET
import app.memix.engine.video.compositor.LiveClipFraming
import app.memix.engine.video.compositor.LiveFrameState
import app.memix.engine.video.compositor.LiveOpacity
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

/** A photo shows the same picture at every time; one second is enough to hold it while a trim handle is dragged. */
private const val PHOTO_TRIM_PREVIEW_US = 1_000_000L

/** One frame at the default frame rate: the last frame of a source starts this long before its end. */
private const val FRAME_US = 1_000_000L / ExportSettings.DEFAULT_FRAME_RATE

private const val TRIM_TRACK_ID = "trim-preview"

/** [clip] over its whole source, from 0:00, silent, at 1x and forward: the composition a trim drag seeks in (the twin of Android's `wholeSourceOf`). */
private fun wholeSourceOf(clip: MediaClip): MediaClip {
    val lengthUs = when (clip.source.kind) {
        MediaKind.IMAGE -> PHOTO_TRIM_PREVIEW_US
        MediaKind.VIDEO, MediaKind.AUDIO -> clip.source.durationUs ?: clip.trimOutUs
    }
    return clip.copy(startUs = 0, trimInUs = 0, trimOutUs = lengthUs, audioDetached = true, speed = 1f, speedCurve = null, reversed = false, animation = null)
}

private fun lastFrameUs(wholeSource: MediaClip): Long = (wholeSource.trimOutUs - FRAME_US).coerceAtLeast(0L)

/** The project with only [wholeSource] on its main track: same canvas and frame, nothing else to decode. */
private fun trimProjectOf(project: Project, wholeSource: MediaClip): Project =
    project.copy(video = VideoTimeline(listOf(Track(TRIM_TRACK_ID, TrackKind.MAIN_VIDEO, listOf(wholeSource)))))

/**
 * The iOS [PreviewSession]: an `AVPlayer` over the `AVMutableComposition` that [AvCompositionBuilder] makes from the shared [CompositionPlan], drawn by the
 * `AVPlayerLayer` that [VideoPreviewSurface] hosts. Main thread only, like the interface says; the composition is built on a background dispatcher and
 * shown from the main one.
 *
 * Playing, pausing, seeking (exact at rest, within [SCRUB_TOLERANCE_US] while scrubbing), edits through [update] (the last project wins; the old picture stays
 * until the new composition is ready), the position flow, the trim frames and the live edits of overlays, opacity and framing work (drawn by the compositor,
 * `compositor/`). What a later ticket adds is a call that logs once and does nothing, naming its ticket: it never throws.
 *
 * Memory: the player's periodic time observer and the end-of-item observer are removed on every item swap or [close], and the periodic block captures only a
 * [PositionSink], never this session, so no reference cycle runs through the player's retained block.
 */
@OptIn(ExperimentalForeignApi::class)
internal class IosPreviewSession(
    project: Project,
    private val logger: Logger,
    private val preparedCopies: IosPreparedCopies,
    private val assets: CompositorAssets,
) : PreviewSession {
    /** What the surface draws. */
    val player = AVPlayer()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutablePlayback = MutableStateFlow(PreviewPlayback.Preparing)
    private val mutablePosition = MutableStateFlow(0L)
    private val positionSink = PositionSink(mutablePosition)

    // What the editor changes while a gesture runs; the compositor of every composition of this session reads it per frame, so none of it rebuilds anything.
    private val live = LiveFrameState()
    private val framing: VideoCompositionFactory = CompositorFraming.forPreview(live, assets, logger)
    private var shownFraming: VideoFraming? = null
    private var staleGestures: LiveFrameState.Snapshot? = null

    // A trim drag shows the whole source of its clip in a composition of its own (P1-06): [trimClip] is that source, [trimShown] says the player holds it.
    private var trimClip: MediaClip? = null
    private var trimShown = false
    private var trimSourceUs = 0L
    private var trimJob: Job? = null
    // Unified chase-coalescing state for interactive seeks (scrub, trim drag, paused live redraws); main thread only.
    private var seekGeneration = 0
    private var seekInFlight = false
    private var pendingSeekUs: Long? = null
    private var pendingSeekExact = false

    // Taken when playback starts and given back about 3 s after it stops (and at once in close()), so the user's music isn't held paused by an idle editor.
    private val sessionHold = PlaybackHold(scope)
    private var liveAudio: Map<String, LiveAudio> = emptyMap()

    private var currentProject = project
    private var shownPlan: CompositionPlan? = null
    private var shownItem: AVPlayerItem? = null
    private var buildJob: Job? = null
    private var copyJob: Job? = null
    private var copyingKeys: Set<CopyKey> = emptySet()
    private val settledWithoutCopy = HashMap<CopyKey, CopyOutcome>()
    private var itemWatch: Job? = null
    private var timeObserver: Any? = null
    private var endObserver: NSObjectProtocol? = null
    private var wantsToPlay = false

    // The clip shown alone over the transparency pattern; written on the main thread, copied into each build.
    private var onlyClipId: String? = null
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
        if (shownItem == null || scrubbing || trimShown) return
        when {
            // At the end, play starts over from the start, as a player's play button does.
            mutablePosition.value >= positionSink.lengthUs -> {
                mutablePosition.value = 0L
                seekDirect(0L, exact = true) { finished ->
                    if (finished && wantsToPlay && !scrubbing && !trimShown) startPlayer()
                }
            }
            // Settle any in-flight or queued seek at the current target before starting playback.
            seekInFlight || pendingSeekUs != null -> {
                seekDirect(mutablePosition.value, exact = true) { finished ->
                    if (finished && wantsToPlay && !scrubbing && !trimShown) startPlayer()
                }
            }
            else -> startPlayer()
        }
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
        if (shownItem != null && !trimShown) chaseSeek(clampedUs, exact = !scrubbing)
    }

    override fun setScrubbing(scrubbing: Boolean) {
        if (closed || this.scrubbing == scrubbing) return
        this.scrubbing = scrubbing
        // Back at rest the picture must be the exact frame of the last seek, not the nearest fast one.
        if (!scrubbing && shownItem != null && !trimShown) {
            seekDirect(mutablePosition.value, exact = true) { finished ->
                if (finished && wantsToPlay && !this.scrubbing && !trimShown) startPlayer()
            }
        }
    }

    override fun update(project: Project) {
        if (closed || project == currentProject) return
        currentProject = project
        // The new length bounds seeks at once; the composition that plays it follows.
        positionSink.lengthUs = project.videoLengthUs()
        mutablePosition.value = mutablePosition.value.coerceIn(0L, positionSink.lengthUs)
        publish { it.copy(isCatchingUp = true) }
        // A committed edit ends the gestures that showed it early: the new composition draws the project's own values (see showComposition).
        staleGestures = live.snapshot()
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
        if (closed || shownItem == null || trimShown) return
        chaseSeek(mutablePosition.value, exact = true)
    }

    // Playing, the next frame draws the change by itself; paused, a seek to where it is draws the frame again through the compositor.
    // Hand check P7-04b 7: a seek to the time the player is at must make the compositor draw again; if it does
    // not, the fallback is to set `item.videoComposition` again here, which forces a new frame.
    private fun redrawWhenPaused() {
        if (closed || shownItem == null || trimShown || mutablePlayback.value.isPlaying) return
        chaseSeek(mutablePosition.value, exact = true)
    }

    override fun setSilent(silent: Boolean) {
        if (closed) return
        player.volume = if (silent) 0f else 1f
    }

    // The player's time is what it is rendering now; the sound reaches the ear [IosAudioSession.outputLatencyUs] later (a few ms from the speaker, about 200 over
    // Bluetooth), and the voiceover is placed by what the user hears. The clock is the one the recorder stamps its first sample with.
    override fun sampleClock(): ClockSample? {
        if (closed || shownItem == null || trimShown) return null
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
        trimJob = null
        shownFraming?.close()
        shownFraming = null
        liveAudio = emptyMap()
        sessionHold.closeNow()
        AudioTaps.reportTiming()
    }

    // ---- live edits (P7-04a1a): written here, read by the compositor on every frame.

    override fun hideOverlay(itemId: String?) {
        if (closed) return
        // Showing it again on a frame an update is about to replace would flash the old picture: leave the flag set, the new composition's arrival clears it.
        if (itemId == null && mutablePlayback.value.isCatchingUp) return
        live.hiddenOverlay = itemId?.let { LiveHidden(it) }
        redrawWhenPaused()
    }

    override fun previewOpacity(itemId: String, opacity: Float?) {
        if (closed) return
        live.opacity = opacity?.let { LiveOpacity(itemId, it) }
        if (opacity != null) redrawWhenPaused()
    }

    override fun previewClipFraming(itemId: String, framing: Transform?) {
        if (closed) return
        live.framing = framing?.let { LiveClipFraming(itemId, it) }
        redrawWhenPaused()
    }

    // Any main clip can be drawn framed at any frame, so there is nothing to prepare (Android rebuilds a movable composition once per selection).
    override fun armClipFraming(itemId: String?) = Unit

    // ---- trim frames

    override fun showTrimFrame(clip: MediaClip, sourceTimeUs: Long) {
        if (closed) return
        val whole = wholeSourceOf(clip)
        trimSourceUs = sourceTimeUs.coerceIn(0L, lastFrameUs(whole))
        if (trimClip != whole) {
            // The first frame of a drag: build the clip's composition; it starts at the newest time asked for.
            trimClip = whole
            trimShown = false
            startTrimBuild(whole)
            return
        }
        if (trimShown) chaseSeek(trimSourceUs, exact = false)
    }

    override fun endTrimFrames() {
        if (closed || trimClip == null) return
        trimJob?.cancel()
        trimJob = null
        trimClip = null
        if (!trimShown) return
        // The project's composition is built again at the position the editor holds (the editor commits the trim first, so it is the new one).
        trimShown = false
        shownPlan = null
        startBuild(currentProject)
    }

    private fun startTrimBuild(whole: MediaClip) {
        trimJob?.cancel()
        val project = currentProject
        trimJob = scope.launch {
            val built = withContext(Dispatchers.Default) { buildTrimComposition(project, whole) }
            if (closed || trimClip != whole) return@launch built?.framing?.close() ?: Unit
            if (built == null) return@launch logger.error(TAG, "Trim preview unavailable")
            showTrim(built)
        }
    }

    // A trim preview that can't be built leaves the last frame on screen: the drag and the project still work.
    private suspend fun buildTrimComposition(project: Project, whole: MediaClip): BuiltComposition? = try {
        val plan = (CompositionPlanner.plan(trimProjectOf(project, whole), keepSilentItems = false, videoDecoderBudget = IOS_VIDEO_DECODER_BUDGET) as? PlanResult.Ready)?.plan
        plan?.let { AvCompositionBuilder(it, framing).build() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private fun showTrim(built: BuiltComposition) {
        val item = AVPlayerItem(built.composition)
        built.framing?.let { item.videoComposition = it.composition }
        item.forwardPlaybackEndTime = microsToCMTime(built.durationUs)
        val previous = shownFraming
        swapItem(item)
        shownFraming = built.framing
        previous?.close()
        trimShown = true
        shownPlan = null
        liveAudio = emptyMap()
        positionSink.publishing = false
        chaseSeek(trimSourceUs, exact = false)
    }

    // ---- keys, masks, looks, cut-out settings and caption hiding (P7-04a1b): written here, read by the compositor on every frame, so a slider needs no rebuild.

    override fun hideCaption(itemId: String?) {
        if (closed) return
        // Showing it again on a frame an update is about to replace would flash the old caption: leave the flag set, the new composition's arrival clears it.
        if (itemId == null && mutablePlayback.value.isCatchingUp) return
        live.hiddenCaption = itemId?.let { LiveHidden(it) }
        redrawWhenPaused()
    }

    override fun previewChromaKey(itemId: String, key: ChromaKey) {
        if (closed) return
        live.key = LiveClipKey(itemId, key)
        redrawWhenPaused()
    }

    override fun previewMask(itemId: String, mask: ClipMask) {
        if (closed) return
        live.mask = LiveClipMask(itemId, mask)
        redrawWhenPaused()
    }

    override fun previewCutOut(itemId: String, settings: VideoCutOut?) {
        if (closed) return
        val others = live.cutOuts?.byItem.orEmpty() - itemId
        live.cutOuts = LiveClipCutOuts(if (settings == null) others else others + (itemId to settings))
        redrawWhenPaused()
    }

    // A filter the composition wasn't built with has its table read first (a few milliseconds), then the frame is drawn with it.
    override fun previewLook(itemId: String, look: ClipLook) {
        if (closed) return
        live.looks = LiveClipLooks(live.looks?.byItem.orEmpty() + (itemId to look))
        val filterId = look.filter?.id
        if (filterId == null || assets.luts.isLoaded(filterId)) return redrawWhenPaused()
        scope.launch {
            withContext(Dispatchers.Default) { assets.prepare(look) }
            if (!closed) redrawWhenPaused()
        }
    }

    // The cut-out clip shown alone over the transparency pattern (P4-13): a new composition of the same plan without the rest (Android's rebuild), at the same position.
    override fun showOnlyClip(itemId: String?) {
        if (closed || onlyClipId == itemId) return
        onlyClipId = itemId
        startBuild(currentProject)
    }

    // A slider moves an effect's Intensity: the next frame draws the new list, no rebuild (Android's LiveEffects). Nothing to change before a composition is shown.
    override fun previewEffectIntensity(itemId: String, intensity: Float) {
        if (closed) return
        val spans = live.effectSpans ?: return
        live.effectSpans = spans.map { if (it.itemId == itemId) it.copy(intensity = intensity) else it }
        redrawWhenPaused()
    }

    private fun startBuild(project: Project) {
        buildJob?.cancel()
        val previousPlan = shownPlan
        val only = onlyClipId
        buildJob = scope.launch {
            val prepared = withContext(Dispatchers.Default) { prepare(project, previousPlan, only) }
            show(prepared)
        }
    }

    // A reversed clip plays black and silent until its copy is made (spec P4-10 shows its first frame on Android; photos and stills are drawn by P7-04a1 here), a smooth one plays the file (L-59), one that keeps only its voice or only the rest
    // plays all of its sound (L-61),
    // and the preview is rebuilt when the copies are ready. Copies are made one at a time, off the main thread; the ones already being made keep going
    // through an edit that doesn't change which ranges are needed.
    private fun makeMissingCopies(missing: Set<CopyKey>, items: List<Pair<String, CopyKey>>) {
        // A clip that no longer asks for a copy is forgotten, so switching it on again tries again.
        settledWithoutCopy.keys.retainAll(items.map { it.second }.toSet())
        val wanted = missing - settledWithoutCopy.keys
        if (wanted == copyingKeys) return
        copyJob?.cancel()
        copyingKeys = wanted
        if (wanted.isEmpty()) {
            copyJob = null
            publishCopiesSettled(items)
            return
        }
        copyJob = scope.launch {
            val keys = wanted.toList()
            for ((index, key) in keys.withIndex()) {
                val outcome = preparedCopies.make(key) { fraction -> publishPercent(((index + fraction) / keys.size * PERCENT).toInt(), key.kind) }
                if (outcome !is CopyOutcome.Ready) settledWithoutCopy[key] = outcome
            }
            copyingKeys = emptySet()
            publishCopiesSettled(items)
            // The copies are on disk now: the same project builds again, this time with them.
            startBuild(currentProject)
        }
    }

    private fun publishCopiesSettled(items: List<Pair<String, CopyKey>>) {
        val failures = items.mapNotNull { (itemId, key) -> (settledWithoutCopy[key] as? CopyOutcome.Failed)?.let { CopyFailure(itemId, key.kind, it.noSpace, it.tooLong) } }
        publish { it.copy(copyPercents = emptyMap(), copyFailures = failures) }
    }

    private fun publishPercent(percent: Int, kind: CopyKind) = publish { it.copy(copyPercents = mapOf(kind to percent)) }

    // Runs on a background thread: reads the media files.
    private suspend fun prepare(project: Project, previousPlan: CompositionPlan?, onlyClipId: String?): Prepared = try {
        when (val planned = CompositionPlanner.plan(project, keepSilentItems = true, videoDecoderBudget = IOS_VIDEO_DECODER_BUDGET)) {
            is PlanResult.Unplayable -> Prepared.Failed("the project can't be played: ${planned.problem}")
            // An edit the plan doesn't see (beat markers, a rename) needs no new composition.
            is PlanResult.Ready -> {
                val keys = planned.plan.copyKeys()
                val pieces = keys.associateWith { preparedCopies.readyCopy(it) }
                // Slow and backward, and not ready: the plain reversed copy if there is one.
                val preparedPlan = planned.plan.withPreparedClips { key -> pieces[key] ?: if (key.reversed && key.smooth != null) preparedCopies.readyCopy(key.copy(smooth = null)) else null }
                val plan = onlyClipId?.let(preparedPlan::withOnlyClip) ?: preparedPlan
                assets.prepare(plan)
                // Effect items are read live by the compositor (LiveFrameState.effectSpans), so an edit of them alone is not a new composition.
                if (previousPlan != null && plan.copy(effects = emptyList()) == previousPlan.copy(effects = emptyList())) {
                    Prepared.Unchanged(keys.filterTo(HashSet()) { pieces[it] == null }, planned.plan.preparedItems(), plan.effects)
                } else {
                    Prepared.Ready(plan, AvCompositionBuilder(plan, framing, liveAudio = true).build(), keys.filterTo(HashSet()) { pieces[it] == null }, planned.plan.preparedItems())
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
                // An effect-only edit changes nothing else: a paused picture is drawn again (Android's showEffectEdit).
                val effectsChanged = live.effectSpans != prepared.effects
                live.effectSpans = prepared.effects
                makeMissingCopies(prepared.missingCopies, prepared.preparedItems)
                publish {
                // A failed build earlier leaves the old composition on screen: an equal plan means that picture is right again.
                    it.copy(isCatchingUp = false, status = if (shownItem != null) PreviewStatus.READY else it.status)
                }
                if (effectsChanged) redrawWhenPaused()
            }
            is Prepared.Failed -> fail(prepared.reason)
            is Prepared.Ready -> {
                makeMissingCopies(prepared.missingCopies, prepared.preparedItems)
                showComposition(prepared.plan, prepared.built)
            }
        }
    }

    private fun showComposition(plan: CompositionPlan, built: BuiltComposition) {
        built.notRendered.forEach { logger.debug(TAG, "Not drawn on iOS yet: $it") }
        // While a trim drag shows the whole source, the project's picture waits: endTrimFrames builds the newest project.
        if (trimClip != null) return built.framing?.close() ?: Unit
        positionSink.lengthUs = built.durationUs
        positionSink.publishing = false
        val item = AVPlayerItem(built.composition)
        built.framing?.let { item.videoComposition = it.composition }
        item.audioMix = built.audio?.mix
        liveAudio = built.audio?.live.orEmpty()
        // A guard: nothing past the plan's length plays, whatever the tracks hold.
        item.forwardPlaybackEndTime = microsToCMTime(built.durationUs)
        val previousFraming = shownFraming
        // Before the swap: the new item's first frame must not draw with the old effect list.
        live.effectSpans = plan.effects
        swapItem(item)
        shownFraming = built.framing
        previousFraming?.close()
        shownPlan = plan
        // Safe only because the editor's stand-in (or finger) outlives the edit: the live values are let go here, once the rebuilt composition is on screen, never before.
        staleGestures?.let { live.clearIfUnchanged(it) }
        staleGestures = null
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
        seekGeneration += 1
        seekInFlight = false
        pendingSeekUs = null
        pendingSeekExact = false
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
        if (wasPlaying && shownItem != null && !trimShown) mutablePosition.value = cmTimeToMicros(player.currentTime()).coerceIn(0L, positionSink.lengthUs)
    }

    // Supersedes any in-flight or queued seek immediately (e.g. scrub release or starting playback from a new time).
    private fun seekDirect(timeUs: Long, exact: Boolean, onDone: (Boolean) -> Unit = {}) {
        seekGeneration += 1
        seekInFlight = true
        pendingSeekUs = null
        pendingSeekExact = false
        val generation = seekGeneration
        seekPlayer(timeUs, exact) { finished ->
            if (generation != seekGeneration) return@seekPlayer
            seekInFlight = false
            onDone(finished)
            if (generation != seekGeneration) return@seekPlayer
            val nextUs = pendingSeekUs ?: return@seekPlayer
            val nextExact = pendingSeekExact
            pendingSeekUs = null
            pendingSeekExact = false
            chaseSeek(nextUs, nextExact)
        }
    }

    // One interactive seek in flight at a time (chase pattern): rapid scrubs, trim drags and paused live edits
    // coalesce to the newest position without stacking AVPlayer seeks.
    private fun chaseSeek(timeUs: Long, exact: Boolean) {
        if (seekInFlight) {
            pendingSeekExact = if (pendingSeekUs == timeUs) pendingSeekExact || exact else exact
            pendingSeekUs = timeUs
            return
        }
        seekInFlight = true
        val generation = seekGeneration
        seekPlayer(timeUs, exact) { _ ->
            if (generation != seekGeneration) return@seekPlayer
            seekInFlight = false
            val nextUs = pendingSeekUs ?: return@seekPlayer
            val nextExact = pendingSeekExact
            pendingSeekUs = null
            pendingSeekExact = false
            chaseSeek(nextUs, nextExact)
        }
    }

    private fun seekPlayer(timeUs: Long, exact: Boolean, onDone: (Boolean) -> Unit) {
        val tolerance = microsToCMTime(if (exact) 0L else SCRUB_TOLERANCE_US)
        // AVPlayer invokes seek completion blocks on an arbitrary internal queue; dispatch back to Main
        // before mutating session state or calling AVPlayer controls (D4 / EXP-11).
        player.seekToTime(microsToCMTime(timeUs), tolerance, tolerance) { finished ->
            scope.launch(Dispatchers.Main) { if (!closed) onDone(finished) }
        }
    }

    private fun fail(reason: String) {
        logger.error(TAG, "Preview failed: $reason")
        stopPlayer()
        wantsToPlay = false
        publish { it.copy(status = PreviewStatus.FAILED, isPlaying = false, isCatchingUp = false) }
    }

    private fun publish(change: (PreviewPlayback) -> PreviewPlayback) = mutablePlayback.update(change)

    private sealed interface Prepared {
        class Unchanged(val missingCopies: Set<CopyKey>, val preparedItems: List<Pair<String, CopyKey>>, val effects: List<EffectSpan>) : Prepared
        class Failed(val reason: String) : Prepared
        class Ready(val plan: CompositionPlan, val built: BuiltComposition, val missingCopies: Set<CopyKey>, val preparedItems: List<Pair<String, CopyKey>>) : Prepared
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
