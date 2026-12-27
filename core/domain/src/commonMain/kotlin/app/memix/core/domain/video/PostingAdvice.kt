package app.memix.core.domain.video

import app.memix.core.model.project.EffectItem
import app.memix.core.model.project.FrameFit
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.model.project.TrackKind
import app.memix.core.model.project.shownSize
import kotlin.math.max
import kotlin.math.min

/** What will make this export look worse once a social app has compressed it again (L-18), the most harmful first. */
enum class PostingAdvice {
    /** Grain and noise cost the most: the app's compression can't keep them. */
    GRAIN,

    /** A main clip is stretched well past its own size. */
    SMALL_CLIP,

    /** The app spreads the same data over twice the frames. */
    HIGH_FRAME_RATE,
}

/** The one thing worth saying before [choice] is exported, or null (measured in docs/ux/research/2026-12-27-upload-quality-and-color.md). */
fun postingAdvice(project: Project, choice: ExportChoice): PostingAdvice? {
    val tracks = project.video?.tracks.orEmpty()
    val clips = tracks.filter { it.kind == TrackKind.MAIN_VIDEO }.flatMap { it.items }.filterIsInstance<MediaClip>()
    return when {
        tracks.any { track -> track.items.any { it is EffectItem && it.effectId in GRAINY_EFFECTS && it.intensity >= GRAIN_THAT_SHOWS } } -> PostingAdvice.GRAIN
        clips.any { it.isStretched(PixelSize(project.canvas.widthPx, project.canvas.heightPx), choice.resolution) } -> PostingAdvice.SMALL_CLIP
        choice.frameRate > ExportSettings.DEFAULT_FRAME_RATE -> PostingAdvice.HIGH_FRAME_RATE
        else -> null
    }
}

private fun MediaClip.isStretched(canvas: PixelSize, resolution: ExportResolution): Boolean {
    val picture = shownSize ?: return false
    val toFrame = resolution.shortSidePx.toFloat() / min(canvas.widthPx, canvas.heightPx)
    val across = canvas.widthPx * toFrame / picture.widthPx
    val down = canvas.heightPx * toFrame / picture.heightPx
    return (if (fit == FrameFit.FILL) max(across, down) else min(across, down)) > STRETCH_THAT_SHOWS
}

private val GRAINY_EFFECTS = setOf("film_grain", "static", "vhs")
private const val GRAIN_THAT_SHOWS = 0.3f

/** A 720p clip on a 1080p canvas is 1.5 and passes; the 480p files chat apps send are 2.25. */
private const val STRETCH_THAT_SHOWS = 1.6f
