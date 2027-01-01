package app.memix.engine.video

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.Trace
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.ExperimentalApi
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.DefaultGlFrameProcessor
import androidx.media3.exoplayer.DecoderCounters
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.transformer.Composition
import androidx.media3.transformer.CompositionPlayer
import app.memix.core.domain.Logger
import app.memix.core.domain.project.updateClipLook
import app.memix.core.domain.project.videoLengthUs
import app.memix.core.domain.video.ExportSettings
import app.memix.core.domain.video.CopyFailure
import app.memix.core.domain.video.PreviewPlayback
import app.memix.core.domain.video.PreviewSession
import app.memix.core.domain.video.PreviewStatus
import app.memix.engine.video.copies.CopyState
import app.memix.engine.video.copies.CopyKey
import app.memix.engine.video.copies.PreparedClips
import app.memix.engine.video.copies.PreparedPlan
import app.memix.engine.video.copies.percents
import app.memix.core.domain.voiceover.ClockSample
import app.memix.core.model.project.ChromaKey
import app.memix.core.model.project.ClipLook
import app.memix.core.model.project.ClipMask
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.model.project.CanvasBackground
import app.memix.core.model.project.Transform
import app.memix.core.model.project.VideoCutOut
import app.memix.core.model.project.Track
import app.memix.core.model.project.TrackKind
import app.memix.core.domain.cutout.CutOutCacheLayout
import java.io.File
import app.memix.core.model.project.VideoTimeline
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The Android [PreviewSession]: the project's [CompositionPlan], built into the same Media3 composition as the
 * export, played by Media3's CompositionPlayer on the main thread. The Compose surface ([VideoPreviewSurface])
 * shows [player].
 *
 * Planning, file checks and building run on [ioDispatcher]; only `setComposition` runs on the main thread. A newer
 * [update] cancels a build that is still running, so quick edits only render the last project.
 *
 * An edit never blanks the picture: from the second composition on, CompositionPlayer keeps its video graph and
 * output surface and only rebuilds the sequence players, so the surface keeps its last frame until the edited
 * project's first frame replaces it (Media3 1.11.1; TECHNICAL_DESIGN → Preview → Edits). A composited preview
 * (overlays or transitions) instead gets a new player for every composition and after every seek ([playerFor], BUG-004).
 *
 * While a trim handle is dragged ([showTrimFrame]) the player shows a one-clip composition of that clip's whole
 * source instead, built once per drag; each drag frame is a scrubbing seek in it. [positionUs] keeps the project's
 * time throughout, and seeks and play meant for the project wait until its composition is back on the player.
 */
@OptIn(UnstableApi::class, ExperimentalApi::class)
internal class Media3PreviewSession(
    private val context: Context,
    private val sourceResolver: MediaSourceResolver,
    private val captionRenderer: AndroidCaptionRenderer,
    private val decoderBudget: VideoDecoderBudget,
    private val logger: Logger,
    private val ioDispatcher: CoroutineDispatcher,
    private val lutTables: LutTables,
    /** Prepares the reversed copies of reversed clips (P4-10) and swaps them into each plan; its copies stop when this session closes. */
    private val preparedClips: PreparedClips,
    project: Project,
    /** Hand-check builds: log where each sound is heard in the mix ([SoundOnsetLog]). */
    private val measureSoundOnsets: Boolean = false,
) : PreviewSession {
    // CompositionPlayer must be used from the thread that created it: the main thread.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val projects = MutableStateFlow(project)

    // The clip whose source a trim drag shows instead of the project: null when no drag is on. Normalized to its
    // whole source, so it stays equal for the whole drag and the composition is built once.
    private val trimClip = MutableStateFlow<MediaClip?>(null)
    private var trimSourceUs = 0L
    private var playerShowsTrim = false

    // isCatchingUp clears only on the first frame of the newest update, not of an older one still on its way.
    private var updateCount = 0
    private var shownUpdate = 0

    // Whether the player was built with the video graph that composites overlays (see playerFor).
    private var playerComposites = false

    // The canvas size of the composition on the player, which becomes the picture's at its first frame.
    private var playerCanvasSize: PixelSize? = null

    private val mutablePlayback = MutableStateFlow(PreviewPlayback.Preparing)
    override val playback: StateFlow<PreviewPlayback> = mutablePlayback.asStateFlow()

    private val mutablePosition = MutableStateFlow(0L)
    override val positionUs: StateFlow<Long> = mutablePosition.asStateFlow()

    // Created only once a composition is ready: a CompositionPlayer released before it ever got one keeps its
    // playback thread running (Media3 1.11.1).
    private val mutablePlayer = MutableStateFlow<CompositionPlayer?>(null)

    /** What the preview surface shows; null until the first composition is ready, and again after [close]. */
    val player: StateFlow<CompositionPlayer?> = mutablePlayer.asStateFlow()

    // The newest project's length, so a seek before its composition is ready already lands inside it.
    private var lengthUs = project.videoLengthUs()
    private var scrubbing = false
    private var closed = false

    // A voiceover is recording without headphones (P3-08): the picture plays, the sound doesn't.
    private var silent = false

    // The live gains of the composition on the player, with the volume it already applies per sound.
    private var liveVolumes = LiveVolumes(emptyMap(), emptyMap())

    // The caption the editor draws itself (typing, a gesture), and the hide switch of the composition on the player.
    // Each composition has its own switch, so a rebuild in flight never shows a caption the old frame hides, or the
    // other way round.
    private var requestedHiddenCaption: String? = null
    private var shownCaptions: CaptionVisibility? = null

    // The same for the overlay a finger moves (P4-01b): the compositor of the composition on the player draws it at alpha 0.
    private var requestedHiddenOverlay: String? = null
    private var requestedLiveOpacity: LiveOpacity? = null
    private var shownOverlays: OverlayVisibility? = null

    // The green screen sliders' newest key (P4-04): kept for a composition still being built, and written to the shown one's shaders.
    private var requestedLiveKey: Pair<String, ChromaKey>? = null
    // The removed backgrounds' cache and live settings, one for the session so a slider's live value survives the rebuilds a project change makes (P4-13b).
    private val cutOutSource = CutOutMaskSource(File(context.cacheDir, CutOutCacheLayout.ROOT_NAME))
    private var shownKeys: Map<String, LiveChromaKey> = emptyMap()

    // The same for the mask's live moves (P4-03b).
    private var requestedLiveMask: Pair<String, ClipMask>? = null
    private var shownMasks: Map<String, LiveMask> = emptyMap()

    // A finger's newest place for one main clip (P4-16), kept for a composition still being built; null once it lets go. The armed clip is built movable,
    // so its first drag is drawn live; read by prepare() on the I/O thread.
    private var requestedLiveFraming: Pair<String, Transform>? = null
    private var shownFramings: Map<String, LiveFraming> = emptyMap()
    @Volatile
    private var armedFramingId: String? = null

    // The clip the Remove background panel shows alone over a checkerboard (P4-13); null shows the whole composition.
    private var onlyClipId: String? = null

    // A paused frame redrawn for a moving finger: one seek at a time, and the newest place once it is done (a finger moves faster than a frame is drawn).
    private var framingSeekPending = false
    private var framingSeekAgain = false
    // The look sliders' newest look per clip (P4-07), the shown composition's live looks, and a counter that asks for a new composition when a
    // look needs a shader pass or a filter the shown one wasn't built with (the first drag on a clip with no look).
    private val requestedLiveLooks = mutableMapOf<String, ClipLook>()
    private var shownLooks: Map<String, LiveLook> = emptyMap()
    private val lookRebuilds = MutableStateFlow(0)

    // The prepared copies the shown composition was built for, and how each stood then (P4-10, L-59): a copy that finishes or fails asks for a new composition,
    // and one that only moves on publishes its percent.
    private var shownCopies: Map<CopyKey, CopyState?> = emptyMap()
    private val lookRebuildGate = LookRebuildGate()

    // The shown composition's live effect items (P4-06), or null when it was built without the effects pass: edits of effect items then move the
    // list the player draws from its next frame, with no new composition.
    private var shownEffects: LiveEffects? = null
    private var shownStickers: StickerOverlay? = null
    private val positionTicker = FrameTicker(::publishPlayerPosition)
    private val headphonesUnplugged = HeadphonesUnpluggedReceiver(context, onUnplugged = ::pause)
    // The rebuild a composited player needs after a seek, waiting to see that the seek wasn't a scroll's first.
    private var seekRebuild: Job? = null
    private val playSpan = PlaySpanLog(logger)
    private val showTiming = ShowTimingLog(logger)
    private var firstFrameWatch: Job? = null

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_READY -> publish { it.copy(status = PreviewStatus.READY) }
                Player.STATE_ENDED -> stopAtEnd()
                Player.STATE_IDLE, Player.STATE_BUFFERING -> Unit
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) = onPlayingChanged(isPlaying)

        // Audio focus loss, the end, or our own play and pause.
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = publish { it.copy(isPlaying = playWhenReady) }

        // Media3 would resume by itself after a call; the editor stays paused instead (spec P1-04 → Playback).
        override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
            if (playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS) pause()
        }

        override fun onRenderedFirstFrame() {
            if (playerShowsTrim) return
            firstFrameWatch?.cancel()
            showTiming.firstFrameShown()
            val caughtUp = shownUpdate == updateCount
            publish { it.copy(firstFrameShown = true, isCatchingUp = it.isCatchingUp && !caughtUp, shownCanvasSize = playerCanvasSize) }
        }

        override fun onPlayerError(error: PlaybackException) = fail("playback error ${error.errorCodeName}", error)
    }

    init {
        showTiming.start(ShowTimingLog.Change.OPEN)
        scope.launch {
            // A change of effect items alone is not a new composition (see sameComposition), so the project is read here, not taken from the flow.
            combine(projects.distinctUntilChanged(::sameComposition), trimClip, lookRebuilds) { _, clip, _ -> clip }.collectLatest { clip ->
                val next = projects.value
                if (clip != null) {
                    showTrimComposition(withContext(ioDispatcher) { prepare(trimProjectOf(next, clip), trimPreview = true) })
                } else {
                    val update = updateCount
                    captionRenderer.prepare()
                    val withLooks = requestedLiveLooks.entries.fold(next) { project, (itemId, look) -> project.updateClipLook(itemId) { look } }
                    show(withContext(ioDispatcher) { prepare(withLooks) }, update)
                }
            }
        }
        scope.launch { preparedClips.changes.collect { onCopiesChanged() } }
    }

    // A prepared copy moved on (P4-10, L-59, L-61): a new percent is published as it is; a copy that finished or failed needs a new composition, which plays it (or goes on
    // without it and lets the editor switch what it was for off).
    private suspend fun onCopiesChanged() {
        val shown = shownCopies
        if (shown.isEmpty()) return
        val now = withContext(ioDispatcher) { preparedClips.statesOf(shown.keys) }
        val settled = now.any { (key, state) -> shown[key].settledKind() != state.settledKind() }
        if (settled) return startRebuild()
        publish { it.copy(copyPercents = now.percents()) }
    }

    // What a copy's state means for the composition: only a change between these asks for a new one.
    private fun CopyState?.settledKind(): Int = when (this) {
        is CopyState.Ready -> 1
        is CopyState.Failed -> 2
        // Plays the file itself, as while it was being looked at.
        is CopyState.Preparing, is CopyState.NotNeeded, null -> 0
    }

    override fun play() {
        if (closed) return
        publish { it.copy(isPlaying = true) }
        // During a trim drag the player holds the trim composition; the project plays once it's back.
        // A compositing player still buffering after a seek never gets ready (see seekTo), so it is rebuilt and starts from there.
        if (!playerShowsTrim) mutablePlayer.value?.let { player ->
            if (playerComposites && (seekRebuild?.isActive == true || player.playbackState == Player.STATE_BUFFERING)) startRebuild() else player.play()
        }
    }

    override fun pause() {
        if (closed) return
        publish { it.copy(isPlaying = false) }
        mutablePlayer.value?.pause()
    }

    override fun seekTo(positionUs: Long) {
        if (closed) return
        val clampedUs = positionUs.coerceIn(0, lengthUs)
        mutablePosition.value = clampedUs
        // Before the first composition (or while the trim composition is on) there is nothing of the project to seek
        // in; its composition starts at this position instead.
        if (playerShowsTrim) return
        mutablePlayer.value?.let { player ->
            // Dispatch only. Compare with SurfaceView presentation in Perfetto, especially after a drag ends.
            Trace.beginSection(if (scrubbing) "Memix.scrubSeek" else "Memix.seek")
            try {
                player.seekTo(playerStartMs(clampedUs))
            } finally {
                Trace.endSection()
            }
        }
        // A compositing player doesn't get ready again after a seek (Media3 1.11.1, BUG-004), so it is rebuilt at the new place;
        // under a finger it only seeks, and is rebuilt once when the finger lifts (setScrubbing).
        if (playerComposites && !scrubbing) rebuildAfterSeek()
    }

    // Waits a moment: a scroll's first seek arrives before its setScrubbing(true), and its last one right after setScrubbing(false).
    private fun rebuildAfterSeek() {
        seekRebuild?.cancel()
        seekRebuild = scope.launch {
            delay(SEEK_SETTLE_MS)
            if (!scrubbing && trimClip.value == null) startRebuild()
        }
    }

    // A compositing player asked for the very end fails in a still layer that has no frame left there (Media3 1.11.1), so it
    // is asked for the last frame instead.
    private fun playerStartMs(positionUs: Long): Long =
        (if (playerComposites) positionUs.coerceAtMost((lengthUs - LAST_FRAME_US).coerceAtLeast(0)) else positionUs) / MICROS_PER_MILLI

    // Media3's scrubbing mode keeps decoders warm and may show the nearest fast frame while many seeks arrive.
    override fun setScrubbing(scrubbing: Boolean) {
        if (closed || this.scrubbing == scrubbing) return
        this.scrubbing = scrubbing
        mutablePlayer.value?.setScrubbingModeEnabled(scrubbing)
        if (!scrubbing && playerComposites && !playerShowsTrim) rebuildAfterSeek()
    }

    override fun update(project: Project) {
        // An equal project renders nothing new, so there is no edit to time.
        if (closed || project == projects.value) return
        if (sameComposition(projects.value, project)) return showEffectEdit(project)
        // This edit's composition is the rebuild a pending seek waits for.
        seekRebuild?.cancel()
        // A committed caption edit ends its stand-in: the new composition draws the caption itself.
        requestedHiddenCaption = null
        requestedHiddenOverlay = null
        requestedLiveOpacity = null
        requestedLiveKey = null
        requestedLiveMask = null
        requestedLiveFraming = null
        requestedLiveLooks.clear()
        showTiming.start(ShowTimingLog.Change.EDIT)
        lengthUs = project.videoLengthUs()
        updateCount++
        publish { it.copy(isCatchingUp = true) }
        projects.value = project
    }

    // An edit of effect or sticker items only (add, move, trim, Intensity, opacity, delete among others): the effects pass and the sticker overlay read their items live, so the player draws the
    // new list from its next frame. The project is kept for the next composition; paused, a seek to where it is draws the frame again.
    // Skips the show-timing, catching-up and caption bookkeeping of update() on purpose: nothing is rebuilt, so there is nothing to wait for.
    private fun showEffectEdit(project: Project) {
        projects.value = project
        shownEffects?.spans = effectSpansOf(project)
        shownStickers?.stickers = stickerClipsOf(project)
        // A committed sticker edit ends its stand-in too, as a caption's does in update().
        requestedHiddenCaption = null
        shownCaptions?.hiddenItemId = null
        redrawWhenPaused(commitFollows = false)
    }

    override fun previewEffectIntensity(itemId: String, intensity: Float) {
        if (closed) return
        val live = shownEffects ?: return
        live.spans = live.spans.map { if (it.itemId == itemId) it.copy(intensity = intensity) else it }
        redrawWhenPaused()
    }

    // A sticker's picture finished opening on its own thread: a paused preview draws it now (a playing one shows it on its next frame).
    private fun redrawAfterPictureOpened() {
        Handler(Looper.getMainLooper()).post { if (!closed) redrawWhenPaused() }
    }

    // Draws the paused picture again after a live change; playing, the next frame shows it by itself. A compositing player draws
    // nothing on a seek and is left buffering by it (Media3 1.11.1, BUG-004), so only a change no commit follows rebuilds it.
    // ponytail: a paused composited preview shows a finger's change when it lifts (BUG-016); a rebuild per move would stall the finger.
    private fun redrawWhenPaused(commitFollows: Boolean = true) {
        if (playerShowsTrim || mutablePlayback.value.isPlaying) return
        val player = mutablePlayer.value ?: return
        when {
            !playerComposites -> player.seekTo(player.currentPosition)
            !commitFollows -> startRebuild()
        }
    }

    override fun showTrimFrame(clip: MediaClip, sourceTimeUs: Long) {
        if (closed) return
        val wholeSource = wholeSourceOf(clip)
        trimSourceUs = sourceTimeUs.coerceIn(0, lastFrameUs(wholeSource))
        if (trimClip.value != wholeSource) {
            // The first frame of a drag: build the clip's composition; it starts at the newest time asked for.
            playerShowsTrim = false
            trimClip.value = wholeSource
            return
        }
        if (playerShowsTrim) mutablePlayer.value?.seekTo(trimSourceUs / MICROS_PER_MILLI)
    }

    override fun previewVolume(itemId: String, volume: Float) {
        val committed = liveVolumes.committed[itemId] ?: return
        // The live gain multiplies the committed level; at 0% there's no fixed step, so it's the level itself.
        liveVolumes.gains[itemId]?.factor = if (committed > 0f) volume / committed else volume
    }

    override fun previewFades(itemId: String, fadeInUs: Long, fadeOutUs: Long) {
        liveVolumes.fades[itemId]?.let {
            it.fadeInUs = fadeInUs
            it.fadeOutUs = fadeOutUs
        }
    }

    override fun previewBass(itemId: String, bassBoost: Float, distortion: Float) {
        liveVolumes.bass[itemId]?.let {
            it.bassBoost = bassBoost
            it.distortion = distortion
        }
    }

    override fun setSilent(silent: Boolean) {
        if (closed) return
        this.silent = silent
        mutablePlayer.value?.volume = playerVolume()
    }

    override fun sampleClock(): ClockSample? {
        val player = mutablePlayer.value
        if (closed || player == null || playerShowsTrim) return null
        // The player's own clock follows what is heard; the reading and the clock's time are taken together.
        val positionUs = player.currentPosition * MICROS_PER_MILLI
        return ClockSample(positionUs, System.nanoTime())
    }

    private fun playerVolume(): Float = if (silent) 0f else 1f

    override fun hideCaption(itemId: String?) {
        if (closed) return
        requestedHiddenCaption = itemId
        val shown = shownCaptions ?: return
        if (shown.hiddenItemId == itemId) return
        shown.hiddenItemId = itemId
        // Showing it again on a frame an update is about to replace would flash the old caption: leave that frame.
        if (itemId == null && mutablePlayback.value.isCatchingUp) return
        // Edits pause first. The frame is drawn again through the overlay, without a rebuild. Showing it again commits nothing,
        // so a composited preview rebuilds: one built meanwhile would lack it.
        redrawWhenPaused(commitFollows = itemId != null)
    }

    override fun hideOverlay(itemId: String?) {
        if (closed) return
        requestedHiddenOverlay = itemId
        val shown = shownOverlays ?: return
        if (shown.hiddenItemId == itemId) return
        shown.hiddenItemId = itemId
        if (itemId == null && mutablePlayback.value.isCatchingUp) return
        redrawWhenPaused(commitFollows = itemId != null)
    }

    override fun previewOpacity(itemId: String, opacity: Float?) {
        if (closed) return
        // Kept for a composition still being built, which takes it when it is shown (as for a hidden overlay).
        requestedLiveOpacity = opacity?.let { LiveOpacity(itemId, it) }
        // An overlay's or a sticker's (item ids are unique): each composition takes the one that is its own.
        shownStickers?.liveOpacity = requestedLiveOpacity
        shownOverlays?.liveOpacity = requestedLiveOpacity
        if (opacity == null || (shownOverlays == null && shownStickers == null)) return
        redrawWhenPaused()
    }

    override fun previewChromaKey(itemId: String, key: ChromaKey) {
        if (closed) return
        requestedLiveKey = itemId to key
        val live = shownKeys[itemId] ?: return
        live.key = key
        redrawWhenPaused()
    }

    override fun previewCutOut(itemId: String, settings: VideoCutOut?) {
        if (closed) return
        cutOutSource.preview(itemId, settings)
        redrawWhenPaused()
    }

    override fun previewMask(itemId: String, mask: ClipMask) {
        if (closed) return
        requestedLiveMask = itemId to mask
        val live = shownMasks[itemId] ?: return
        live.mask = mask
        redrawWhenPaused()
    }

    override fun previewClipFraming(itemId: String, framing: Transform?) {
        if (closed) return
        requestedLiveFraming = framing?.let { itemId to it }
        val live = shownFramings[itemId] ?: return
        live.override = framing
        // Playing, the next frame draws it; paused, a seek to where it is draws the frame again through the shader (see redrawWhenPaused).
        if (!playerShowsTrim && !playerComposites && !mutablePlayback.value.isPlaying) redrawFramingFrame()
    }

    // At most one redraw in flight: a finger that moves meanwhile gets one more, with its newest place, one frame later.
    private fun redrawFramingFrame() {
        if (framingSeekPending) {
            framingSeekAgain = true
            return
        }
        val player = mutablePlayer.value ?: return
        framingSeekPending = true
        player.seekTo(player.currentPosition)
        scope.launch {
            delay(FRAMING_REDRAW_MS)
            framingSeekPending = false
            if (framingSeekAgain) {
                framingSeekAgain = false
                redrawFramingFrame()
            }
        }
    }

    override fun armClipFraming(itemId: String?) {
        if (closed || armedFramingId == itemId) return
        armedFramingId = itemId
        if (itemId == null || itemId in shownFramings) return
        val project = projects.value
        // A blurred copy behind the clip would slide with it, so over Blur the clip moves on release only (a known limit).
        if (project.canvas.background == CanvasBackground.Blur) return
        val isMainClip = project.video?.tracks.orEmpty().any { it.kind == TrackKind.MAIN_VIDEO && it.items.any { item -> item.id == itemId } }
        if (isMainClip && lookRebuildGate.request()) startRebuild()
    }

    override fun showOnlyClip(itemId: String?) {
        if (closed || onlyClipId == itemId) return
        onlyClipId = itemId
        // A new composition without (or with only) that clip; the position stays, as for any rebuild.
        startRebuild()
    }

    // Playing, the next frame draws the new picture by itself; a seek then would only stutter it.
    override fun redrawFrame() {
        if (!closed) redrawWhenPaused(commitFollows = false)
    }

    override fun previewLook(itemId: String, look: ClipLook) {
        if (closed) return
        requestedLiveLooks[itemId] = look
        val live = shownLooks[itemId]
        if (live == null || !live.covers(look)) return if (look.isNeutral) Unit else rebuildForLooks()
        live.look = look
        redrawWhenPaused()
    }

    // A look the shown composition can't draw (a pass or a filter it was built without) is drawn by a new one, built with the look in the project.
    private fun rebuildForLooks() {
        if (lookRebuildGate.request()) startRebuild()
    }

    private fun startRebuild() {
        seekRebuild?.cancel()
        updateCount++
        publish { it.copy(isCatchingUp = true) }
        lookRebuilds.value++
    }

    override fun endTrimFrames() {
        if (closed || trimClip.value == null) return
        // The project's composition is rebuilt at positionUs, the trim's commit included when it came first (the
        // editor commits, then ends the trim frames); otherwise the commit right after replaces that build.
        trimClip.value = null
    }

    override fun close() {
        if (closed) return
        closed = true
        scope.cancel()
        positionTicker.stop()
        headphonesUnplugged.unregister()
        mutablePlayer.value?.release()
        mutablePlayer.value = null
        preparedClips.release(this)
        showTiming.close()
    }

    // Runs on ioDispatcher.
    private fun prepare(project: Project, trimPreview: Boolean = false): PreparedPreview {
        // Silent items stay in, so raising one from 0% is heard while the slider moves.
        val planned = CompositionPlanner.plan(project, keepSilentItems = true, videoDecoderBudget = decoderBudget.videoDecoders)
        val plan = when (planned) {
            is PlanResult.Unplayable -> return PreparedPreview.Failed("the project can't be played: ${planned.problem}", cause = null)
            is PlanResult.Ready -> planned.plan
        }
        if (plan.skippedOverlayIds.isNotEmpty()) logger.debug(TAG, "Overlays left out of the preview: ${plan.skippedOverlayIds}")
        val resolved = sourceResolver.resolve(plan)
        // Each missing file, and each file whose length isn't known, plays as black and silence.
        val unplayable = resolved.missingItemIds.toSet() + plan.itemsWithoutLength()
        val overlayIds = plan.overlays.flatMap { it.segments }.filterIsInstance<OverlayClip>().map { it.itemId }.toSet()
        // Reversed clips play their prepared copy, or hold their first frame until it is ready (P4-10); smooth ones play theirs, or the file until then (L-59). A trim drag shows the whole source and has none.
        val prepared = if (trimPreview) PreparedPlan(plan, resolved.uriByMedia, emptyList()) else preparedClips.forPreview(this, plan, resolved.uriByMedia)
        val playablePlan = prepared.plan.withGapsFor(unplayable).withMovableClip(armedFramingId).let { shown -> onlyClipId?.let(shown::withOnlyClip) ?: shown }
        return try {
            val onsetLog = if (measureSoundOnsets) listOf(SoundOnsetLog(playablePlan.soundStartsUs.toLongArray(), logger)) else emptyList()
            val volumes = itemsWithSoundOf(playablePlan)
            // A 0% item is silenced by its live gain (no fixed step), so that gain starts at 0.
            val liveGains = volumes.mapValues { (_, volume) -> LiveGainProcessor().apply { if (volume == 0f) factor = 0f } }
            val sounds = playablePlan.audioLanes.flatMap { it.segments }.filterIsInstance<SoundClip>()
            val liveFades = sounds.associate { it.itemId to LiveFades(it.effects.fadeInUs, it.effects.fadeOutUs) }
            val liveBass = sounds.associate { it.itemId to LiveBass(it.effects.bassBoost, it.effects.distortion) }
            val liveKeys = playablePlan.chromaKeys.mapValues { (_, key) -> LiveChromaKey(key) }
            val liveMasks = playablePlan.masks.mapValues { (_, mask) -> LiveMask(mask) }
            val liveLooks = playablePlan.looks.mapValues { (_, look) -> LiveLook(look) }
            val liveFramings = playablePlan.mainVideo.filterIsInstance<VisualClip>().filter { it.isFramed }.associate { it.itemId to LiveFraming() }
            val liveEffects = if (playablePlan.hasEffects) LiveEffects(playablePlan.effects) else null
            val visibility = CaptionVisibility()
            var overlayVisibility: OverlayVisibility? = null
            val captions = playablePlan.captions.takeIf { it.isNotEmpty() }?.let {
                CaptionOverlay(it, captionRenderer, playablePlan.canvasWidthPx, playablePlan.canvasHeightPx, visibility)
            }
            val stickers = playablePlan.stickers.takeIf { it.isNotEmpty() }?.let {
                StickerOverlay(it, { sticker -> sticker.source.cachedCopyPath?.let { path -> File(context.filesDir, path) } }, playablePlan.canvasWidthPx, playablePlan.canvasHeightPx, visibility, waitsForPictures = playablePlan.compositesSequences, onReady = ::redrawAfterPictureOpened)
            }
            val composition = Media3CompositionBuilder(
                playablePlan,
                prepared.uriByMedia,
                ExportSettings.DEFAULT_FRAME_RATE,
                onsetLog,
                liveGains,
                liveFades,
                liveBass,
                liveKeys = liveKeys,
                liveMasks = liveMasks,
                liveLooks = liveLooks,
                liveFramings = liveFramings,
                lutTables = lutTables,
                cutOutMasks = cutOutSource,
                liveEffects = liveEffects,
                heldFrames = resolved.heldFrames,
                captionOverlay = captions,
                stickerOverlay = stickers,
                frameShortSidePx = if (playablePlan.background == PlanBackground.Blur) BLUR_PREVIEW_SHORT_SIDE_PX else null,
                backgroundFile = resolved.backgroundFile,
                onOverlayVisibility = { overlayVisibility = it },
                capsVideoFrameRate = !playablePlan.compositesSequences,
            ).build()
            PreparedPreview.Ready(
                composition,
                plan.durationUs,
                missingMedia = unplayable.isNotEmpty(),
                onlyOverlaysMissing = unplayable.isNotEmpty() && unplayable.all { it in overlayIds },
                LiveVolumes(liveGains, volumes, liveFades, liveBass),
                visibility,
                overlayVisibility,
                PixelSize(plan.canvasWidthPx, plan.canvasHeightPx),
                compositesOverlays = playablePlan.compositesSequences,
                skippedOverlayIds = plan.skippedOverlayIds,
                liveKeys = liveKeys,
                liveMasks = liveMasks,
                liveLooks = liveLooks,
                liveFramings = liveFramings,
                liveEffects = liveEffects,
                stickers = stickers,
                copies = prepared.states,
                copyFailures = prepared.failures,
            )
        } catch (e: RuntimeException) {
            // Media3's own argument checks.
            PreparedPreview.Failed("the composition couldn't be built", e)
        }
    }

    private fun show(prepared: PreparedPreview, update: Int) {
        if (closed) return
        when (prepared) {
            is PreparedPreview.Failed -> {
                lookRebuildGate.shown(stillUncovered = false)
                fail(prepared.reason, prepared.cause)
            }
            is PreparedPreview.Ready -> {
                showComposition(prepared, update)
                // Looks asked for while this one was built that it can't draw (a pass or filter it lacks) get exactly one more build.
                val uncovered = requestedLiveLooks.any { (id, look) -> !look.isNeutral && shownLooks[id]?.covers(look) != true }
                if (lookRebuildGate.shown(uncovered)) startRebuild()
            }
        }
    }

    private fun showComposition(prepared: PreparedPreview.Ready, update: Int) {
        lengthUs = prepared.lengthUs
        val startUs = mutablePosition.value.coerceIn(0, lengthUs)
        val player = playerFor(prepared.compositesOverlays)
        // A caption hidden while this composition was built (a gesture that began meanwhile) stays hidden on it.
        prepared.captions.hiddenItemId = requestedHiddenCaption
        prepared.stickers?.liveOpacity = requestedLiveOpacity
        shownCaptions = prepared.captions
        prepared.overlays?.hiddenItemId = requestedHiddenOverlay
        prepared.overlays?.liveOpacity = requestedLiveOpacity
        shownOverlays = prepared.overlays
        requestedLiveKey?.let { (itemId, key) -> prepared.liveKeys[itemId]?.key = key }
        shownKeys = prepared.liveKeys
        requestedLiveMask?.let { (itemId, mask) -> prepared.liveMasks[itemId]?.mask = mask }
        shownMasks = prepared.liveMasks
        requestedLiveFraming?.let { (itemId, framing) -> prepared.liveFramings[itemId]?.override = framing }
        shownFramings = prepared.liveFramings
        requestedLiveLooks.forEach { (itemId, look) -> prepared.liveLooks[itemId]?.takeIf { it.covers(look) }?.look = look }
        shownLooks = prepared.liveLooks
        // Effect items edited while this one was built.
        prepared.liveEffects?.spans = effectSpansOf(projects.value)
        shownEffects = prepared.liveEffects
        // Stickers edited while this one was built.
        prepared.stickers?.stickers = stickerClipsOf(projects.value)
        shownStickers = prepared.stickers
        try {
            // Rebuilds every decoder (Media3 1.11.1), so it costs a re-prepare; the position and play state carry on.
            player.setComposition(prepared.composition, playerStartMs(startUs))
            // Needed the first time and after an error; later compositions prepare by themselves.
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
        } catch (e: RuntimeException) {
            // A new compositing player that took nothing crashes on the next seek.
            if (playerComposites) {
                player.release()
                mutablePlayer.value = null
            }
            return fail("the player refused the composition", e)
        }
        if (playerShowsTrim) {
            playerShowsTrim = false
            player.setScrubbingModeEnabled(scrubbing)
            // A Play pressed during the drag starts now.
            player.playWhenReady = mutablePlayback.value.isPlaying
        }
        shownUpdate = update
        playerCanvasSize = prepared.canvasSize
        liveVolumes = prepared.liveVolumes
        mutablePosition.value = startUs
        shownCopies = prepared.copies
        // A copy that settled while this composition was being built is not in it: look once now, or it would never be asked for.
        if (prepared.copies.isNotEmpty()) scope.launch { onCopiesChanged() }
        publish {
            it.copy(
                missingMedia = prepared.missingMedia,
                onlyOverlaysMissing = prepared.onlyOverlaysMissing,
                skippedOverlayIds = prepared.skippedOverlayIds,
                copyPercents = prepared.copies.percents(),
                copyFailures = prepared.copyFailures,
            )
        }
        timeFirstFrame()
    }

    // A trim preview that can't be built leaves the last frame on screen: the drag and the project still work.
    private fun showTrimComposition(prepared: PreparedPreview) {
        if (closed) return
        val ready = when (prepared) {
            is PreparedPreview.Failed -> return logger.error(TAG, "Trim preview unavailable: ${prepared.reason}", prepared.cause)
            is PreparedPreview.Ready -> prepared
        }
        // A composited player takes one composition only (see playerFor).
        val player = if (playerComposites) playerFor(ready.compositesOverlays) else mutablePlayer.value ?: return
        try {
            player.setScrubbingModeEnabled(true)
            player.setComposition(ready.composition, trimSourceUs / MICROS_PER_MILLI)
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
        } catch (e: RuntimeException) {
            return logger.error(TAG, "Trim preview refused by the player", e)
        }
        playerShowsTrim = true
    }

    // P1-04 review R1: how long each edit takes to show. A player that never reports a frame is logged too, so a
    // missing line never hides a slow edit.
    private fun timeFirstFrame() {
        showTiming.compositionSet()
        firstFrameWatch?.cancel()
        firstFrameWatch = scope.launch {
            delay(FIRST_FRAME_TIMEOUT_MS)
            showTiming.firstFrameMissing()
            // Never leave the editor saying the preview is updating when the player simply didn't report.
            publish { it.copy(isCatchingUp = false) }
        }
    }

    // A player's video pipeline is fixed when it is built: several video sequences are composited by the frame processor, a single
    // one plays best with the default. So the first overlay added, or the last one removed, swaps the player; the surface shows
    // the new one's first frame in place of the old picture. A compositing player is also swapped for every new composition
    // (needed with Media3 1.11.1's graph, not tried without on 1.12).
    private fun playerFor(compositesOverlays: Boolean): CompositionPlayer {
        val current = mutablePlayer.value
        if (current != null && !compositesOverlays && !playerComposites) return current
        // A release that times out reports an error to the listeners, and it never reports that play stopped.
        current?.removeListener(playerListener)
        positionTicker.stop()
        headphonesUnplugged.unregister()
        current?.release()
        playerComposites = compositesOverlays
        return newPlayer(compositesOverlays).also { mutablePlayer.value = it }
    }

    private fun newPlayer(compositesOverlays: Boolean): CompositionPlayer {
        val builder = CompositionPlayer.Builder(context)
            // Pauses for calls and other apps' sound (handled by Media3), like every media player.
            .setAudioAttributes(MEDIA_AUDIO, /* handleAudioFocus= */ true)
        // Media3 1.11.1's multiple-input graph froze these previews (BUG-012); 1.12's frame processor plays them. Left alone it
        // takes its color space from the first frame (HDR, Ultra HDR), and our effects work on SDR values.
        if (compositesOverlays) {
            val frames = DefaultGlFrameProcessor.Factory.Builder(context).setWorkingColorSpace(DefaultGlFrameProcessor.BT709_SRGB)
            builder.setFrameProcessorFactory(frames.build())
        }
        val player = builder.build()
        player.addListener(playerListener)
        player.addAnalyticsListener(playSpan)
        player.playWhenReady = mutablePlayback.value.isPlaying
        player.setScrubbingModeEnabled(scrubbing)
        player.volume = playerVolume()
        return player
    }

    private fun fail(reason: String, cause: Throwable?) {
        logger.error(TAG, "Preview stopped: $reason", cause)
        mutablePlayer.value?.pause()
        publish { it.copy(status = PreviewStatus.FAILED, isPlaying = false, isCatchingUp = false) }
    }

    // The end isn't a loop: playback stops with the last frame on screen and the time showing the full length.
    private fun stopAtEnd() {
        mutablePlayer.value?.pause()
        publishPlayerPosition()
        publish { it.copy(isPlaying = false) }
    }

    private fun publishPlayerPosition() {
        // The trim composition's time is a time in the clip's source, not in the project.
        if (playerShowsTrim) return
        val player = mutablePlayer.value ?: return
        // At the end Media3 reports whole milliseconds, which can fall short of the project's length.
        val playerUs = if (player.playbackState == Player.STATE_ENDED) lengthUs else player.currentPosition * MICROS_PER_MILLI
        // A compositing player never reports that it ended (Media3 1.11.1, BUG-004), so the end is seen here, in the
        // player's whole milliseconds.
        if (playerComposites && player.playWhenReady && player.currentPosition >= lengthUs / MICROS_PER_MILLI) return stopAtEnd()
        mutablePosition.value = playerUs.coerceIn(0, lengthUs)
    }

    private fun onPlayingChanged(isPlaying: Boolean) {
        val player = mutablePlayer.value ?: return
        if (isPlaying) {
            positionTicker.start()
            headphonesUnplugged.register()
            playSpan.start(player.currentPosition)
        } else {
            positionTicker.stop()
            headphonesUnplugged.unregister()
            publishPlayerPosition()
            playSpan.stop(player.currentPosition)
        }
    }

    private fun publish(change: (PreviewPlayback) -> PreviewPlayback) = mutablePlayback.update(change)

    private sealed interface PreparedPreview {
        class Ready(
            val composition: Composition,
            val lengthUs: Long,
            val missingMedia: Boolean,
            /** Every missing file belongs to an overlay. */
            val onlyOverlaysMissing: Boolean,
            val liveVolumes: LiveVolumes,
            val captions: CaptionVisibility,
            /** The hide switch of the composition's overlay compositor; null when it draws no overlays. */
            val overlays: OverlayVisibility?,
            val canvasSize: PixelSize,
            /** True when the composition draws overlays, so its player needs the compositing video graph. */
            val compositesOverlays: Boolean,
            val skippedOverlayIds: List<String>,
            /** The green screen's live key of every keyed clip in this composition. */
            val liveKeys: Map<String, LiveChromaKey>,
            /** The mask's live value of every masked clip in this composition. */
            val liveMasks: Map<String, LiveMask>,
            val liveLooks: Map<String, LiveLook>,
            /** The live place of every main clip drawn framed in this composition (P4-16), the armed one included. */
            val liveFramings: Map<String, LiveFraming>,
            /** The effects pass's live items; null when the composition has none (see [effectsChangeComposition]). */
            val liveEffects: LiveEffects?,
            /** The sticker overlay, whose stickers are swapped in live; null when the composition has none. */
            val stickers: StickerOverlay?,
            /** Where each prepared copy stood when this composition was built (P4-10, L-59), so a later change of one asks for a new composition. */
            val copies: Map<CopyKey, CopyState?>,
            val copyFailures: List<CopyFailure>,
        ) : PreparedPreview

        class Failed(val reason: String, val cause: Throwable?) : PreparedPreview
    }

    /** The volume of every item [plan] plays sound from: sounds on the audio lanes and main and overlay clips with their own sound. */
    private fun itemsWithSoundOf(plan: CompositionPlan): Map<String, Float> {
        val sounds = plan.audioLanes.flatMap { it.segments }.filterIsInstance<SoundClip>().map { it.itemId to it.volume }
        val clips = plan.mainVideo.filterIsInstance<VisualClip>().filter { it.playsOwnAudio }.map { it.itemId to it.volume }
        val overlayClips = plan.overlays.flatMap { it.segments }.filterIsInstance<OverlayClip>().filter { it.playsOwnAudio }.map { it.itemId to it.volume }
        return (sounds + clips + overlayClips).toMap()
    }

    /** Each item's [LiveGainProcessor] in one composition, and the volume that composition applies to it. */
    private class LiveVolumes(val gains: Map<String, LiveGainProcessor>, val committed: Map<String, Float>, val fades: Map<String, LiveFades> = emptyMap(), val bass: Map<String, LiveBass> = emptyMap())

    private companion object {
        const val MICROS_PER_MILLI = 1_000L
        // One frame at the preview's 30 fps, rounded up.
        const val LAST_FRAME_US = 34_000L
        // Long enough for a timeline scroll to announce itself after its first seek.
        const val SEEK_SETTLE_MS = 100L
        const val FIRST_FRAME_TIMEOUT_MS = 5_000L

        /**
         * The preview draws at this shorter side while a blur background plays (spec P1-11 allows the blur at a reduced
         * size in the preview): the blur pass costs per drawn pixel, and the stage shows the frame smaller than this on a
         * phone anyway. Export draws at the chosen resolution.
         */
        const val BLUR_PREVIEW_SHORT_SIDE_PX = 720
        val MEDIA_AUDIO: AudioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
    }
}

private const val TAG = "MemixPreview"

/**
 * True when the two projects need the same composition: they differ at most in their effect and sticker items, and either both have an effect this engine draws
 * or neither does, and either both have a sticker or neither does. The effects pass and the sticker overlay read their items live, so such an edit is not a
 * rebuild; the first effect or sticker and the last one going are (they add and remove the pass).
 */
private fun sameComposition(before: Project, after: Project): Boolean =
    before.withoutLiveItems() == after.withoutLiveItems() &&
        effectSpansOf(before).isEmpty() == effectSpansOf(after).isEmpty() &&
        stickerClipsOf(before).isEmpty() == stickerClipsOf(after).isEmpty()

// The effects pass and the sticker overlay read their items live, so effect and sticker items are not part of what a composition is built from; neither are
// beat markers (P4-14), which no engine draws: tapping one in during playback must not rebuild the player.
private fun Project.withoutLiveItems(): Project {
    val timeline = video ?: return copy(beatMarkersUs = emptyList())
    return copy(video = timeline.copy(tracks = timeline.tracks.filter { it.kind != TrackKind.EFFECT && it.kind != TrackKind.STICKER }), beatMarkersUs = emptyList())
}

/**
 * This plan with main clip [itemId] built movable (P4-16): drawn with a framing pass so a finger can move it live, the same picture at its standard place.
 * Not over Blur, whose blurred copy would slide with the clip.
 */
private fun CompositionPlan.withMovableClip(itemId: String?): CompositionPlan {
    if (itemId == null || background == PlanBackground.Blur) return this
    return copy(mainVideo = mainVideo.map { if (it is VisualClip && it.itemId == itemId) it.copy(movable = true) else it })
}

/** How long a paused frame redrawn for a finger is given before the next one: about a frame at 60 Hz. */
private const val FRAMING_REDRAW_MS = 16L

private const val TRIM_TRACK_ID = "trim-preview"

/** A photo shows the same picture at every time; one second is enough to hold it. */
private const val PHOTO_TRIM_PREVIEW_US = 1_000_000L

/** One frame at the export frame rate: the last frame of a source starts this long before its end. */
private const val FRAME_US = 1_000_000L / ExportSettings.DEFAULT_FRAME_RATE

/**
 * [clip] over its whole source, from 0:00, silent: the composition a trim drag seeks in. A video of unknown length
 * can only get shorter, so its current end is the limit.
 */
private fun wholeSourceOf(clip: MediaClip): MediaClip {
    val lengthUs = when (clip.source.kind) {
        MediaKind.IMAGE -> PHOTO_TRIM_PREVIEW_US
        MediaKind.VIDEO, MediaKind.AUDIO -> clip.source.durationUs ?: clip.trimOutUs
    }
    // At 1x and forward: the trim drag seeks in source time.
    return clip.copy(startUs = 0, trimInUs = 0, trimOutUs = lengthUs, audioDetached = true, speed = 1f, speedCurve = null, reversed = false, animation = null)
}

private fun lastFrameUs(wholeSource: MediaClip): Long = (wholeSource.trimOutUs - FRAME_US).coerceAtLeast(0)

/** The project with only [wholeSource] on its main track: same canvas and frame, nothing else to decode. */
private fun trimProjectOf(project: Project, wholeSource: MediaClip): Project =
    project.copy(video = VideoTimeline(listOf(Track(TRIM_TRACK_ID, TrackKind.MAIN_VIDEO, listOf(wholeSource)))))

/** CompositionPlayer needs each file's length up front; P1-02 measures it at import and the editor fills older drafts. */
private fun CompositionPlan.itemsWithoutLength(): Set<String> =
    mediaItems.filter { (_, media) -> media.kind != MediaKind.IMAGE && media.durationUs == null }.map { it.first }.toSet()

/**
 * Logs one line per stretch of playback (tag MemixPreview): how much video played, how long it took, how many frames
 * the video decoder put on screen and how many it dropped. The P1-04 frame-rate check reads it on the phone.
 */
@OptIn(UnstableApi::class)
private class PlaySpanLog(private val logger: Logger) : AnalyticsListener {
    // Media3 updates these counters on its playback thread; the newest player's video decoder reports here.
    private var counters: DecoderCounters? = null
    private var startedAtMs = 0L
    private var startPositionMs = 0L
    private var renderedAtStart = 0
    private var droppedAtStart = 0

    override fun onVideoEnabled(eventTime: AnalyticsListener.EventTime, decoderCounters: DecoderCounters) {
        counters = decoderCounters
    }

    fun start(positionMs: Long) {
        startedAtMs = SystemClock.elapsedRealtime()
        startPositionMs = positionMs
        val current = counters?.apply { ensureUpdated() }
        renderedAtStart = current?.renderedOutputBufferCount ?: 0
        droppedAtStart = current?.droppedBufferCount ?: 0
    }

    fun stop(positionMs: Long) {
        val wallMs = SystemClock.elapsedRealtime() - startedAtMs
        val current = counters?.apply { ensureUpdated() } ?: return
        val shown = current.renderedOutputBufferCount - renderedAtStart
        val dropped = current.droppedBufferCount - droppedAtStart
        if (wallMs <= 0 || shown < 0) return
        // Tenths of a frame per second, so 29.97 doesn't print as 29.
        val tenthsPerSecond = shown * TENTHS_PER_SECOND_IN_MILLIS / wallMs
        val framesPerSecond = "${tenthsPerSecond / TENTHS}.${tenthsPerSecond % TENTHS}"
        logger.debug(
            TAG,
            "Played ${positionMs - startPositionMs} ms of video in $wallMs ms: $shown frames shown ($framesPerSecond fps), $dropped dropped",
        )
    }

    private companion object {
        const val TENTHS = 10L
        const val TENTHS_PER_SECOND_IN_MILLIS = 10_000L
    }
}
