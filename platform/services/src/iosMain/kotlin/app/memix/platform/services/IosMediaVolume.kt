package app.memix.platform.services

import app.memix.core.domain.sound.MediaVolume
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.outputVolume

/**
 * The volume previews play at: `AVAudioSession.outputVolume`, read each time a preview starts (the domain asks once per app session, so no observer is
 * needed to keep a copy fresh). It follows the volume buttons, not the ring/silent switch, like Android's music stream. Main thread.
 */
internal class IosMediaVolume : MediaVolume {
    override fun isSilent(): Boolean = AVAudioSession.sharedInstance().outputVolume == 0f
}
