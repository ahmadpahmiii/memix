package app.memix.core.domain.project

import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.Project
import app.memix.core.model.project.TimelineItem
import app.memix.core.model.project.TrackKind

/**
 * The video from [fromUs] to [untilUs] alone, with everything on it: captions, stickers, sounds and effects are cut where the part begins and ends (L-65). An item with less than the shortest
 * length on one side of a cut can't be split there; it goes with the side that has most of it.
 */
fun Project.part(fromUs: Long, untilUs: Long, newId: () -> String): Project {
    var split = this
    for (atUs in listOf(untilUs, fromUs)) {
        for (item in split.tracks().flatMap { it.items }) split = split.splitItem(item.id, atUs, newId())
    }
    val tracks = split.tracks().map { track ->
        val inside = track.items.filter { it.startUs + it.durationUs / 2 in fromUs until untilUs }.map { it.withStart(maxOf(0L, it.startUs - fromUs)) }
        track.copy(items = if (track.kind == TrackKind.MAIN_VIDEO) repacked(inside.sortedBy(TimelineItem::startUs)).withoutLastTransition() else inside)
    }.filter { it.items.isNotEmpty() || it.kind == TrackKind.MAIN_VIDEO }
    return withTracks(tracks).copy(beatMarkersUs = beatMarkersUs.filter { it in fromUs..untilUs }.map { it - fromUs })
}

// It led into a clip that isn't there any more.
private fun List<TimelineItem>.withoutLastTransition(): List<TimelineItem> =
    mapIndexed { index, item -> if (index == lastIndex && item is MediaClip) item.copy(transitionOut = null) else item }
