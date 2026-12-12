package app.memix.core.domain.project

import app.memix.core.model.project.MemeShortcutCatalog
import app.memix.core.model.project.Project
import kotlin.math.abs

/*
 * Beat marker edits (spec docs/ux/specs/P4-14-meme-shortcuts.md → Beat markers). Markers are project-wide times, sorted, fixed: no other edit moves them.
 * Like every edit, each returns a new Project, or this one unchanged when it can't apply.
 */

/** Why a marker could not be added. */
enum class BeatMarkerRefusal { TOO_CLOSE, FULL, NOT_VIDEO }

/** True when [timeUs] is within the minimum gap of a marker already there (a double tap). */
fun Project.isNearBeatMarker(timeUs: Long): Boolean = beatMarkersUs.any { abs(it - timeUs) < MemeShortcutCatalog.BEAT_MARKER_MIN_GAP_US }

/** Why [timeUs] can't become a marker now, or null when it can. */
fun Project.beatMarkerRefusal(timeUs: Long): BeatMarkerRefusal? = when {
    video == null -> BeatMarkerRefusal.NOT_VIDEO
    beatMarkersUs.size >= MemeShortcutCatalog.BEAT_MARKERS_MAX -> BeatMarkerRefusal.FULL
    isNearBeatMarker(timeUs) -> BeatMarkerRefusal.TOO_CLOSE
    else -> null
}

/** The time a tap at [playheadUs] marks: the playhead less the tap offset, never before 0:00. */
fun beatMarkerTimeOf(playheadUs: Long): Long = (playheadUs - MemeShortcutCatalog.BEAT_TAP_OFFSET_US).coerceAtLeast(0)

/** Adds a marker at [timeUs] (already offset by the caller); nothing changes when [beatMarkerRefusal] says no. */
fun Project.addBeatMarker(timeUs: Long): Project {
    if (beatMarkerRefusal(timeUs) != null) return this
    return copy(beatMarkersUs = (beatMarkersUs + timeUs).sorted())
}

/** Removes the marker at exactly [timeUs]. */
fun Project.removeBeatMarker(timeUs: Long): Project =
    if (timeUs in beatMarkersUs) copy(beatMarkersUs = beatMarkersUs - timeUs) else this

/** Removes every marker. */
fun Project.clearBeatMarkers(): Project = if (beatMarkersUs.isEmpty()) this else copy(beatMarkersUs = emptyList())

/** The nearest marker strictly before [timeUs] (more than half a frame away), or null. */
fun Project.beatMarkerBefore(timeUs: Long): Long? = beatMarkersUs.lastOrNull { it < timeUs - BEAT_JUMP_TOLERANCE_US }

/** The nearest marker strictly after [timeUs] (more than half a frame away), or null. */
fun Project.beatMarkerAfter(timeUs: Long): Long? = beatMarkersUs.firstOrNull { it > timeUs + BEAT_JUMP_TOLERANCE_US }

/** The marker within half a frame of [timeUs], or null: the one Remove acts on when none is selected. */
fun Project.beatMarkerAt(timeUs: Long): Long? = beatMarkersUs.firstOrNull { abs(it - timeUs) <= BEAT_JUMP_TOLERANCE_US }

// Half a frame at 30 fps: a playhead parked on a marker (by Previous or Next, which land exactly) still counts as on it after a rounding.
private const val BEAT_JUMP_TOLERANCE_US = 16_667L
