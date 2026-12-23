package app.memix.engine.video

import app.memix.core.model.project.Transform

/**
 * A main clip's framing as the shader reads it every frame while a finger or a held Position arrow moves the clip (P4-16; spec → Live feedback): [override]
 * is the place it has been put, null when the clip is drawn by its own transform or keyframes. The preview sets it so the picture follows without rebuilding
 * the composition; an export never does. The GL thread reads, the main thread writes: one reference, replaced whole.
 */
internal class LiveFraming {
    @Volatile
    var override: Transform? = null
}
