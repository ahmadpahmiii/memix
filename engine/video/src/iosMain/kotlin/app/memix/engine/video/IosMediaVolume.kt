package app.memix.engine.video

import app.memix.core.domain.sound.MediaVolume

/**
 * The volume previews play at, read each time a preview starts (the domain asks once per app session, so no observer keeps a copy fresh). It follows the volume
 * buttons, not the ring/silent switch, like Android's music stream. The audio session is [IosAudioSession]'s: this reads through it and never sets a category
 * of its own. It lives in `:engine:video` (not `:platform:services`) so that one module owns the session. Main thread.
 */
internal class IosMediaVolume : MediaVolume {
    override fun isSilent(): Boolean = IosAudioSession.outputVolume() == 0f
}
