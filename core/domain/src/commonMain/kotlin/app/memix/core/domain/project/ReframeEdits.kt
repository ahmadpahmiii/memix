package app.memix.core.domain.project

import app.memix.core.domain.spot.Shot
import app.memix.core.model.project.ClipFrameCatalog
import app.memix.core.model.project.Easing
import app.memix.core.model.project.EffectSpot
import app.memix.core.model.project.FrameFit
import app.memix.core.model.project.ItemLook
import app.memix.core.model.project.Keyframe
import app.memix.core.model.project.KeyframeCatalog
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.model.project.hasShapeOf
import app.memix.core.model.project.shownSize
import kotlin.math.abs
import kotlin.math.exp

/*
 * Auto reframe (L-51, spec docs/ux/specs/L-51-auto-reframe.md): a main clip of another shape than the canvas fills it, and its keyframes move it so that what was followed stays in sight.
 */

/** Whether main clip [itemId] has another shape than the canvas, so a filled one hides a part of it. */
fun Project.canReframe(itemId: String): Boolean = mainClip(itemId)?.let { it.shownSize != null && !it.hasShapeOf(PixelSize(canvas.widthPx, canvas.heightPx)) } == true

/** This project with the whole picture of main clip [itemId] on the canvas, still: how it is shown while a person is picked in it. */
fun Project.showingWhole(itemId: String): Project = withClip(itemId) { it.copy(fit = FrameFit.FIT, transform = ClipFrameCatalog.STANDARD, keyframes = emptyList(), animation = null) }

/**
 * Main clip [itemId] filling the canvas and moving with [shots]. The frame stands still while its subject stays near the middle, moves softly when it doesn't, jumps where a shot starts, and
 * never shows an edge. It is one place without keyframes when that is enough. The clip's volume keyframes keep what they do. Unchanged when there is nothing to do.
 */
fun Project.reframe(itemId: String, shots: List<Shot>): Project = withClip(itemId) { clip ->
    val picture = clip.shownSize?.takeIf { it.widthPx > 0 && it.heightPx > 0 } ?: return this
    if (shots.isEmpty() || !canReframe(itemId)) return this
    val scale = mainPictureScale(picture, PixelSize(canvas.widthPx, canvas.heightPx), FrameFit.FILL)
    val across = Axis(picture.widthPx * scale / canvas.widthPx)
    val down = Axis(picture.heightPx * scale / canvas.heightPx)
    // shortcut: a clip with more shots than keyframes stays at the last ones' place from there on; split such a clip at its cuts if people reframe whole films.
    val moves = shots.take(KeyframeCatalog.MAX_PER_ITEM).map { shot ->
        val times = shot.places.map { it.timeUs }
        val places = shot.places.map { at -> PicturePoint(at.x, at.y).let { SteadyPlace.of(this, clip, at.timeUs)?.toDrawn(it) ?: it } }
        val x = across.follow(times, places.map { it.u })
        val y = down.follow(times, places.map { it.v })
        times.indices.map { SpotAt(times[it], EffectSpot(x[it], y[it])) }.let { listOf(it.first().copy(timeUs = shot.fromUs)) + it.dropWhile { at -> at.timeUs - shot.fromUs < KeyframeCatalog.MIN_SPACING_US } }
    }
    val sounds = clip.keyframes.map { it.timeUs }.takeIf { clip.keyframes.distinctBy { it.look.volume }.size > 1 }.orEmpty()
    val stops = thinnedShots(moves, most = (KeyframeCatalog.MAX_PER_ITEM - if (sounds.isEmpty()) 0 else sounds.size + shots.size).coerceAtLeast(moves.size))
    val only = stops.singleOrNull()?.singleOrNull()?.spot
    if (only != null && sounds.isEmpty() && only.centerX in STILL_RANGE && only.centerY in STILL_RANGE) {
        val place = ClipFrameCatalog.STANDARD.copy(centerX = only.centerX, centerY = only.centerY)
        return@withClip clip.copy(fit = FrameFit.FILL, transform = place, keyframes = emptyList(), volume = clip.lookAt(clip.startUs).volume)
    }
    val moving = stops.flatMap { shot -> shot.mapIndexed { index, at -> Keyframe(at.timeUs - clip.startUs, ItemLook(at.spot.centerX, at.spot.centerY), if (index == shot.lastIndex) Easing.HOLD else Easing.LINEAR) } }
    val keyframes = if (sounds.isEmpty()) moving else moving.withStopsAt(sounds, shots.drop(1).map { it.fromUs - clip.startUs })
    clip.copy(fit = FrameFit.FILL, transform = ClipFrameCatalog.STANDARD, keyframes = keyframes.map { it.copy(look = it.look.copy(volume = clip.lookAt(clip.startUs + it.timeUs).volume)) })
}

// The same moves with keyframes at [timesUs] too, where the volume turns. A keyframe holds its volume with its place, so here a shot's place is held for its last moment only, before its cut.
private fun List<Keyframe>.withStopsAt(timesUs: List<Long>, cutsUs: List<Long>): List<Keyframe> {
    val moves = map { it.timeUs }
    val lastMoments = cutsUs.map { it - KeyframeCatalog.MIN_SPACING_US }
    val times = (moves + (lastMoments + timesUs).filter { time -> moves.none { abs(it - time) < KeyframeCatalog.MIN_SPACING_US } }).distinct().sorted()
    return times.mapIndexed { index, time -> Keyframe(time, interpolatedLook(this, time) ?: ItemLook(), if (times.getOrNull(index + 1) in cutsUs) Easing.HOLD else Easing.LINEAR) }
}

private inline fun Project.withClip(itemId: String, change: (MediaClip) -> MediaClip): Project {
    val clip = mainClip(itemId) ?: return this
    val track = mainTrack() ?: return this
    val changed = change(clip)
    return if (changed == clip) this else replaceTrack(track.copy(items = track.items.map { if (it.id == itemId) changed else it }))
}

// One direction of the canvas: how the clip's middle has to move along it, in canvas sizes, when its drawn picture is [length] canvases long.
private class Axis(private val length: Float) {
    private val room = ((length - 1f) / 2).coerceAtLeast(0f)

    fun follow(timesUs: List<Long>, subject: List<Float>): List<Float> {
        if (room == 0f) return subject.map { MIDDLE }
        val wanted = subject.map { (MIDDLE - (it - MIDDLE) * length).coerceIn(MIDDLE - room, MIDDLE + room) }
        // The leash is walked from both ends: one way the frame runs behind, the other way ahead, and halfway it is with its subject.
        val there = leashed(wanted)
        val back = leashed(wanted.asReversed()).asReversed()
        val both = there.indices.map { (there[it] + back[it]) / 2 }
        return both.indices.map { at ->
            var sum = 0f
            var weights = 0f
            for (near in both.indices) {
                val seconds = (timesUs[near] - timesUs[at]) / US_PER_SECOND
                if (abs(seconds) > 3 * SOFTNESS_SECONDS) continue
                val weight = exp(-seconds * seconds / (2 * SOFTNESS_SECONDS * SOFTNESS_SECONDS))
                sum += both[near] * weight
                weights += weight
            }
            sum / weights
        }
    }

    // The frame stays put until its subject is [LEASH] away from the middle, then goes along at that distance.
    private fun leashed(wanted: List<Float>): List<Float> {
        var at = wanted.first()
        return wanted.map { place ->
            at = at.coerceIn(place - LEASH, place + LEASH)
            at
        }
    }
}

// Each shot with the fewest places whose straight lines stay close to its path, a still one with a single one; all together at most [most].
private fun thinnedShots(shots: List<List<SpotAt>>, most: Int): List<List<SpotAt>> {
    var tolerance = FIRST_TOLERANCE
    while (true) {
        val thin = shots.map { shot ->
            val kept = bendsOf(shot, tolerance)
            if (kept.all { abs(it.spot.centerX - kept.first().spot.centerX) <= tolerance && abs(it.spot.centerY - kept.first().spot.centerY) <= tolerance }) kept.take(1) else kept
        }
        if (thin.sumOf { it.size } <= most) return thin
        tolerance *= TOLERANCE_GROWTH
    }
}

private const val MIDDLE = 0.5f
private const val US_PER_SECOND = 1_000_000f

/** A subject may be this share of the canvas off the middle before the frame moves. */
private const val LEASH = 0.1f

/** How softly a move starts and stops. */
private const val SOFTNESS_SECONDS = 0.35f

/** What a clip without keyframes can hold ([setClipTransform]). */
private val STILL_RANGE = 0f..1f
private const val FIRST_TOLERANCE = 0.004f
private const val TOLERANCE_GROWTH = 1.5f
