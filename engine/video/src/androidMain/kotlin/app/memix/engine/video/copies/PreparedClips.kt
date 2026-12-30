package app.memix.engine.video.copies

import android.net.Uri
import app.memix.core.domain.video.CopyFailure
import app.memix.core.domain.video.CopyKind
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.MediaRef
import app.memix.engine.video.CompositionPlan
import app.memix.engine.video.HeldFrames
import app.memix.engine.video.HoldKey

/** A plan with the clips that need a copy swapped for what plays now (see [withPreparedClips]), the files that go with the swap, and how far the copies are. */
internal class PreparedPlan(
    val plan: CompositionPlan,
    /** The plan's files, plus one for every copy or still the swap brought in. */
    val uriByMedia: Map<MediaRef, Uri>,
    /** The clips whose copy could not be made. */
    val failures: List<CopyFailure>,
    /** Where each copy stood when the swap was made, so a later change of one can be told from "still going". */
    val states: Map<CopyKey, CopyState?> = emptyMap(),
)

/** How far the slowest running copy of each kind is, 0 to 100; a kind with none running isn't in it. */
internal fun Map<CopyKey, CopyState?>.percents(): Map<CopyKind, Int> = buildMap {
    for ((key, state) in this@percents) if (state is CopyState.Preparing) put(key.kind, minOf(state.percent, get(key.kind) ?: state.percent))
}

/**
 * Makes a plan with clips that need a prepared copy playable: asks [copies] for each and swaps in the finished one. Until it is ready a reversed clip (P4-10) holds its
 * first frame as a silent still ([HeldFrames]), one that is only smooth (L-59) plays the file itself, and one that keeps only its voice or only the rest (L-61) plays all of its sound. The preview calls [forPreview] on every build and again when a copy finishes; the export calls [forExport], which
 * waits. Reads files: call off the main thread.
 */
internal class PreparedClips(private val copies: PreparedCopies, private val heldFrames: HeldFrames) {

    /** The plan for the preview of [owner]; starts the copies it lacks and cancels the ones [owner] no longer needs. */
    fun forPreview(owner: Any, plan: CompositionPlan, uriByMedia: Map<MediaRef, Uri>): PreparedPlan {
        val items = plan.preparedItems()
        val sources = sourcesOf(items.map { it.second }, uriByMedia)
        val states = copies.request(owner, sources)
        return swapped(plan, uriByMedia, states, items)
    }

    /** The plan for the export: waits for every copy ([onProgress] 0 to 1) and throws [CopyException] when one can't be made. */
    suspend fun forExport(owner: Any, plan: CompositionPlan, uriByMedia: Map<MediaRef, Uri>, onProgress: (Float) -> Unit): PreparedPlan {
        val items = plan.preparedItems()
        if (items.isEmpty()) return PreparedPlan(plan, uriByMedia, emptyList())
        val ready = copies.awaitAll(owner, sourcesOf(items.map { it.second }, uriByMedia), onProgress)
        return swapped(plan, uriByMedia, ready, items)
    }

    /** Emits when any copy's progress moved or one finished or failed. */
    val changes get() = copies.changes

    /** Where each of [keys] stands now; null for a range with no copy and no work started. */
    fun statesOf(keys: Set<CopyKey>): Map<CopyKey, CopyState?> = keys.associateWith(copies::stateOf)

    /** [owner] is gone (the preview closed): its copies in the making stop. */
    fun release(owner: Any) = copies.release(owner)

    // A range whose source file is missing is left out: its clip plays as black like any missing clip.
    private fun sourcesOf(keys: List<CopyKey>, uriByMedia: Map<MediaRef, Uri>): Map<CopyKey, Uri> =
        keys.distinct().mapNotNull { key -> uriByMedia[key.source]?.let { key to it } }.toMap()

    private fun swapped(plan: CompositionPlan, uriByMedia: Map<MediaRef, Uri>, states: Map<CopyKey, CopyState>, items: List<Pair<String, CopyKey>>): PreparedPlan {
        if (items.isEmpty()) return PreparedPlan(plan, uriByMedia, emptyList())
        val uris = uriByMedia.toMutableMap()
        val pieces = states.mapValues { (key, state) -> pieceOf(key, state, uriByMedia, uris) }
        val swappedPlan = plan.withPreparedClips { key -> pieces[key] }
        val failures = items.mapNotNull { (itemId, key) -> (states[key] as? CopyState.Failed)?.let { CopyFailure(itemId, key.kind, it.noSpace, it.tooLong) } }
        return PreparedPlan(swappedPlan, uris, failures, states)
    }

    private fun pieceOf(key: CopyKey, state: CopyState, uriByMedia: Map<MediaRef, Uri>, uris: MutableMap<MediaRef, Uri>): PreparedPiece? = when (state) {
        is CopyState.Ready -> if (key.sound != null) PreparedPiece.Sound(state.file.path, state.range) else playing(state, uris)
        is CopyState.NotNeeded -> null
        is CopyState.Preparing, is CopyState.Failed -> when {
            !key.reversed || key.sound != null -> null
            // Slow and backward: the plain reversed copy if there is one, else the clip's first frame, which is the last frame of the range, held and silent.
            else -> (key.smooth?.let { copies.stateOf(key.copy(smooth = null)) } as? CopyState.Ready)?.let { playing(it, uris) } ?: firstFrame(key, uriByMedia, uris)
        }
    }

    private fun playing(copy: CopyState.Ready, uris: MutableMap<MediaRef, Uri>): PreparedPiece {
        val held = copy.range
        val ref = MediaRef(
            origin = MediaOrigin.CatalogItem("reversed/${copy.file.name}"),
            kind = MediaKind.VIDEO,
            durationUs = held.spanUs,
            pixelSize = held.source.pixelSize,
            // A source whose sound can't be carried over (more channels than the phone mixes down) gives a copy with no sound track.
            hasAudio = held.source.hasAudio?.let { it && hasSoundTrack(copy.file) },
        )
        uris[ref] = Uri.fromFile(copy.file)
        return if (held.reversed) PreparedPiece.Backward(ref, held.endUs, smooth = held.smooth != null) else PreparedPiece.Forward(ref, held.startUs)
    }

    private fun hasSoundTrack(file: java.io.File): Boolean {
        val extractor = android.media.MediaExtractor()
        return try {
            extractor.setDataSource(file.path)
            (0 until extractor.trackCount).any { extractor.getTrackFormat(it).getString(android.media.MediaFormat.KEY_MIME).orEmpty().startsWith("audio/") }
        } catch (e: java.io.IOException) {
            true
        } finally {
            extractor.release()
        }
    }

    private fun firstFrame(key: CopyKey, uriByMedia: Map<MediaRef, Uri>, uris: MutableMap<MediaRef, Uri>): PreparedPiece? {
        val sourceUri = uriByMedia[key.source] ?: return null
        val frameUs = maxOf(key.startUs, key.endUs - FRAME_US)
        val file = heldFrames.still(HoldKey(key.source, frameUs), sourceUri) ?: return null
        val ref = MediaRef(
            origin = MediaOrigin.CatalogItem("reversed-first-frame/${file.name}"),
            kind = MediaKind.IMAGE,
            pixelSize = key.source.pixelSize,
            hasAudio = false,
        )
        uris[ref] = Uri.fromFile(file)
        return PreparedPiece.Still(ref)
    }

    private companion object {
        /** The last frame of a range starts this long before its end. */
        const val FRAME_US = 33_333L
    }
}
