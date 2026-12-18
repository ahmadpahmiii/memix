package app.memix.platform.services

import app.memix.core.domain.sound.MediaVolume
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.outputVolume
import platform.AVFAudio.setActive

/**
 * The volume previews play at: `AVAudioSession.outputVolume`, read each time a preview starts (the domain asks once per app session, so no observer is
 * needed to keep a copy fresh), after making the session active so the value is not stale. It follows the volume buttons, not the ring/silent switch, like Android's music stream. Main thread.
 */
@OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
internal class IosMediaVolume : MediaVolume {
    override fun isSilent(): Boolean {
        // The value is only live once the session has a category and is active; the playback category is the one previews use (P7-06a owns the editor's session).
        val session = AVAudioSession.sharedInstance()
        session.setCategory(AVAudioSessionCategoryPlayback, error = null)
        session.setActive(true, error = null)
        return session.outputVolume == 0f
    }
}
