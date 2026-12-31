package app.memix.feature.sounds

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import app.memix.core.domain.community.ReadSquarePictureUseCase
import app.memix.core.domain.community.ShareSoundUseCase
import app.memix.core.domain.community.SharedPicture
import app.memix.core.domain.community.CommunityShareResult
import app.memix.core.domain.mysound.MySound
import app.memix.core.model.project.MediaOrigin
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.decodeToImageBitmap

/** What sharing a sound with everyone needs from the app, handed over together (a Koin factory) so ViewModel constructors stay readable. */
class SoundShareTools(val share: ShareSoundUseCase, val readPicture: ReadSquarePictureUseCase, val encodePng: suspend (ImageBitmap) -> ByteArray?)

/** The Share pane's form (spec L-22), cleared when the sheet closes. The name is the field's own. */
@Immutable
data class SoundShareUi(
    val picture: SharedPicture = SharedPicture.TITLE,
    /** Which starter drawing is chosen while [picture] is a drawing. */
    val drawing: Int = 0,
    /** The picked photo, square; null until there is one. */
    val photo: ImageBitmap? = null,
    val agreed: Boolean = false,
    val sending: Boolean = false,
    val message: SoundShareMessage? = null,
    /** Counts every message shown, so the same one twice in a row is announced again. */
    val messageCount: Int = 0,
)

enum class SoundShareMessage { NEEDS_NAME, NEEDS_CONSENT, PHOTO_FAILED, OFFLINE, LIMIT, FAILED }

/** Owns the Share pane's form and its one send. Main thread only. [onChanged] gets the form after every change; [onSent] says the server took the sound. */
internal class SoundShareController(
    private val scope: CoroutineScope,
    private val tools: SoundShareTools,
    private val onChanged: (SoundShareUi) -> Unit,
    private val onSent: () -> Unit,
) {
    private var form = SoundShareUi()
    private var job: Job? = null

    fun choose(picture: SharedPicture, drawing: Int = 0) {
        if (!form.sending) change(form.copy(picture = picture, drawing = drawing, message = null))
    }

    fun agree(agreed: Boolean) {
        if (!form.sending) change(form.copy(agreed = agreed, message = null))
    }

    /** The photo picker returned; null (nothing picked) changes nothing. */
    fun photoPicked(origin: MediaOrigin?) {
        if (origin == null || form.sending) return
        job?.cancel()
        job = scope.launch {
            val photo = try {
                tools.readPicture(origin)?.decodeToImageBitmap()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The engine wrote these bytes itself, so this is unexpected; the person can pick another photo.
                null
            }
            change(if (photo == null) form.says(SoundShareMessage.PHOTO_FAILED) else form.copy(photo = photo, picture = SharedPicture.PHOTO, message = null))
        }
    }

    /** Sends [sound] as [title] with [art], the picture exactly as the pane shows it. */
    fun send(sound: MySound, title: String, art: ImageBitmap, language: String) {
        if (form.sending) return
        if (title.isBlank()) return change(form.says(SoundShareMessage.NEEDS_NAME))
        if (!form.agreed) return change(form.says(SoundShareMessage.NEEDS_CONSENT))
        val picture = form.picture
        job?.cancel()
        change(form.copy(sending = true, message = null))
        job = scope.launch {
            val png = tools.encodePng(art)
            val result = if (png == null) CommunityShareResult.FAILED else tools.share(sound, title, png, picture, language)
            change(form.copy(sending = false))
            when (result) {
                CommunityShareResult.SENT -> onSent()
                CommunityShareResult.OFFLINE -> change(form.says(SoundShareMessage.OFFLINE))
                CommunityShareResult.LIMIT -> change(form.says(SoundShareMessage.LIMIT))
                // A sound needs no account (L-76), so the server never asks for one.
                CommunityShareResult.SIGN_IN, CommunityShareResult.FAILED -> change(form.says(SoundShareMessage.FAILED))
            }
        }
    }

    /** The sheet closed or the sound went out: the form empties, and a send still running is given up. */
    fun reset() {
        job?.cancel()
        job = null
        change(SoundShareUi())
    }

    private fun SoundShareUi.says(next: SoundShareMessage) = copy(message = next, messageCount = messageCount + 1)

    private fun change(next: SoundShareUi) {
        if (next == form) return
        form = next
        onChanged(next)
    }
}
