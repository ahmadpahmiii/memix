package app.memix.core.domain.spot

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** One picture of a clip as [followSubject] sees it: small and gray, with the heads in it, biggest first. */
class Sight(val picture: GrayPicture, val heads: List<PictureBox>)

/** Where the middle of what is followed was in the clip's picture (shares of it) at project time [timeUs]. */
data class SubjectAt(val timeUs: Long, val x: Float, val y: Float)

/** A stretch of a clip without a cut, from [fromUs] to the next one's, with the places its subject was seen at, in time order; never empty. */
data class Shot(val fromUs: Long, val places: List<SubjectAt>)

/**
 * Follows what is in [box] at [atUs] through [range], for a frame that must keep it in sight (L-51). A shot starts where the picture changes at once, found to a sixtieth of a second, so the
 * frame can jump there with it. A new shot is about its biggest head, and so is one that lost the head it followed for over half a second; without any, a new shot stays in the middle and a lost
 * thing where it was last seen. Null when there is nothing to hold on to at the start.
 *
 * [look] reads the picture at a time (null when it can't), with the heads when asked. [onProgress] gets how far it is, 0 to 1, and answers whether to go on.
 */
suspend fun followSubject(box: PictureBox, atUs: Long, range: LongRange, look: suspend (timeUs: Long, withHeads: Boolean) -> Sight?, onProgress: (Float) -> Boolean): List<Shot>? {
    val first = look(atUs, true) ?: return null
    if (!SpotTracker(first.picture, box, first.heads).canFollow) return null
    val stepUs = max(STEP_US, (range.last - range.first) / MOST_SIGHTS)
    val after = (atUs + stepUs..range.last step stepUs).toList()
    val before = (atUs - stepUs downTo range.first step stepUs).toList()
    var looked = 0
    suspend fun run(times: List<Long>) = SubjectRun(first, box, atUs, look).also { run ->
        for (timeUs in times) {
            run.goTo(timeUs)
            if (!onProgress(++looked / (after.size + before.size).toFloat())) break
        }
    }
    val later = run(after)
    val earlier = run(before)
    // The run backwards met its shots, and the places in them, last to first. Both runs begin in the same shot.
    val opening = earlier.shots.indices.reversed().map { Shot(earlier.cuts.getOrElse(it) { range.first }, earlier.shots[it].asReversed()) }
    val shared = opening.last().let { it.copy(places = it.places.dropLast(1) + later.shots.first()) }
    return opening.dropLast(1) + shared + later.cuts.mapIndexed { index, cutUs -> Shot(cutUs, later.shots[index + 1]) }
}

// One run through the pictures, away from the start in one direction. [cuts] are the first moments of the later one of two neighboring [shots].
private class SubjectRun(first: Sight, box: PictureBox, private var lastUs: Long, private val look: suspend (Long, Boolean) -> Sight?) {
    val shots = mutableListOf(mutableListOf(SubjectAt(lastUs, box.centerX, box.centerY)))
    val cuts = mutableListOf<Long>()
    private var last = first
    private var tracker: SpotTracker? = SpotTracker(first.picture, box, first.heads)
    private var missed = 0

    suspend fun goTo(timeUs: Long) {
        val sight = look(timeUs, true) ?: return
        if (!sight.picture.isSameShot(last.picture)) lookForCut(timeUs, sight)
        val found = tracker?.next(sight.picture, sight.heads)
        if (found == null) missed++ else missed = 0
        val place = found ?: if (tracker == null || (tracker?.isOnHead == true && missed > LOST_AFTER)) takeHead(sight) else null
        if (place != null) shots.last() += SubjectAt(timeUs, place.centerX, place.centerY)
        last = sight
        lastUs = timeUs
    }

    // Closes in on the moment between the last picture and [sight] where it changed most. Two neighboring frames that are still unlike are a cut; a head that swings past the camera is not.
    private suspend fun lookForCut(timeUs: Long, sight: Sight) {
        var oldUs = lastUs
        var newUs = timeUs
        var old = last
        var new = sight
        while (abs(newUs - oldUs) > FRAME_US) {
            val middleUs = (oldUs + newUs) / 2
            val between = look(middleUs, false) ?: break
            if (between.picture.likeness(new.picture) > between.picture.likeness(old.picture)) {
                newUs = middleUs
                new = between
            } else {
                oldUs = middleUs
                old = between
            }
        }
        if (new.picture.isSameShot(old.picture)) return
        // The later shot's first frame is after the earlier one of the two, so that is where the frame may already change.
        cuts += min(oldUs, newUs) + 1
        tracker = null
        // The new shot has a place from its first moment, so nothing glides in from the shot before it.
        val head = look(newUs, true)?.let { takeHead(it) }
        shots += mutableListOf(SubjectAt(newUs, head?.centerX ?: MIDDLE, head?.centerY ?: MIDDLE))
    }

    private fun takeHead(sight: Sight): PictureBox? {
        val head = sight.heads.firstOrNull() ?: return null
        tracker = SpotTracker(sight.picture, head, sight.heads)
        missed = 0
        return head
    }
}

/** Whether [other], a moment away, may be the same shot: a moving camera keeps most of the big light and dark parts, a cut doesn't. */
internal fun GrayPicture.isSameShot(other: GrayPicture): Boolean = likeness(other) > SAME_SHOT

// How alike the big light and dark parts are, -1 to 1: a correlation of coarse averages, so a change of light alone counts for nothing. Two plain pictures are alike.
internal fun GrayPicture.likeness(other: GrayPicture): Float {
    val a = averages(COLUMNS, ROWS)
    val b = other.averages(COLUMNS, ROWS)
    var product = 0f
    var ownSize = PLAIN
    var otherSize = PLAIN
    for (index in a.indices) {
        product += a[index] * b[index]
        ownSize += a[index] * a[index]
        otherSize += b[index] * b[index]
    }
    return (product + PLAIN) / sqrt(ownSize * otherSize)
}

private const val STEP_US = 200_000L

/** Two minutes at five pictures a second; a longer clip is looked at in wider steps. */
private const val MOST_SIGHTS = 600
private const val FRAME_US = 17_000L

/** More pictures in a row than this without the head: somebody else may be who it is about now. */
private const val LOST_AFTER = 3
private const val MIDDLE = 0.5f
private const val COLUMNS = 16
private const val ROWS = 9
private const val SAME_SHOT = 0.6f

/** The size (squared) under which a picture's light and dark counts as nothing: three levels a cell. */
private const val PLAIN = COLUMNS * ROWS * 9f
