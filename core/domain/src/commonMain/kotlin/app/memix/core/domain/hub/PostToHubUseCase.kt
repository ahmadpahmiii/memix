package app.memix.core.domain.hub

import app.memix.core.domain.Analytics
import app.memix.core.domain.AnalyticsEvent
import app.memix.core.domain.DeviceRegion
import app.memix.core.domain.Logger
import app.memix.core.domain.Outcome
import app.memix.core.domain.community.CommunityShareResult
import app.memix.core.domain.community.MAX_ITEMS
import app.memix.core.domain.community.withLayers
import app.memix.core.domain.community.wordsSlot
import app.memix.core.domain.media.withMediaCopyPaths
import app.memix.core.domain.photo.ScenePictureBaker
import app.memix.core.domain.project.ProjectRepository
import app.memix.core.domain.project.layers
import app.memix.core.domain.text.PrepareCaptionsUseCase
import app.memix.core.model.project.BubbleLayer
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.PhotoExportCatalog
import app.memix.core.model.project.Project
import app.memix.core.model.project.ProjectType
import app.memix.core.model.project.TextLayer
import app.memix.core.model.template.TemplateSpec
import kotlin.coroutines.cancellation.CancellationException

sealed interface MadeHubPost {
    class Made(val meme: HubPostToSend) : MadeHubPost

    /** It holds a picture from the web search or a GIF of the GIF service: showing it to everyone isn't ours or the user's to decide. */
    data object FromTheWeb : MadeHubPost

    data object Failed : MadeHubPost
}

/** Post to Memix: draws a saved photo meme as others will see it, and sends it to the owner once the person agreed. The meme itself is never changed. */
class PostToHubUseCase(
    private val hub: Hub,
    private val memory: HubMemory,
    private val repository: ProjectRepository,
    private val baker: ScenePictureBaker,
    private val prepareCaptions: PrepareCaptionsUseCase,
    private val deviceRegion: DeviceRegion,
    private val analytics: Analytics,
    private val logger: Logger,
) {
    suspend fun name(): HubName = memory.name()

    suspend fun make(projectId: String): MadeHubPost {
        val meme = (repository.get(projectId) as? Outcome.Success)?.value?.takeIf { it.type == ProjectType.PHOTO } ?: return MadeHubPost.Failed
        if (meme.isFromTheWeb()) return MadeHubPost.FromTheWeb
        return try {
            prepareCaptions()
            draw(meme)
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

    private suspend fun bake(scene: Project): ByteArray? = SIDES.firstNotNullOfOrNull { side ->
        baker.bake(scene, PhotoExportCatalog.outputSize(scene.canvas, side))?.jpegBytes?.takeIf { it.size <= MAX_PICTURE_BYTES }
    }

    /** Without [allowsVersions] only the finished picture goes out. */
    suspend fun send(meme: HubPostToSend, name: HubName, language: String, allowsVersions: Boolean): CommunityShareResult {
        val country = deviceRegion.regionCode()?.uppercase() ?: return CommunityShareResult.FAILED
        memory.setName(name)
        val sent = if (allowsVersions) meme else HubPostToSend(meme.pictureJpeg, baseJpeg = null, spec = null, meme.words, meme.parentId)
        val result = hub.send(memory.key(), sent, name, language, country, allowsVersions)
        if (result == CommunityShareResult.SENT) {
            analytics.log(AnalyticsEvent.HubPostSubmit(isVersion = meme.parentId != null))
            // So the user's own memes in the feed are known as theirs.
            if (memory.authorId() == null) (hub.mine(memory.key()) as? Outcome.Success)?.value?.firstOrNull()?.let { memory.setAuthorId(it.post.authorId) }
        }
        return result
    }

    private companion object {
        const val TAG = "PostToHub"

        // The server refuses more (supabase/functions/hub).
        const val MAX_PICTURE_BYTES = 1_400_000
        val SIDES = listOf(1080, 720)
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
