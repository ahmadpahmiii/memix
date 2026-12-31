package app.memix.core.domain.hub

import app.memix.core.domain.Analytics
import app.memix.core.domain.AnalyticsEvent
import app.memix.core.domain.DeviceRegion
import app.memix.core.domain.Logger
import app.memix.core.domain.Outcome
import app.memix.core.domain.account.Accounts
import app.memix.core.domain.community.CommunityShareResult
import app.memix.core.domain.community.MAX_ITEMS
import app.memix.core.domain.community.withLayers
import app.memix.core.domain.community.wordsSlot
import app.memix.core.domain.media.withMediaCopyPaths
import app.memix.core.domain.photo.ScenePictureBaker
import app.memix.core.domain.project.ProjectRepository
import app.memix.core.domain.project.captions
import app.memix.core.domain.project.layers
import app.memix.core.domain.project.videoLengthUs
import app.memix.core.domain.text.PrepareCaptionsUseCase
import app.memix.core.domain.video.ExportChoice
import app.memix.core.domain.video.ExportDestination
import app.memix.core.domain.video.ExportOutcome
import app.memix.core.domain.video.ExportResolution
import app.memix.core.domain.video.ExportSettings
import app.memix.core.domain.video.VideoEngine
import app.memix.core.model.project.BubbleLayer
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.PhotoExportCatalog
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.Project
import app.memix.core.model.project.ProjectType
import app.memix.core.model.project.TextLayer
import app.memix.core.model.template.TemplateSpec
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

sealed interface MadeHubPost {
    class Made(val meme: HubPostToSend) : MadeHubPost

    /** It holds a picture from the web search or a GIF of the GIF service: showing it to everyone isn't ours or the user's to decide. */
    data object FromTheWeb : MadeHubPost

    /** A video longer than [PostToHubUseCase.MAX_VIDEO_SECONDS]. */
    data object TooLong : MadeHubPost

    data object Failed : MadeHubPost
}

/** Post to Memix: draws a saved photo meme, or renders a saved video meme, as others will see it, and sends it to the owner once the person agreed. The meme itself is never changed. */
class PostToHubUseCase(
    private val hub: Hub,
    private val memory: HubMemory,
    private val accounts: Accounts,
    private val repository: ProjectRepository,
    private val baker: ScenePictureBaker,
    private val videoEngine: VideoEngine,
    private val answering: HubAnswering,
    private val prepareCaptions: PrepareCaptionsUseCase,
    private val deviceRegion: DeviceRegion,
    private val analytics: Analytics,
    private val logger: Logger,
) {
    /** Whoever posts is signed in and chose a username (L-76, L-77). */
    suspend fun person(): HubPerson? = accounts.observe().first()?.profile?.person

    /** The meme this one would answer ("Answer with a meme"); null when it answers none, or is a version of one, which says more. */
    fun answers(meme: HubPostToSend): HubPost? = answering.post?.takeIf { meme.parentId == null }

    /** [onProgress] gets 0 to 1 while a video is rendered. */
    suspend fun make(projectId: String, onProgress: (Float) -> Unit): MadeHubPost {
        val meme = (repository.get(projectId) as? Outcome.Success)?.value ?: return MadeHubPost.Failed
        if (meme.isFromTheWeb()) return MadeHubPost.FromTheWeb
        if (meme.videoLengthUs() > MAX_VIDEO_SECONDS * MICROS_PER_SECOND) return MadeHubPost.TooLong
        return try {
            prepareCaptions()
            if (meme.type == ProjectType.VIDEO) render(meme, onProgress) else draw(meme)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "The meme couldn't be drawn", e)
            MadeHubPost.Failed
        }
    }

    // New pictures, which so carry nothing a photo file can say (place, time, phone).
    private suspend fun draw(meme: Project): MadeHubPost {
        val picture = bake(meme) ?: return MadeHubPost.Failed
        val shown = meme.layers().filterNot { it.hidden }
        val changeable = shown.filterIsInstance<TextLayer>().filter { it.opacity >= 1f && it.text.isNotBlank() }.takeLast(MAX_ITEMS)
        val words = shown.sortedBy { it.transform.centerY }.mapNotNull { (it as? TextLayer)?.text ?: (it as? BubbleLayer)?.text }.filter { it.isNotBlank() }
        val base = if (changeable.isEmpty()) null else bake(meme.withLayers(shown.filterNot { it in changeable })) ?: return MadeHubPost.Failed
        val spec = if (changeable.isEmpty()) null else TemplateSpec(version = 1, captionSlots = changeable.mapIndexed { index, layer -> wordsSlot(index, layer.text, layer.style, layer.transform) })
        return MadeHubPost.Made(HubPostToSend(picture, base, spec, words.joinToString("\n"), meme.hubParentId()))
    }

    // Small enough to send over a phone network and to watch over one; the file holds nothing of the originals but picture and sound.
    private suspend fun render(meme: Project, onProgress: (Float) -> Unit): MadeHubPost {
        val phone = videoEngine.exportCapabilities(PixelSize(meme.canvas.widthPx, meme.canvas.heightPx))
        val size = VIDEO_SIZES.firstNotNullOfOrNull { phone.optionFor(ExportChoice(it, ExportSettings.DEFAULT_FRAME_RATE)) } ?: return MadeHubPost.Failed
        val settings = ExportSettings(frameSize = size.frameSize, codec = size.codec, videoBitrateBps = VIDEO_BITRATE_BPS, destination = ExportDestination.APP_CACHE)
        val file = when (val made = videoEngine.export(meme, settings, onProgress)) {
            is ExportOutcome.Done -> made.video
            is ExportOutcome.Failed -> return MadeHubPost.Failed
        }
        var mp4: ByteArray? = null
        val poster = try {
            val source = MediaRef(MediaOrigin.CatalogItem(VIDEO_ORIGIN), MediaKind.VIDEO, cachedCopyPath = file.location)
            // Not the first one: many videos begin in the dark or before their words.
            videoEngine.openThumbnails().use { it.frame(source, file.durationUs / POSTER_AT, maxOf(size.frameSize.widthPx, size.frameSize.heightPx)) }
        } finally {
            withContext(NonCancellable) { mp4 = videoEngine.takeExport(file.location) }
        }
        val picture = (poster as? Outcome.Success)?.value?.jpegBytes?.takeIf { it.size <= MAX_PICTURE_BYTES } ?: return MadeHubPost.Failed
        val video = mp4?.takeIf { it.size <= MAX_VIDEO_BYTES } ?: return MadeHubPost.Failed
        val words = meme.captions().sortedBy { it.startUs }.map { it.text }.filter { it.isNotBlank() }.distinct()
        return MadeHubPost.Made(HubPostToSend(picture, baseJpeg = null, spec = null, words.joinToString("\n"), parentId = null, video = HubVideoToSend(video, file.durationUs / MICROS_PER_MILLI)))
    }

    private suspend fun bake(scene: Project): ByteArray? = SIDES.firstNotNullOfOrNull { side ->
        baker.bake(scene, PhotoExportCatalog.outputSize(scene.canvas, side))?.jpegBytes?.takeIf { it.size <= MAX_PICTURE_BYTES }
    }

    /** Without [allowsVersions] only the finished picture goes out, and a video never offers one. [answers]: it goes under the meme of [answers]. */
    suspend fun send(meme: HubPostToSend, language: String, allowsVersions: Boolean, answers: Boolean): CommunityShareResult {
        val country = deviceRegion.regionCode()?.uppercase() ?: return CommunityShareResult.FAILED
        val answered = answering.post?.id?.takeIf { answers && meme.parentId == null }
        val offers = allowsVersions && meme.video == null
        val sent = HubPostToSend(
            meme.pictureJpeg,
            baseJpeg = meme.baseJpeg.takeIf { offers },
            spec = meme.spec.takeIf { offers },
            meme.words,
            parentId = answered ?: meme.parentId,
            isAnswer = answered != null,
            meme.video,
        )
        val result = hub.send(memory.key(), sent, memory.name(), language, country, offers)
        if (result == CommunityShareResult.SENT) {
            answering.posted()
            analytics.log(AnalyticsEvent.HubPostSubmit(isVideo = meme.video != null, isVersion = meme.parentId != null, isAnswer = sent.isAnswer))
            // So the user's own memes in the feed are known as theirs.
            if (memory.authorId() == null) (hub.mine(memory.key()) as? Outcome.Success)?.value?.authorId()?.let { memory.setAuthorId(it) }
        }
        return result
    }

    companion object {
        const val MAX_VIDEO_SECONDS = 30L
        private const val TAG = "PostToHub"

        // The server refuses more (supabase/functions/hub).
        private const val MAX_PICTURE_BYTES = 1_400_000
        private const val MAX_VIDEO_BYTES = 8_000_000
        private val SIDES = listOf(1080, 720)
        private val VIDEO_SIZES = listOf(ExportResolution.P720, ExportResolution.P480)

        // 30 seconds of it and the sound stay under 8 MB, also when the encoder goes a little over.
        private const val VIDEO_BITRATE_BPS = 1_700_000
        private const val POSTER_AT = 3
        private const val VIDEO_ORIGIN = "hub-video"
        private const val MICROS_PER_SECOND = 1_000_000L
        private const val MICROS_PER_MILLI = 1_000L
    }
}

private fun Project.mediaOrigins(): List<String> = buildList {
    withMediaCopyPaths(rewriteOrigin = { origin -> origin.also { if (it is MediaOrigin.CatalogItem) add(it.itemId) } }) { it }
}

/** From the picture search (L-35) or the GIF service (L-34); the prefixes are the ones those two save. */
private fun Project.isFromTheWeb(): Boolean = mediaOrigins().any { it.startsWith("web-picture/") || it.startsWith("gifs-sticker/") }

/** The post this meme was started from with "Make my version" and still shows the picture of. */
private fun Project.hubParentId(): String? =
    mediaOrigins().firstOrNull { it.startsWith(HUB_ORIGIN) }?.removePrefix(HUB_ORIGIN)

private const val HUB_ORIGIN = "template/$TEMPLATE_PREFIX"
