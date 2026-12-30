package app.memix.engine.video

import app.memix.core.domain.project.eyeMovesOf
import app.memix.core.domain.project.steadyMovesOf
import app.memix.core.model.project.AudioClip
import app.memix.core.model.project.CanvasBackground
import app.memix.core.model.project.Keyframe
import app.memix.core.model.text.graphemeCount
import app.memix.core.model.project.MediaClip
import app.memix.core.model.project.geometry
import app.memix.core.model.project.isFramed
import app.memix.core.model.project.look
import app.memix.core.model.project.shownSize
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.model.project.SpeedCatalog
import app.memix.core.model.project.SpeedPoint
import app.memix.core.model.project.TextItem
import app.memix.core.model.project.TimelineItem
import app.memix.core.model.project.Track
import app.memix.core.model.project.TrackKind
import app.memix.core.model.project.peakVolume
import app.memix.engine.video.voice.VoiceChoice

/** What [CompositionPlanner.plan] returns. */
internal sealed interface PlanResult {
    data class Ready(val plan: CompositionPlan) : PlanResult

    data class Unplayable(val problem: PlanProblem) : PlanResult
}

/** Why a project can't be rendered. The editor's own edits never lead here; a damaged project can. */
internal sealed interface PlanProblem {
    /** The main video track has no clip with a positive length. */
    data object EmptyMainTrack : PlanProblem

    /** A main video clip starts before time 0 or before the previous clip ends. */
    data class MainClipOutOfPlace(val itemId: String) : PlanProblem
}

/**
 * Turns a [Project] into a [CompositionPlan]. The main video track becomes one sequence, with a gap
 * for any empty time between clips. Each unmuted meme sound and audio track becomes one or more audio
 * lanes, cut to the main track's length. Captions are drawn over the video in lane order, a lower text lane over a
 * higher one, also cut to that length (P1-10). Every item is placed by its start time, never by its index
 * in the track (CLAUDE.md rule 4).
 *
 * Items at 0% are left out of an export's plan (they'd only add silence). A preview's plan keeps them
 * ([keepSilentItems]), so the Volume slider can raise one and be heard while it moves (P1-09).
 *
 * Each overlay track becomes one overlay layer (P4-01), in track order, bottom to top, cut to the main track's length and padded
 * with gaps to it. Overlay videos that the phone can't decode at the same time as the rest are left out by [OverlayAdmission],
 * against [videoDecoderBudget] decoders for the main clip and the overlay videos together.
 */
internal object CompositionPlanner {
    fun plan(
        project: Project,
        keepSilentItems: Boolean = false,
        videoDecoderBudget: Int = OverlayAdmission.DEFAULT_VIDEO_DECODER_BUDGET,
    ): PlanResult {
        val tracks = project.video?.tracks.orEmpty()
        val mainTrack = tracks.firstOrNull { it.kind == TrackKind.MAIN_VIDEO }
        val mainClips = mainTrack?.items.orEmpty()
            .filterIsInstance<MediaClip>()
            .filter { it.durationUs > 0 }
            .sortedBy { it.startUs }
        if (mainTrack == null || mainClips.isEmpty()) return PlanResult.Unplayable(PlanProblem.EmptyMainTrack)
        firstMisplacedClip(mainClips)?.let { return PlanResult.Unplayable(PlanProblem.MainClipOutOfPlace(it.id)) }

        // Sorted by start and not overlapping, so the last clip ends last.
        val durationUs = mainClips.last().endUs
        val canvas = PixelSize(project.canvas.widthPx, project.canvas.heightPx)
        val visuals = mainClips.associateWith { it.toVisualClip(mainTrack.muted, keepSilentItems, project) }
        val transitions = TransitionPlanner.plan(mainClips, { visuals.getValue(it) }, durationUs)
        // A transition's partner sequence holds one more video decoder while a window plays.
        val decoderBudget = if (transitions.layer != null) videoDecoderBudget - 1 else videoDecoderBudget
        val overlays = overlayLayers(tracks, canvas, mainClips, durationUs, decoderBudget, keepSilentItems)
        val plan = CompositionPlan(
            canvasWidthPx = project.canvas.widthPx,
            canvasHeightPx = project.canvas.heightPx,
            background = when (val background = project.canvas.background) {
                is CanvasBackground.Solid -> PlanBackground.Color(background.color.argb)
                CanvasBackground.Blur -> PlanBackground.Blur
                is CanvasBackground.Image -> PlanBackground.Image(background.source)
            },
            durationUs = durationUs,
            mainVideo = backToBack(mainClips, ::Gap) { clip -> visuals.getValue(clip).withTransitions(transitions.windowsByClipId[clip.id].orEmpty(), clip.startUs) },
            transitionLayer = transitions.layer,
            overlays = overlays.layers.withPictureNumbers(project),
            audioLanes = tracks.filter { it.kind.carriesSound() && !it.muted }.flatMap { audioLanes(it, durationUs, keepSilentItems) },
            captions = captions(tracks, durationUs),
            stickers = stickerClipsOf(tracks, durationUs, canvas),
            effects = effectSpansOf(project),
            skippedOverlayIds = overlays.skippedIds,
            notRendered = notRendered(tracks) + unbuiltEffectLines(project) + overlays.skippedLines,
        )
        return PlanResult.Ready(plan)
    }

    private fun firstMisplacedClip(sortedClips: List<MediaClip>): MediaClip? {
        var previousEndUs = 0L
        for (clip in sortedClips) {
            if (clip.startUs < previousEndUs) return clip
            previousEndUs = clip.endUs
        }
        return null
    }

    // At a cut with a transition the transition brings the clip in or takes it out, so the clip's own In or Out doesn't play there (L-43).
    private fun VisualClip.withTransitions(windows: List<TransitionWindow>, startUs: Long): VisualClip =
        copy(transitions = windows, motion = motion?.without(animIn = windows.any { it.startUs < startUs }, animOut = windows.any { it.startUs >= startUs }))

    private fun MediaClip.toVisualClip(trackMuted: Boolean, keepSilent: Boolean, project: Project) = VisualClip(
        itemId = id,
        source = source,
        trimInUs = trimInUs,
        trimOutUs = trimOutUs,
        fit = fit,
        pixelSize = shownSize,
        playsOwnAudio = playsOwnSound(trackMuted, keepSilent),
        volume = plannedVolume(),
        keyframes = keyframes,
        geometry = geometry,
        transform = transform,
        chromaKey = chromaKey,
        mask = mask,
        look = look,
        cutOut = cutOutPlan(trimInUs, trimOutUs, playsBackward()),
        censors = censorsPlan(trimInUs, trimOutUs, playsBackward()),
        steady = ClipByPicture.of(project.steadyMovesOf(this), this, trimInUs, trimOutUs, playsBackward()),
        eyes = ClipByPicture.of(project.eyeMovesOf(this), this, trimInUs, trimOutUs, playsBackward()),
        cleanUp = cleanUp,
        voice = if (playsOwnSound(trackMuted, keepSilent)) voicePlan(trimInUs, trimOutUs, playsBackward()) else null,
        speed = SpeedCatalog.speedOf(this),
        speedCurve = SpeedCatalog.curveOf(this),
        reversed = playsBackward(),
        smoothSlow = SpeedCatalog.smoothsSlow(this),
        motion = clipMotionOf(animation, id, durationUs, headCutUs = 0, PixelSize(project.canvas.widthPx, project.canvas.heightPx), fillsFrame = true),
        movesWhole = animation != null && project.canvas.background == CanvasBackground.Blur && !isFramed && chromaKey == null && mask == null && cutOut?.keepsBackground != false,
    )

    // The removed background of a video clip, with the part of the original file the plan clip plays (a reversal swaps the file later, the cut stays in the original's time).
    private fun MediaClip.cutOutPlan(playedInUs: Long, playedOutUs: Long, backward: Boolean): ClipCutOut? {
        val settings = cutOut?.takeIf { source.kind == MediaKind.VIDEO && freeze == null } ?: return null
        val path = source.cachedCopyPath ?: return null
        return ClipCutOut(id, source.pixelSize, settings, path, PlayedSpan(playedInUs, playedOutUs, backward))
    }

    private fun MediaClip.censorsPlan(playedInUs: Long, playedOutUs: Long, backward: Boolean): ClipCensors? =
        if (censors.isEmpty()) null else ClipCensors(censors, PlayedSpan(playedInUs, playedOutUs, backward))

    private fun MediaClip.voicePlan(playedInUs: Long, playedOutUs: Long, backward: Boolean): VoiceChoice? =
        keptSound?.let { VoiceChoice(it, source, PlayedSpan(playedInUs, playedOutUs, backward)) }

    // Only a video file plays backward; a photo and a frozen frame have no direction.
    private fun MediaClip.playsBackward(): Boolean = reversed && source.kind == MediaKind.VIDEO && freeze == null

    // The clip's own sound plays when it has one, isn't detached, isn't muted (the track, or Speed: Mute, or too fast to have a sound) and isn't at 0% (a preview keeps silent items so a raise is heard live).
    private fun MediaClip.playsOwnSound(trackMuted: Boolean, keepSilent: Boolean): Boolean =
        hasOwnSound() && !audioDetached && !trackMuted && !SpeedCatalog.silences(this) && (peakVolume() > 0f || keepSilent)

    // With keyframes they carry the level (P4-02), so the fixed volume stays at 1 and never switches the clip off or on by itself.
    private fun MediaClip.plannedVolume(): Float = if (keyframes.isEmpty()) volume else 1f

    // A video measured without a sound track this phone can decode (P1-02) is left silent. Media added before
    // schema 2 isn't measured (null); Media3 fills a sound track it can't find with silence.
    private fun MediaClip.hasOwnSound(): Boolean = source.kind == MediaKind.VIDEO && source.hasAudio != false

    private fun audioLanes(track: Track, timelineEndUs: Long, keepSilent: Boolean): List<AudioLane> {
        val clips = track.items
            .filterIsInstance<AudioClip>()
            .filter { it.peakVolume() > 0f || keepSilent }
            .mapNotNull { it.cutTo(timelineEndUs) }
            .sortedBy { it.clip.startUs }
        return packIntoLanes(clips).map { laneClips ->
            AudioLane(track.id, track.kind, soundSegments(laneClips))
        }
    }

    // The lane's sounds back to back from time 0, with a gap for each empty stretch (like [backToBack]).
    private fun soundSegments(clips: List<CutClip>): List<AudioSegment> = buildList {
        var cursorUs = 0L
        for (cut in clips) {
            if (cut.clip.startUs > cursorUs) add(Gap(cut.clip.startUs - cursorUs))
            add(cut.toSoundClip())
            cursorUs = cut.busyUntilUs
        }
    }

    /** What [overlayLayers] found: the layers to draw, and the overlay clips left out with a log line each. */
    private class OverlayLayers(val layers: List<OverlayLayer>, val skippedIds: List<String>, val skippedLines: List<String>)

    private fun overlayLayers(tracks: List<Track>, canvas: PixelSize, mainClips: List<MediaClip>, durationUs: Long, videoDecoderBudget: Int, keepSilent: Boolean): OverlayLayers {
        val skipped = mutableListOf<Pair<String, String>>() // item id to its log line
        // The first overlay track is the lowest layer.
        val overlayTracks = tracks.filter { it.kind == TrackKind.OVERLAY }
        val cutByLayer = overlayTracks.map { track ->
            cutOverlays(track, canvas, durationUs, keepSilent) { clip, reason -> skipped += clip.id to "Not rendered: overlay ${clip.id} ($reason)" }
        }
        val admitted = admittedVideos(cutByLayer, mainClips, videoDecoderBudget)
        val layers = overlayTracks.zip(cutByLayer).mapNotNull { (track, cuts) ->
            val (kept, left) = cuts.partition { it.clip.isStill || it.clip.itemId in admitted }
            left.forEach { skipped += it.clip.itemId to overBudgetLine(it.clip.itemId, videoDecoderBudget) }
            if (kept.isEmpty()) null else OverlayLayer(track.id, overlaySegments(kept, durationUs))
        }
        return OverlayLayers(layers, skipped.map { it.first }, skipped.map { it.second })
    }

    private fun admittedVideos(cutByLayer: List<List<CutOverlay>>, mainClips: List<MediaClip>, videoDecoderBudget: Int): Set<String> {
        val candidates = cutByLayer.flatMapIndexed { layer, cuts ->
            cuts.filterNot { it.clip.isStill }.map { OverlayAdmission.Candidate(it.clip.itemId, layer, it.startUs, it.startUs + it.clip.durationUs) }
        }
        val mainVideoSpans = mainClips.filter { it.source.kind == MediaKind.VIDEO }.map { it.startUs until it.endUs }
        return OverlayAdmission.admit(candidates, mainVideoSpans, videoDecoderBudget)
    }

    private fun overBudgetLine(itemId: String, budget: Int) =
        "Not rendered: overlay $itemId (more videos at once than this phone decodes: main video and overlay videos together, at most $budget)"

    /** An overlay clip cut to the video, with where it starts on the timeline. */
    private class CutOverlay(val clip: OverlayClip, val startUs: Long)

    // The clips of one overlay track that can be drawn: cut to 0..durationUs, in time order, none overlapping the one before.
    private fun cutOverlays(track: Track, canvas: PixelSize, durationUs: Long, keepSilent: Boolean, skip: (MediaClip, String) -> Unit): List<CutOverlay> {
        val cuts = mutableListOf<CutOverlay>()
        var cursorUs = 0L
        for (clip in track.items.filterIsInstance<MediaClip>().sortedBy { it.startUs }) {
            if (clip.durationUs <= 0 || clip.startUs >= durationUs) continue
            val pixelSize = clip.shownSize
            if (pixelSize == null) {
                skip(clip, "its picture size isn't known")
                continue
            }
            val cut = clip.cutTo(durationUs, pixelSize, canvas, plays = clip.playsOwnSound(track.muted, keepSilent)) ?: continue
            if (cut.startUs < cursorUs) {
                skip(clip, "it overlaps the clip before it on its layer")
                continue
            }
            cuts += cut
            cursorUs = cut.startUs + cut.clip.durationUs
        }
        return cuts
    }

    // The part of the clip that lies between 0 and the end of the video; a photo only has a length, so it is cut from 0 as well.
    private fun MediaClip.cutTo(timelineEndUs: Long, pixelSize: PixelSize, canvas: PixelSize, plays: Boolean): CutOverlay? {
        val headCutUs = (-startUs).coerceAtLeast(0)
        val cutStartUs = startUs + headCutUs
        val lengthUs = minOf(durationUs - headCutUs, timelineEndUs - cutStartUs)
        if (lengthUs <= 0) return null
        val isPhoto = source.kind == MediaKind.IMAGE
        // The cuts are timeline time; the clip's speed turns them into the source span that plays (a photo has none).
        val speed = SpeedCatalog.speedOf(this)
        val curve = SpeedCatalog.curveOf(this)
        if (curve != null) return cutCurvedTo(curve, headCutUs, lengthUs, cutStartUs, pixelSize, canvas, plays)
        // A reversed clip's start is the end of its source range, so a cut at its head takes source off the end and the kept part counts back from there (P4-10).
        val backward = playsBackward()
        val keptStartUs = if (backward) trimOutUs - SpeedCatalog.sourceSpanOf(headCutUs, speed) else trimInUs + SpeedCatalog.sourceSpanOf(headCutUs, speed)
        val cutTrimInUs = if (isPhoto) 0L else if (backward) maxOf(trimInUs, keptStartUs - SpeedCatalog.sourceSpanOf(lengthUs, speed)) else keptStartUs
        val cutTrimOutUs = if (isPhoto) lengthUs else if (backward) keptStartUs else minOf(trimOutUs, cutTrimInUs + SpeedCatalog.sourceSpanOf(lengthUs, speed))
        val clip = OverlayClip(
            id, source, cutTrimInUs, cutTrimOutUs, pixelSize, transform, opacity,
            geometry = geometry,
            playsOwnAudio = plays,
            volume = plannedVolume(),
            keyframes = keyframes.shiftedBy(headCutUs),
            chromaKey = chromaKey,
            mask = mask,
            look = look,
            cutOut = cutOutPlan(cutTrimInUs, cutTrimOutUs, backward),
            censors = censorsPlan(cutTrimInUs, cutTrimOutUs, backward),
            cleanUp = cleanUp,
            voice = if (plays) voicePlan(cutTrimInUs, cutTrimOutUs, backward) else null,
            speed = speed,
            reversed = backward,
            smoothSlow = SpeedCatalog.smoothsSlow(this),
            motion = clipMotionOf(animation, id, durationUs, headCutUs, canvas),
            blend = blend,
        )
        return CutOverlay(clip, cutStartUs)
    }

    // A curved overlay cut by the video's start or end (P4-09b): the curve decides how much picture the cut keeps, and the kept part gets its own curve so every place
    // keeps its speed. The picture counts in playing order, so a reversed clip's kept part counts down from its trim-out.
    private fun MediaClip.cutCurvedTo(curve: List<SpeedPoint>, headCutUs: Long, lengthUs: Long, cutStartUs: Long, pixelSize: PixelSize, canvas: PixelSize, plays: Boolean): CutOverlay {
        val pictureStartUs = retime.sourceOf(headCutUs)
        val pictureEndUs = keptPictureEnd(curve, pictureStartUs, retime.sourceOf(headCutUs + lengthUs), lengthUs)
        val backward = playsBackward()
        val keptInUs = if (backward) trimOutUs - pictureEndUs else trimInUs + pictureStartUs
        val keptOutUs = if (backward) trimOutUs - pictureStartUs else trimInUs + pictureEndUs
        val clip = OverlayClip(
            id, source,
            trimInUs = keptInUs,
            trimOutUs = keptOutUs,
            pixelSize = pixelSize, transform = transform, opacity = opacity,
            geometry = geometry,
            playsOwnAudio = plays,
            volume = plannedVolume(),
            keyframes = keyframes.shiftedBy(headCutUs),
            chromaKey = chromaKey,
            mask = mask,
            look = look,
            cutOut = cutOutPlan(keptInUs, keptOutUs, backward),
            censors = censorsPlan(keptInUs, keptOutUs, backward),
            cleanUp = cleanUp,
            voice = if (plays) voicePlan(keptInUs, keptOutUs, backward) else null,
            speed = SpeedCatalog.speedOf(this),
            speedCurve = SpeedCatalog.rebasedCurve(curve, sourceSpanUs, pictureStartUs, pictureEndUs - pictureStartUs),
            reversed = backward,
            smoothSlow = SpeedCatalog.smoothsSlow(this),
            motion = clipMotionOf(animation, id, durationUs, headCutUs, canvas),
            blend = blend,
        )
        return CutOverlay(clip, cutStartUs)
    }

    // A cut re-eases the curve a little (a cosine ease cut in the middle is another shape), so the kept picture may play slightly longer than the room it was cut for,
    // and a layer must never run past the video: the picture's end moves in until the kept part fits (a few steps of halving, a few ms at most).
    private fun MediaClip.keptPictureEnd(curve: List<SpeedPoint>, startUs: Long, wantedEndUs: Long, roomUs: Long): Long {
        fun lengthOf(endUs: Long) = SpeedCatalog.retimeOf(SpeedCatalog.speedOf(this), SpeedCatalog.rebasedCurve(curve, sourceSpanUs, startUs, endUs - startUs), endUs - startUs).timelineLengthUs
        if (lengthOf(wantedEndUs) <= roomUs) return wantedEndUs
        var fits = startUs
        var tooLong = wantedEndUs
        repeat(CUT_SEARCH_STEPS) {
            val middle = (fits + tooLong) / 2
            if (lengthOf(middle) <= roomUs) fits = middle else tooLong = middle
        }
        return fits
    }

    // The layer's clips back to back from time 0, a gap for each empty stretch and one after the last up to the end of the video.
    private fun overlaySegments(clips: List<CutOverlay>, durationUs: Long): List<OverlaySegment> = buildList {
        var cursorUs = 0L
        for (cut in clips) {
            if (cut.startUs > cursorUs) add(Gap(cut.startUs - cursorUs))
            add(cut.clip)
            cursorUs = cut.startUs + cut.clip.durationUs
        }
        if (cursorUs < durationUs) add(Gap(durationUs - cursorUs))
    }

    // Text lanes from the first to the last, so a lower lane draws over a higher one (spec P1-10 → Draw order); blank
    // text draws nothing, and a caption past the end of the video isn't shown.
    private fun captions(tracks: List<Track>, timelineEndUs: Long): List<CaptionClip> =
        tracks.filter { it.kind == TrackKind.TEXT }.flatMap { track ->
            track.items.filterIsInstance<TextItem>()
                .filter { it.text.isNotBlank() && it.startUs < timelineEndUs && it.durationUs > 0 }
                .sortedBy { it.startUs }
                .map {
                    CaptionClip(it.id, it.startUs.coerceAtLeast(0), minOf(it.endUs, timelineEndUs), it.text, it.style, it.transform, it.keyframes.shiftedBy((-it.startUs).coerceAtLeast(0)),
                        it.animIn, it.animOut, it.animLoop, it.loopOffsetUs, it.durationUs, if (it.hasAnimation) it.text.graphemeCount() else 0)
                }
        }

    /**
     * A clip cut to the video, and how long it was before the cut ([fullLengthUs]: where its Fade out counts back from). [tailUs] is
     * how long its echo rings after it: up to the effects' tail, and never past the end of the video (spec P3-09 → Echo), so a clip
     * the video cuts has none.
     */
    private class CutClip(val clip: AudioClip, val fullLengthUs: Long, val tailUs: Long) {
        /** Where its lane is free again: a sound that starts before this goes on another lane, so the tail rings under it. */
        val busyUntilUs: Long get() = clip.endUs + tailUs

        /** This clip with its tail cut so it is over by [limitUs]. */
        fun withTailEndingBy(limitUs: Long) = CutClip(clip, fullLengthUs, minOf(tailUs, (limitUs - clip.endUs).coerceAtLeast(0)))

        fun toSoundClip() = SoundClip(
            clip.id, clip.source, clip.trimInUs, clip.trimOutUs,
            // With keyframes they carry the level (P4-02), so the fixed volume stays at 1.
            volume = if (clip.keyframes.isEmpty()) clip.volume else 1f,
            effects = clip.effects,
            clipLengthUs = fullLengthUs,
            tailUs = tailUs,
            keyframes = clip.keyframes,
            cleanUp = clip.cleanUp,
            voice = clip.keptSound?.let { VoiceChoice(it, clip.source, PlayedSpan(clip.trimInUs, clip.trimOutUs, reversed = false)) },
        )
    }

    /**
     * The part of this clip that lies between 0 and [timelineEndUs], or null when none of it does. The cuts are timeline time;
     * the clip's speed turns them into source time. A clip that starts before 0 (the editor never makes one) loses the start of its Fade in
     * with the cut head: the fade is not shifted, so the sound would begin a little louder than the timeline shows.
     */
    private fun AudioClip.cutTo(timelineEndUs: Long): CutClip? {
        val headCutUs = (-startUs).coerceAtLeast(0)
        val cutStartUs = startUs + headCutUs
        val cutTrimInUs = trimInUs + effects.sourceSpanOf(headCutUs)
        val cutTrimOutUs = minOf(trimOutUs, cutTrimInUs + effects.sourceSpanOf(timelineEndUs - cutStartUs))
        if (cutTrimOutUs <= cutTrimInUs) return null
        val cut = copy(startUs = cutStartUs, trimInUs = cutTrimInUs, trimOutUs = cutTrimOutUs, keyframes = keyframes.shiftedBy(headCutUs))
        val tailUs = minOf(effects.tailUs, timelineEndUs - cut.endUs).coerceAtLeast(0)
        return CutClip(cut, fullLengthUs = durationUs, tailUs = tailUs)
    }

    // Clips on one track normally follow each other. When two overlap, the later one goes to the first
    // lane that is free at its start, so both are heard instead of one cutting the other off. An echo's tail keeps its lane busy too,
    // but a tail is not drawn and never worth many lanes (each lane is one more audio sequence to decode and mix): once tails have
    // opened [MAX_TAIL_LANES] more lanes than the clips alone need, the earlier sound's tail is cut at the next sound's start instead.
    private fun packIntoLanes(sortedClips: List<CutClip>): List<List<CutClip>> {
        val lanesWithoutTails = laneCountIgnoringTails(sortedClips)
        val lanes = mutableListOf<MutableList<CutClip>>()
        for (cut in sortedClips) {
            val freeLane = lanes.firstOrNull { it.last().busyUntilUs <= cut.clip.startUs }
            if (freeLane != null) {
                freeLane.add(cut)
                continue
            }
            val tailBlockedLane = lanes.firstOrNull { it.last().clip.endUs <= cut.clip.startUs }
            if (tailBlockedLane != null && lanes.size >= lanesWithoutTails + MAX_TAIL_LANES) {
                tailBlockedLane.add(tailBlockedLane.removeAt(tailBlockedLane.lastIndex).withTailEndingBy(cut.clip.startUs))
                tailBlockedLane.add(cut)
            } else {
                lanes.add(mutableListOf(cut))
            }
        }
        return lanes
    }

    private fun laneCountIgnoringTails(sortedClips: List<CutClip>): Int {
        val laneEnds = mutableListOf<Long>()
        for (cut in sortedClips) {
            val free = laneEnds.indexOfFirst { it <= cut.clip.startUs }
            if (free >= 0) laneEnds[free] = cut.clip.endUs else laneEnds.add(cut.clip.endUs)
        }
        return laneEnds.size
    }

    /** [sortedItems] (not overlapping) as back-to-back segments from time 0, with a gap for each empty stretch. */
    private fun <T : TimelineItem, S> backToBack(sortedItems: List<T>, gap: (Long) -> S, segment: (T) -> S): List<S> =
        buildList {
            var cursorUs = 0L
            for (item in sortedItems) {
                if (item.startUs > cursorUs) add(gap(item.startUs - cursorUs))
                add(segment(item))
                cursorUs = item.endUs
            }
        }

    // Keyframes count from where the clip now starts: a cut head (an item that begins before 0, which the editor never makes) moves them back.
    private fun List<Keyframe>.shiftedBy(headCutUs: Long): List<Keyframe> =
        if (headCutUs == 0L || isEmpty()) this else map { it.copy(timeUs = it.timeUs - headCutUs) }

    private fun notRendered(tracks: List<Track>): List<String> = tracks.mapNotNull { track ->
        val ticket = ticketThatAddsRendering(track.kind)
        if (ticket == null || track.items.isEmpty()) return@mapNotNull null
        "Not rendered yet: ${track.kind.name.lowercase()} track ${track.id} (${itemCount(track)}), arrives with $ticket"
    }

    /** The ticket that renders a track kind this engine skips today, or null when it renders it. */
    private fun ticketThatAddsRendering(kind: TrackKind): String? = when (kind) {
        TrackKind.MAIN_VIDEO, TrackKind.OVERLAY, TrackKind.MEME_SOUND, TrackKind.AUDIO, TrackKind.TEXT, TrackKind.EFFECT, TrackKind.STICKER -> null
    }

    private fun unbuiltEffectLines(project: Project): List<String> =
        unbuiltEffectIdsOf(project).map { "Not rendered yet: effect $it, arrives with P4-06b" }

    private fun itemCount(track: Track): String = if (track.items.size == 1) "1 item" else "${track.items.size} items"

    private fun TrackKind.carriesSound(): Boolean = this == TrackKind.MEME_SOUND || this == TrackKind.AUDIO

    private val TimelineItem.endUs: Long get() = startUs + durationUs

    /** Tails may open this many more lanes than the clips alone need (each lane is one more audio sequence in the composition). */
    private const val MAX_TAIL_LANES = 2
    private const val CUT_SEARCH_STEPS = 24
}
