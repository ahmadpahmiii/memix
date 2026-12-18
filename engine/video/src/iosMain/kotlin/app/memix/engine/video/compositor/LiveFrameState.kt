package app.memix.engine.video.compositor

import app.memix.core.model.project.Transform

/** An opacity a slider is moving, for the overlay or sticker [itemId] (the twin of Android's `LiveOpacity`). Immutable: one reference is swapped whole. */
internal class LiveOpacity(val itemId: String, val opacity: Float)

/** A main clip's framing while a finger or a held Position arrow moves it (P4-16). */
internal class LiveClipFraming(val itemId: String, val framing: Transform)

/**
 * What the editor changes while a gesture runs, which the compositor reads on every frame, so an edit needs no new composition (the audio twin is `LiveAudio`).
 * The main thread writes, the render queue reads; each field is one immutable reference replaced whole, so no lock is needed and a frame never allocates to read it.
 * One per preview session: every composition of the session shares it, so a gesture that began before a rebuild carries on in the new one. Exports have none.
 */
internal class LiveFrameState {
    /** The overlay under a finger: drawn at alpha 0 (the editor draws a stand-in instead). */
    @kotlin.concurrent.Volatile
    var hiddenOverlayId: String? = null

    @kotlin.concurrent.Volatile
    var opacity: LiveOpacity? = null

    @kotlin.concurrent.Volatile
    var framing: LiveClipFraming? = null

    /** What the gestures hold now, taken when an edit is committed. */
    class Snapshot(val hiddenOverlayId: String?, val opacity: LiveOpacity?, val framing: LiveClipFraming?)

    fun snapshot() = Snapshot(hiddenOverlayId, opacity, framing)

    /**
     * Lets go of what a committed edit replaced (the rebuilt composition draws the project's own values), once that composition is shown: only the values that
     * are still the ones [taken], so a gesture that began meanwhile carries on.
     */
    fun clearIfUnchanged(taken: Snapshot) {
        if (hiddenOverlayId == taken.hiddenOverlayId) hiddenOverlayId = null
        if (opacity === taken.opacity) opacity = null
        if (framing === taken.framing) framing = null
    }
}
