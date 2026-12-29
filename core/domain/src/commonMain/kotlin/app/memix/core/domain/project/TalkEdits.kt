package app.memix.core.domain.project

import app.memix.core.domain.video.AudioPeaks
import app.memix.core.model.project.AudioClip
import app.memix.core.model.project.EffectSpot
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.MouthCatalog
import app.memix.core.model.project.MouthTrack
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.model.project.SpeedSound
import app.memix.core.model.project.StickerItem
import app.memix.core.model.project.TimelineItem
import app.memix.core.model.project.TrackKind
import app.memix.core.model.project.Transform
import app.memix.core.model.project.stickerSizeAtScaleOne
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * Make it talk (L-38, spec docs/ux/specs/L-38-make-it-talk.md): a mouth sticker that opens with the loudness of a sound. The sound is measured once ([mouthOpening]) and its shape
 * is saved in the sticker, so a sound that is moved or changed later doesn't take the mouth along; choosing it again does.
 */

/** The sounds a mouth can say, best first: a voice, then a meme sound, then a video's own sound under the playhead [atUs]; then the others in time order. */
fun Project.sayableSounds(atUs: Long): List<String> {
    val clips = tracks().flatMap { track -> track.items.filterIsInstance<AudioClip>().map { track.kind to it } }.sortedBy { (_, clip) -> clip.startUs }
    val voices = clips.filter { (kind, _) -> kind == TrackKind.AUDIO } + clips.filter { (kind, _) -> kind != TrackKind.AUDIO }
    val videos = tracks().filter { it.kind == TrackKind.MAIN_VIDEO || it.kind == TrackKind.OVERLAY }.flatMap { it.items }.filterIsInstance<MediaClip>()
        .filter { originalSoundOf(it.id) == OriginalSound.PLAYS && it.soundMode != SpeedSound.MUTE }.sortedBy { it.startUs }
    val (here, elsewhere) = (voices.map { it.second } + videos).partition { it.isAt(atUs) }
    return (here + elsewhere).map { it.id }
}

/** Whether item [itemId] is there at [atUs]. */
fun Project.isShownAt(itemId: String, atUs: Long): Boolean = findItem(itemId)?.item?.isAt(atUs) == true

private fun TimelineItem.isAt(atUs: Long): Boolean = atUs >= startUs && atUs < startUs + durationUs

/** What item [soundItemId] sounds like to the Talk tool: `voice` (a recording, detached audio, a song), `sound` (a meme sound) or `video` (a clip's own sound). */
fun Project.kindOfSound(soundItemId: String): String = when (findItem(soundItemId)?.track?.kind) {
    TrackKind.AUDIO -> "voice"
    TrackKind.MEME_SOUND -> "sound"
    else -> "video"
}

/** The file sound [soundItemId] plays: a sound's, or a video's. */
fun Project.soundFileOf(soundItemId: String): MediaRef? = when (val item = findItem(soundItemId)?.item) {
    is AudioClip -> item.source
    is MediaClip -> item.source
    else -> null
}

/** Which moment of its file this item plays at an offset from its start; null when it plays no sound. */
internal fun TimelineItem.soundTimes(): ((Long) -> Long)? = when (this) {
    is AudioClip -> { offsetUs -> trimInUs + effects.sourceSpanOf(offsetUs) }
    is MediaClip -> ::sourceTimeAt
    else -> null
}

/** How far a mouth is open while sound [soundItemId] plays, from its file's [peaks]; null for silence. See [MouthTrack.opening]. */
fun Project.mouthOpening(soundItemId: String, peaks: AudioPeaks): String? {
    val item = findItem(soundItemId)?.item ?: return null
    val sourceAt = item.soundTimes() ?: return null
    val steps = (item.durationUs / MouthTrack.STEP_US).toInt() + 1
    val loudness = FloatArray(steps) { step ->
        val from = sourceAt(step * MouthTrack.STEP_US)
        val to = sourceAt(min((step + 1) * MouthTrack.STEP_US, item.durationUs))
        // A reversed clip runs down its file.
        peaks.peakBetween(min(from, to), max(from, to))
    }
    val loudest = loudness.max()
    if (loudest < SILENCE) return null
    return buildString(steps) { for (step in 0 until steps) append(openAt(loudness, step, loudest)) }
}

// Each syllable is measured against the sounds around it, not only against the loudest one: speech recorded at one even level still opens and shuts, and a quiet part opens less.
private fun openAt(loudness: FloatArray, step: Int, loudest: Float): Int {
    val now = loudness[step] / loudest
    if (now < SHUT_UNDER) return 0
    var high = 0f
    var low = 1f
    for (near in max(0, step - AROUND)..min(loudness.lastIndex, step + AROUND)) {
        high = max(high, loudness[near] / loudest)
        low = min(low, loudness[near] / loudest)
    }
    val base = min(low, high * EVEN_SHARE)
    val shape = (now - base) / (high - base)
    return (shape * sqrt(high) * MouthTrack.WIDEST).roundToInt()
}

/** Lands mouth [media] as sticker [itemId] at the playhead [atUs], a little under the middle. Nobody talks yet, so it opens and shuts by itself like every moving sticker. */
fun Project.addMouth(media: MediaRef, atUs: Long, itemId: String, newTrackId: String): Project =
    addStickerItem(media, atUs, itemId, newTrackId).setStickerTransform(itemId, Transform(centerX = 0.5f, centerY = LANDING_Y))

/** The first of [heads] that no other sticker than [mouthId] sits on at [atUs], so a second mouth goes to the second face; null when there is none. */
fun Project.headWithoutMouth(heads: List<EffectSpot>, mouthId: String, atUs: Long): EffectSpot? {
    val others = stickersAt(atUs).filter { it.id != mouthId && MouthCatalog.idOf(it.source) != null }
    val shortSide = min(canvas.widthPx, canvas.heightPx)
    return heads.firstOrNull { head ->
        val half = head.size * shortSide / 2
        others.none { abs(it.transform.centerX - head.centerX) * canvas.widthPx < half && abs(it.transform.centerY - head.centerY) * canvas.heightPx < half }
    }
}

/** Mouth [mouthId] put on [head], where a mouth is and as big as one. */
fun Project.putMouthOn(mouthId: String, head: EffectSpot): Project {
    val mouth = stickerItem(mouthId) ?: return this
    val size = PixelSize(canvas.widthPx, canvas.heightPx)
    val headPx = head.size * min(size.widthPx, size.heightPx)
    val box = stickerSizeAtScaleOne(mouth.source.pixelSize, size)
    val scale = headPx * MouthCatalog.WIDTH_OF_HEAD / box.width
    val lipsY = head.centerY * size.heightPx + headPx * MouthCatalog.BELOW_HEAD_MIDDLE
    return setStickerTransform(mouthId, Transform(centerX = head.centerX, centerY = (lipsY + (0.5f - MouthCatalog.LIPS_AT) * box.height * scale) / size.heightPx, scale = scale))
}

/**
 * Mouth [mouthId] says sound [soundItemId], which opens it as [opening] tells ([mouthOpening]). The mouth shows for as long as the sound is heard; one that moves with keyframes keeps
 * its own time and says the part that falls into it.
 */
fun Project.letTalk(mouthId: String, soundItemId: String, opening: String, newTrackId: String): Project {
    val (track, _) = findItem(mouthId) ?: return this
    val mouth = stickerItem(mouthId) ?: return this
    val sound = findItem(soundItemId)?.item ?: return this
    val lengthUs = min(sound.durationUs, videoLengthUs() - sound.startUs)
    if (lengthUs < MIN_ITEM_DURATION_US) return this
    val says = MouthTrack(soundItemId, opening)
    if (mouth.keyframes.isNotEmpty()) return replaceMouth(mouth.copy(mouth = says, trimInUs = mouth.startUs - sound.startUs))
    val talking = mouth.copy(startUs = sound.startUs, durationUs = lengthUs, trimInUs = 0L, mouth = says)
    if (track.copy(items = track.items - mouth).isFree(talking.startUs, talking.startUs + lengthUs)) return replaceMouth(talking)
    val without = replaceTrack(track.copy(items = track.items - mouth))
    return without.withItemOnFreeLane(talking, TrackKind.STICKER, without.tracks().filter { it.kind == TrackKind.STICKER }, newTrackId)
}

private fun Project.replaceMouth(mouth: StickerItem): Project =
    withTracks(tracks().map { track -> if (track.items.none { it.id == mouth.id }) track else track.copy(items = track.items.map { if (it.id == mouth.id) mouth else it }) })

/**
 * A video that ends with a photo, made to end at [endUs]: a photo lasts as long as somebody talks over it. Unchanged when the last clip is a video, which has only its own length.
 */
fun Project.endPhotoAt(endUs: Long): Project {
    val last = mainVideoClips().maxByOrNull { it.startUs }?.takeIf { it.source.kind == MediaKind.IMAGE } ?: return this
    return trimItem(last.id, TrimEdge.END, endUs)
}

/** The same, ending with sound [soundItemId], but not before [atLeastUs] and at most [PHOTO_ROOM_US] after the sound's start. */
fun Project.endPhotoWith(soundItemId: String, atLeastUs: Long): Project {
    val sound = findItem(soundItemId)?.item ?: return this
    return endPhotoAt(max(atLeastUs, sound.startUs + min(sound.durationUs, PHOTO_ROOM_US)))
}

/** The longest speech or sound a photo at the end of a video makes room for. */
const val PHOTO_ROOM_US = 30_000_000L

private const val LANDING_Y = 0.58f

/** Quieter than this in the whole stretch is silence. */
private const val SILENCE = 0.02f

/** A step quieter than this share of the loudest is a pause: the mouth is shut. */
private const val SHUT_UNDER = 0.1f

/** The steps on each side a syllable is measured against: 0.4 s, about two syllables. */
private const val AROUND = 6

/** In a long even sound (a scream) the quietest step counts as at most this share of the loudest: the mouth stays wide open and does not tremble. */
private const val EVEN_SHARE = 0.7f
