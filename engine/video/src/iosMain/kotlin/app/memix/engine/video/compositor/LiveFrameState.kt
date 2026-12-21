package app.memix.engine.video.compositor

import app.memix.core.model.project.ChromaKey
import app.memix.core.model.project.ClipLook
import app.memix.core.model.project.ClipMask
import app.memix.core.model.project.Transform
import app.memix.core.model.project.VideoCutOut
import app.memix.engine.video.EffectSpan

/** An opacity a slider is moving, for the overlay or sticker [itemId] (the twin of Android's `LiveOpacity`). Immutable: one reference is swapped whole. */
internal class LiveOpacity(val itemId: String, val opacity: Float)

/** A main clip's framing while a finger or a held Position arrow moves it (P4-16). */
internal class LiveClipFraming(val itemId: String, val framing: Transform)

/** The id of an item the editor's stand-in draws instead, as one object so a committed edit can tell its own hiding from a newer one by identity. */
internal class LiveHidden(val itemId: String)

/** A green screen a slider is moving, for the clip [itemId] (the twin of Android's `LiveChromaKey`). */
internal class LiveClipKey(val itemId: String, val key: ChromaKey)

/** A shape mask a finger or slider is moving, for the clip [itemId] (the twin of `LiveMask`). */
internal class LiveClipMask(val itemId: String, val mask: ClipMask)

/** The looks the filter strip or an Adjust slider is moving, by clip id (the twin of `LiveLook`). Never changed after it is made: a new one is swapped in. */
internal class LiveClipLooks(val byItem: Map<String, ClipLook>)

/** The removed-background settings a slider is moving, by clip id (the twin of `CutOutMaskSource.preview`). */
internal class LiveClipCutOuts(val byItem: Map<String, VideoCutOut>)

/**
 * What the editor changes while a gesture runs, which the compositor reads on every frame, so an edit needs no new composition (the audio twin is `LiveAudio`).
 * The main thread writes, the render queue reads; each field is one immutable reference replaced whole, so no lock is needed and a frame never allocates to read it.
 * One per preview session: every composition of the session shares it, so a gesture that began before a rebuild carries on in the new one. Exports have none.
 */
internal class LiveFrameState {
    /** The overlay under a finger: drawn at alpha 0 (the editor draws a stand-in instead). */
    @kotlin.concurrent.Volatile
    var hiddenOverlay: LiveHidden? = null

    @kotlin.concurrent.Volatile
    var opacity: LiveOpacity? = null

    @kotlin.concurrent.Volatile
    var framing: LiveClipFraming? = null

    /** The caption the editor's stand-in draws instead (typed or moved): the compositor leaves it out. */
    @kotlin.concurrent.Volatile
    var hiddenCaption: LiveHidden? = null

    @kotlin.concurrent.Volatile
    var key: LiveClipKey? = null

    @kotlin.concurrent.Volatile
    var mask: LiveClipMask? = null

    @kotlin.concurrent.Volatile
    var looks: LiveClipLooks? = null

    @kotlin.concurrent.Volatile
    var cutOuts: LiveClipCutOuts? = null

    /**
     * The effect items the compositor draws (the twin of Android's `LiveEffects`): replaced whole by an add, move, trim or Intensity change, so the next frame draws the
     * new list with no new composition. Null until the first composition is shown: the plan's own list is drawn then. Not part of [Snapshot]: the editor's list is the
     * newest project's, never a gesture's to give back.
     */
    @kotlin.concurrent.Volatile
    var effectSpans: List<EffectSpan>? = null

    /** What the gestures hold now, taken when an edit is committed. */
    class Snapshot(
        val hiddenOverlay: LiveHidden?,
        val opacity: LiveOpacity?,
        val framing: LiveClipFraming?,
        val hiddenCaption: LiveHidden?,
        val key: LiveClipKey?,
        val mask: LiveClipMask?,
        val looks: LiveClipLooks?,
        val cutOuts: LiveClipCutOuts?,
    )

    fun snapshot() = Snapshot(hiddenOverlay, opacity, framing, hiddenCaption, key, mask, looks, cutOuts)

    /**
     * Lets go of what a committed edit replaced (the rebuilt composition draws the project's own values), once that composition is shown: only the values that
     * are still the ones [taken], so a gesture that began meanwhile carries on.
     */
    fun clearIfUnchanged(taken: Snapshot) {
        if (hiddenOverlay === taken.hiddenOverlay) hiddenOverlay = null
        if (opacity === taken.opacity) opacity = null
        if (framing === taken.framing) framing = null
        if (hiddenCaption === taken.hiddenCaption) hiddenCaption = null
        if (key === taken.key) key = null
        if (mask === taken.mask) mask = null
        if (looks === taken.looks) looks = null
        if (cutOuts === taken.cutOuts) cutOuts = null
    }
}
