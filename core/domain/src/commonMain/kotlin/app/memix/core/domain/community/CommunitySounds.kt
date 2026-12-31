package app.memix.core.domain.community

import app.memix.core.domain.Analytics
import app.memix.core.domain.AnalyticsEvent
import app.memix.core.domain.Outcome
import app.memix.core.domain.media.CopyResult
import app.memix.core.domain.media.MediaFiles
import app.memix.core.domain.mysound.MySound
import app.memix.core.domain.mysound.MySoundPaths
import app.memix.core.domain.sound.limitCharacters
import app.memix.core.domain.video.VideoEngine
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.MediaRef
import kotlin.uuid.Uuid
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** The catalog category of community sounds (L-22). The owner switches the whole feature on and off by listing it or not. */
const val COMMUNITY_CATEGORY_ID = "sound_community"

/** The longest sound that can be shared. The limits below are checked again by the server (supabase/functions/submit-sound). */
const val MAX_COMMUNITY_SOUND_DURATION_US = 30_000_000L
const val MAX_COMMUNITY_TITLE_CHARACTERS = 60

/** The side of the square picture, in pixels. */
const val COMMUNITY_PICTURE_PX = 192

/** The version of the sharing statement the person agrees to (docs/ux/specs/L-22-community-sounds.md). New words, new number, here and on the server. */
const val COMMUNITY_TERMS_VERSION = 1

/** What the person chose as the sound's picture; [code] is `sound_submit.picture`. */
enum class SharedPicture(val code: String) { TITLE("title"), PHOTO("photo"), DRAWING("drawing") }

/** How sending a sound (L-22), a template (L-27), a sticker (L-33) or a hub post (L-73) ended. [SIGN_IN]: a template or a post, and nobody is signed in (any more) (L-76). */
enum class CommunityShareResult { SENT, OFFLINE, LIMIT, SIGN_IN, FAILED }

/** One sound on its way to the owner's inbox. It holds nothing about the person. */
class SoundToShare(val audio: ByteArray, val picturePng: ByteArray, val title: String, val language: String)

/** Where people send sounds for others. Implemented in :core:data. Nothing is queued: a sound that can't be sent is sent again by the person. */
interface CommunitySounds {
    suspend fun send(sound: SoundToShare): CommunityShareResult
}

/** The title as typed so far, cut to what the server takes: the field shows what is sent. */
fun limitCommunityTitle(text: String): String = limitCharacters(text, MAX_COMMUNITY_TITLE_CHARACTERS)

/** Offers one of the user's own sounds to everyone (L-22). The owner listens to it before anyone else can see it. */
class ShareSoundUseCase(private val files: MediaFiles, private val community: CommunitySounds, private val analytics: Analytics) {
    suspend operator fun invoke(sound: MySound, title: String, picturePng: ByteArray, picture: SharedPicture, language: String): CommunityShareResult {
        if (sound.durationUs > MAX_COMMUNITY_SOUND_DURATION_US) return CommunityShareResult.FAILED
        val audio = files.read(sound.path) ?: return CommunityShareResult.FAILED
        val result = community.send(SoundToShare(audio, picturePng, limitCommunityTitle(title.trim()).trim(), language))
        if (result == CommunityShareResult.SENT) analytics.log(AnalyticsEvent.SoundSubmitted(picture))
        return result
    }
}

/**
 * A picked photo as a small square picture, for a sound (L-22) or a person in the hub (L-77), or null when it can't be read. Made new from its pixels, so nothing the photo file says
 * (place, time, phone) goes with it.
 */
class ReadSquarePictureUseCase(private val files: MediaFiles, private val videoEngine: VideoEngine) {
    suspend operator fun invoke(origin: MediaOrigin, sidePx: Int = COMMUNITY_PICTURE_PX): ByteArray? {
        // In My sounds' folder, whose cleaner deletes anything left there by a stopped app.
        val copy = "${MySoundPaths.FOLDER}/${Uuid.random()}.picture"
        try {
            if (files.copy(origin, copy) {} != CopyResult.COPIED) return null
            val picture = videoEngine.openThumbnails().use { it.thumbnail(MediaRef(origin, MediaKind.IMAGE, cachedCopyPath = copy), timeUs = 0, sizePx = sidePx) }
            return (picture as? Outcome.Success)?.value?.jpegBytes
        } finally {
            withContext(NonCancellable) { files.delete(listOf(copy)) }
        }
    }
}
