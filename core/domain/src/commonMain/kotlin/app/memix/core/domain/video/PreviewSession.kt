package app.memix.core.domain.video

import app.memix.core.domain.voiceover.ClockSample
import app.memix.core.model.project.ChromaKey
import app.memix.core.model.project.ClipLook
import app.memix.core.model.project.ClipMask
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.model.project.Transform
import app.memix.core.model.project.VideoCutOut
import kotlinx.coroutines.flow.StateFlow

/**
 * A live preview of one video project, from [VideoEngine.createPreview]. It renders the project the way export
 * would (same composition plan), plays its sound through the phone's media audio, and shows its picture on the
 * surface the platform UI attaches to it.
 *
 * Main thread only: call every member from the main thread. Nothing here blocks; reading the media files and
 * building the composition run on a background thread, and the result arrives through [playback].
 *
 * Close it when the editor goes away: it holds video decoders, an audio track and GPU memory.
 */
interface PreviewSession : AutoCloseable {
    /** Where the preview stands. Changes a few times per second at most; safe to copy into UI state. */
    val playback: StateFlow<PreviewPlayback>

    /**
     * The time on screen in microseconds, from 0 to the project's length. While playing it changes with every
     * displayed frame, so read it where it's drawn (layout or draw), never into a screen-wide UI state.
     */
    val positionUs: StateFlow<Long>

    /** Plays from [positionUs]. Before the first frame is ready, playback starts as soon as it is. */
    fun play()

    /** Stops on the current frame. */
    fun pause()

    /** Shows the frame at [positionUs], clamped to the project. Keeps playing if it was playing. Silent. */
    fun seekTo(positionUs: Long)

    /**
     * True while the user drags or flings the timeline (P1-05): many quick [seekTo] calls follow, and the preview may
     * show the nearest frame it can decode fast. False at rest, which shows the exact frame of the last seek. Pause
     * before turning it on: playback stays suppressed while it's on.
     */
    fun setScrubbing(scrubbing: Boolean)

    /**
     * Renders [project] from now on, keeping the position (clamped to the new length) and play or pause. Call it
     * after every committed edit, undo or redo. Several quick calls only render the last project. Until the new
     * project's first frame shows, the last frame stays on screen and [PreviewPlayback.isCatchingUp] is true.
     */
    fun update(project: Project)

    /**
     * While a trim handle of a video or photo clip is dragged (P1-06): shows [clip]'s source at [sourceTimeUs]
     * (µs in the source file, not the project) instead of the project, framed and fitted as the project shows it,
     * silent. Many quick calls follow: the first one takes about as long as an edit, later ones are fast seeks.
     * [positionUs] and play or pause don't change. Call [endTrimFrames] when the finger lifts.
     */
    fun showTrimFrame(clip: MediaClip, sourceTimeUs: Long)

    /**
     * Shows the project at [positionUs] again after [showTrimFrame]; does nothing otherwise. The trim's [update] may
     * come just before it (P1-06 P8): both land in one build.
     */
    fun endTrimFrames()

    /**
     * While caption [itemId] is typed or moved on the preview (P1-10), the preview leaves it out and the editor's
     * stand-in draws it instead, so it never shows twice. Takes effect on the paused frame without rebuilding. null
     * shows every caption again; the [update] that commits the edit usually comes first.
     */
    fun hideCaption(itemId: String?)

    /**
     * While a finger moves overlay [itemId] (P4-01b): the preview draws it invisible, because the editor's stand-in follows
     * the finger instead, so it never shows twice. Takes effect on the paused frame without rebuilding. null draws every
     * overlay again; the [update] that commits the gesture usually comes first and ends the hiding by itself.
     */
    fun hideOverlay(itemId: String?)

    /**
     * While the Opacity slider moves (P4-01b): draws overlay [itemId] at [opacity] (0.1 to 1) at once, paused or playing; null
     * ends it. The [update] that commits the change ends it by itself, since the new composition draws that opacity.
     */
    fun previewOpacity(itemId: String, opacity: Float?)

    /**
     * While the Green screen sliders or swatches move (P4-04): draws clip [itemId] with [key] at once, paused or playing, with no
     * rebuild. Ignored for a clip the composition doesn't key. The [update] that commits the change draws the same key by itself.
     */
    fun previewChromaKey(itemId: String, key: ChromaKey)

    /**
     * While a mask moves on the stage or a Mask slider drags (P4-03b): draws clip [itemId] with [mask] at once, paused or playing, with no
     * rebuild. Ignored for a clip the composition doesn't mask (picking the first shape rebuilds it). The [update] that commits the change
     * draws the same mask by itself.
     */
    fun previewMask(itemId: String, mask: ClipMask)

    /**
     * While a finger moves, sizes or turns main clip [itemId] on the stage, or a Position arrow is held (P4-16): draws it at [framing] at once, paused or playing,
     * with no rebuild; null ends it. Works for a clip the composition was built movable ([armClipFraming], or a clip already off its standard place); for
     * another it is ignored and the [update] that commits the change draws the new place. The [update] that commits draws the same place by itself.
     */
    fun previewClipFraming(itemId: String, framing: Transform?)

    /**
     * Main clip [itemId] is selected and may be moved on the stage next (P4-16): the preview builds it movable, once, when the shown composition isn't, so the
     * first drag is drawn live. Null when no main clip is selected; that builds nothing. Ignored over a Blur background, whose blurred copy can't move live.
     */
    fun armClipFraming(itemId: String?)

    /**
     * The Remove background panel's Checkerboard view (P4-13): the preview shows only video clip [itemId], at its own time, over a checkerboard, so the cut can be
     * judged; every other layer, caption and sound is left out. Null shows the whole composition again. A view aid: never exported, never in the project. It builds a
     * new composition when it changes (the editor keeps the playhead).
     */
    fun showOnlyClip(itemId: String?)

    /** Draws the frame at the playhead again, paused or playing: for pictures the engine reads from outside the project, such as a removed background's cut that has grown (P4-13). */
    fun redrawFrame()

    /**
     * Shows clip [itemId]'s removed background with [settings] while an Edge softness, Edge size or Steady edges slider moves, without rebuilding the composition (P4-13b);
     * null puts the project's own settings back. The project changes on release, so the preview of the drag and of the result is the same effect. Brush strokes are
     * not live: a stroke lands with the project.
     */
    fun previewCutOut(itemId: String, settings: VideoCutOut?)

    /**
     * While an Intensity or Adjust slider drags (P4-07): draws clip [itemId] with [look] at once, paused or playing. The first drag on a clip
     * the composition draws without a look (or without that filter) builds a new composition once, with the look in it; later moves are live.
     * The [update] that commits the change draws the same look by itself.
     */
    fun previewLook(itemId: String, look: ClipLook)

    /**
     * While an effect's Intensity slider drags (P4-06): draws effect item [itemId] at [intensity] (0 to 1) at once, paused or playing, with no rebuild.
     * Ignored when the composition has no effects pass (the effect is added by an [update], which rebuilds). The [update] that commits the change
     * draws the same intensity by itself.
     */
    fun previewEffectIntensity(itemId: String, intensity: Float)

    /**
     * While the Volume panel's slider moves (P1-08, P1-09): plays sound or clip [itemId] at [volume] (1 = its own
     * level) right away, without rebuilding, so the change is heard live, also when raising it from 0%. Nothing plays
     * for a clip whose sound is muted with every clip's, or detached. The next [update] replaces it with the
     * project's volume.
     */
    fun previewVolume(itemId: String, volume: Float)

    /**
     * While an Audio effects fade slider moves (P3-09): sets the two fades of sound [itemId] (µs of timeline time) on the playing
     * sound right away, without rebuilding. Pitch and speed can't be changed this way: they are heard after the release, when the
     * composition is rebuilt. The next [update] replaces it with the project's fades.
     */
    fun previewFades(itemId: String, fadeInUs: Long, fadeOutUs: Long)

    /**
     * While an Audio effects Bass boost or Distortion slider moves (P3-09b): sets both ([bassBoost] and [distortion], 0 to 1) of sound
     * [itemId] on the playing sound right away, without rebuilding. The echo, the echo length and the voice change the sound's length or
     * the chain's shape, so they are heard after the release, when the composition is rebuilt. The next [update] replaces it with the project's values.
     */
    fun previewBass(itemId: String, bassBoost: Float, distortion: Float)

    /**
     * While a voiceover records without headphones (P3-08): plays the picture but none of the project's sound, so the
     * speaker's sound doesn't go into the take. Engine only: the project, its volumes and its mutes are not touched, and
     * [update] and seeks keep it. false plays the sound again.
     */
    fun setSilent(silent: Boolean)

    /**
     * The position the player is at, with the monotonic clock's reading at that instant, for placing a voiceover take
     * (P3-08, [app.memix.core.domain.voiceover.placeTake]). Meaningful only while [PreviewPlayback.isPlaying]; null before the
     * first composition is on the player.
     */
    fun sampleClock(): ClockSample?

    /** Stops playback and frees the decoders and the surface. Further calls do nothing. */
    override fun close()
}

/** What a [PreviewSession] reports. */
data class PreviewPlayback(
    val status: PreviewStatus,
    /**
     * True from [PreviewSession.play] until [PreviewSession.pause], the end of the project, or an interruption
     * (a call or another app taking the sound, headphones unplugged). It follows the request at once, so a play
     * button can switch before the first frame plays.
     */
    val isPlaying: Boolean,
    /** True once a picture has been shown; until then the editor shows its empty frame. */
    val firstFrameShown: Boolean,
    /** True when at least one clip's media file is missing or unreadable; such clips play as black and silence. */
    val missingMedia: Boolean,
    /**
     * Overlay clips (P4-01) the preview leaves out because the phone can't decode that many videos at once; the export leaves out
     * the same ones. Empty when all draw. The editor can say so (copy and policy: P4-01b).
     */
    val skippedOverlayIds: List<String> = emptyList(),
    /** [missingMedia] and every file that is missing belongs to an overlay, not to a main clip (P4-01b: the editor words it differently). */
    val onlyOverlaysMissing: Boolean = false,
    /**
     * True from an [PreviewSession.update] that changed the project until the changed project's first frame shows
     * (or the preview fails). Meanwhile the picture is the last frame before the edit (P1-06 → Preview catching up).
     */
    val isCatchingUp: Boolean = false,
    /**
     * The canvas size of the picture on screen (P1-11): after a ratio change it stays the old size until the first frame
     * at the new size shows, so the editor can cover a picture of the wrong shape. Null until the first frame.
     */
    val shownCanvasSize: PixelSize? = null,
    /**
     * How far the slowest prepared copy of each kind is, 0 to 100; a kind of which none is being made isn't in it. The editor says so ("Reversing 40%") once it has taken a second
     * ([FreezeReverseCatalog.STATUS_AFTER_MS]).
     */
    val copyPercents: Map<CopyKind, Int> = emptyMap(),
    /** The clips whose copy could not be made; the editor switches what it was for off for each and says so once. Empty when none failed. */
    val copyFailures: List<CopyFailure> = emptyList(),
) {
    companion object {
        val Preparing = PreviewPlayback(PreviewStatus.PREPARING, isPlaying = false, firstFrameShown = false, missingMedia = false)
    }
}

/** What the engine prepares for a clip before it can play as asked. */
enum class CopyKind {
    /** The clip backward (P4-10); until it is ready the clip holds its first frame, silent. */
    REVERSE,

    /** Pictures drawn between the file's own for smooth slow motion (L-59); meanwhile the clip plays as filmed. */
    SMOOTH,

    /** Where the voice is in the clip's sound (L-61); meanwhile all of its sound plays. */
    VOICE,
}

/** A clip the engine could not prepare something for; [noSpace] when the phone is full, [tooLong] when it is over the limit. */
data class CopyFailure(val itemId: String, val kind: CopyKind, val noSpace: Boolean, val tooLong: Boolean = false)

enum class PreviewStatus {
    /** Reading the media files and building the composition; the first frame isn't ready yet. */
    PREPARING,

    /** Playing or ready to play. */
    READY,

    /**
     * The project can't be rendered or played (a damaged project, a decoder failure). Edits still work; a new
     * session from [VideoEngine.createPreview] tries again.
     */
    FAILED,
}
