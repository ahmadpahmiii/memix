package app.memix.core.domain.hub

import app.memix.core.domain.Analytics
import app.memix.core.domain.AnalyticsEvent
import app.memix.core.domain.AppError
import app.memix.core.domain.DeviceRegion
import app.memix.core.domain.Outcome
import app.memix.core.domain.account.Accounts
import app.memix.core.domain.community.HiddenItems
import app.memix.core.domain.drafts.AppFilePlaces
import app.memix.core.domain.media.CopyResult
import app.memix.core.domain.media.LeftoverMediaCleaner
import app.memix.core.domain.media.MediaFiles
import app.memix.core.domain.media.MediaPaths
import app.memix.core.domain.project.ProjectRepository
import app.memix.core.domain.share.ShareTarget
import app.memix.core.domain.share.SharedFile
import app.memix.core.domain.share.Sharer
import app.memix.core.domain.sound.DownloadFailure
import app.memix.core.domain.template.OpenTemplateInEditorUseCase
import app.memix.core.domain.template.QuickFill
import app.memix.core.domain.template.QuickFills
import app.memix.core.domain.template.QuickSlot
import app.memix.core.domain.template.TemplateAssets
import app.memix.core.domain.template.TemplateAssetsState
import app.memix.core.domain.template.TemplateFill
import app.memix.core.domain.template.TemplateFills
import app.memix.core.domain.template.quickSlots
import app.memix.core.model.catalog.LocalizedText
import app.memix.core.model.template.CaptionSlotSpec
import app.memix.core.model.template.Template
import app.memix.core.model.template.TemplateKind
import app.memix.core.model.template.TemplateSpec
import kotlin.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.map

/** The phone's own country setting, not the region the user picked for sounds: the hub opens where the law was checked. */
private fun DeviceRegion.country(): String? = regionCode()?.uppercase()?.takeIf { it.length == 2 }

/** Whether the hub is open where this phone is, as the phone remembers it; [refresh] asks the server. */
class HubOpenUseCase(private val hub: Hub, private val memory: HubMemory, private val deviceRegion: DeviceRegion) {
    operator fun invoke(): Flow<Boolean> = memory.observeOpen()

    suspend fun refresh() {
        val country = deviceRegion.country() ?: return memory.setOpen(false)
        val open = hub.isOpen(country)
        if (open is Outcome.Success) memory.setOpen(open.value)
    }
}

/**
 * Whether the user may react, comment, post and share a template (L-76), which opens in the year they turn 17: with only a year known, that is when everyone in it is 16. Looking
 * is for everyone.
 */
class HubAgeUseCase(private val memory: HubMemory, private val clock: Clock) {
    /** Null: not asked yet. */
    suspend fun mayTakePart(): Boolean? = observe().first()

    fun observe(): Flow<Boolean?> = memory.observeMayTakePartFrom().map { from -> from?.let { it <= thisYear() } }

    /** The answer to "What year were you born?"; null when [birthYear] can't be one. It never leaves the phone. */
    suspend fun answer(birthYear: Int): Boolean? {
        val year = thisYear()
        if (birthYear !in year - OLDEST..year) return null
        memory.setMayTakePartFrom(birthYear + FROM_AGE)
        return birthYear + FROM_AGE <= year
    }

    private fun thisYear(): Int = clock.now().toString().substringBefore('-').toInt()

    private companion object {
        const val FROM_AGE = 17
        const val OLDEST = 120
    }
}

/** The lists of the hub, without what this phone hid, reported or blocked. */
class BrowseHubUseCase(private val hub: Hub, private val memory: HubMemory, private val hidden: HiddenItems, private val analytics: Analytics) {
    /** English is there for everyone, next to the app's own [language]. */
    suspend fun feed(sort: HubSort, language: String): Outcome<HubFeed> = hub.feed(sort, listOf(language, ENGLISH).distinct())

    suspend fun post(id: String): Outcome<HubPost> = hub.post(id)

    /** Its versions and the memes that answer it. */
    suspend fun madeFrom(postId: String): Outcome<List<HubPost>> = hub.madeFrom(postId)

    /** What to leave out of every list: [isLeftOut] says it for one post. */
    fun observeLeftOut(): Flow<Set<String>> = hidden.observe()

    fun observeReactions(): Flow<Map<String, HubReaction>> = memory.observeReactions()

    suspend fun authorId(): String? = memory.authorId()

    fun opened() = analytics.log(AnalyticsEvent.HubOpen)

    fun viewed() = analytics.log(AnalyticsEvent.HubPostView)

    fun played() = analytics.log(AnalyticsEvent.HubVideoPlay)

    private companion object {
        const val ENGLISH = "en"
    }
}

fun HubPost.isLeftOut(hidden: Set<String>): Boolean = id in hidden || isBlocked(authorId, person, hidden)

// Somebody with a username is blocked with every phone they use.
private fun isBlocked(authorId: String, person: HubPerson?, hidden: Set<String>) = blockedAuthor(authorId) in hidden || (person != null && blockedAuthor(person.id) in hidden)

// Next to the hidden sounds and templates (L-71), so everything the user doesn't want to see is in one place.
private fun blockedAuthor(authorId: String) = "author:$authorId"

/** Reacting to a post, and getting it or its maker out of sight. */
class HubReactionsUseCase(private val hub: Hub, private val memory: HubMemory, private val hidden: HiddenItems, private val deviceRegion: DeviceRegion, private val analytics: Analytics) {
    /** The phone shows it at once; when the server doesn't take it, it is as before. Null takes the reaction back. */
    suspend fun react(postId: String, reaction: HubReaction?): Outcome<Unit> {
        val country = deviceRegion.country() ?: return Outcome.Failure(AppError.NotFound)
        val before = memory.observeReactions().first()[postId]
        memory.setReaction(postId, reaction)
        val result = hub.react(memory.key(), postId, reaction, country)
        if (result is Outcome.Failure) memory.setReaction(postId, before) else if (reaction != null) analytics.log(AnalyticsEvent.HubReact(reaction))
        return result
    }

    /** A reported post is gone from this phone whatever is decided about it. */
    suspend fun report(postId: String, reason: HubReportReason): Outcome<Unit> {
        val result = hub.report(memory.key(), postId, reason)
        if (result is Outcome.Success) {
            hidden.set(postId, hidden = true)
            analytics.log(AnalyticsEvent.HubReport(reason, isComment = false))
        }
        return result
    }

    suspend fun hide(postId: String, hide: Boolean) = hidden.set(postId, hide)

    /** The username or photo of [person] is wrong, not what they posted. */
    suspend fun reportPerson(person: HubPerson): Outcome<Unit> {
        val result = hub.reportPerson(memory.key(), person.id)
        if (result is Outcome.Success) analytics.log(AnalyticsEvent.HubPersonReport)
        return result
    }

    suspend fun block(authorId: String, person: HubPerson?, block: Boolean) {
        hidden.set(blockedAuthor(authorId), block)
        if (person != null) hidden.set(blockedAuthor(person.id), block)
        if (block) analytics.log(AnalyticsEvent.HubBlock)
    }
}

/** What people say under a post, without what this phone hid, reported or blocked. */
class HubCommentsUseCase(
    private val hub: Hub,
    private val memory: HubMemory,
    private val hidden: HiddenItems,
    private val accounts: Accounts,
    private val deviceRegion: DeviceRegion,
    private val analytics: Analytics,
) {
    suspend fun on(postId: String): Outcome<List<HubComment>> = hub.commentsOn(postId)

    /** The made-up name the user is seen by while they have no username. */
    suspend fun name(): HubName = memory.name()

    /** Whoever is signed in and chose a username comments under it. */
    fun observePerson(): Flow<HubPerson?> = accounts.observe().map { it?.profile?.person }

    suspend fun send(postId: String, text: HubCommentText, language: String): HubCommentResult {
        val country = deviceRegion.country() ?: return HubCommentResult.Failed
        val result = hub.comment(memory.key(), postId, text, memory.name(), language, country)
        if (result is HubCommentResult.Sent) analytics.log(AnalyticsEvent.HubComment(isReady = text is HubCommentText.Ready))
        return result
    }

    /** Like a reported post, it is gone from this phone whatever is decided. */
    suspend fun report(commentId: String, reason: HubReportReason): Outcome<Unit> {
        val result = hub.reportComment(memory.key(), commentId, reason)
        if (result is Outcome.Success) {
            hide(commentId, hide = true)
            analytics.log(AnalyticsEvent.HubReport(reason, isComment = true))
        }
        return result
    }

    suspend fun hide(commentId: String, hide: Boolean) = hidden.set("$HIDDEN_COMMENT$commentId", hide)

    suspend fun delete(commentId: String): Outcome<Unit> = hub.deleteComment(memory.key(), commentId)
}

fun HubComment.isLeftOut(hidden: Set<String>): Boolean = "$HIDDEN_COMMENT$id" in hidden || isBlocked(authorId, person, hidden)

private const val HIDDEN_COMMENT = "comment:"

/** The meme the user is about to answer with one of their own, from "Answer with a meme" until it is posted. Kept while the app runs: the form shows it, with a switch. */
class HubAnswering(private val analytics: Analytics) {
    var post: HubPost? = null
        private set

    fun start(post: HubPost) {
        this.post = post
        analytics.log(AnalyticsEvent.HubAnswerStart)
    }

    fun posted() {
        post = null
    }
}

sealed interface HubVersion {
    /** The new draft is saved; its editor opens on typing the first words. */
    data class Opened(val projectId: String) : HubVersion

    data object Offline : HubVersion

    data object NoSpace : HubVersion

    /** The post is gone, or its picture can't be read. */
    data object Failed : HubVersion
}

/**
 * "Make my version": the post's picture without its words becomes a new photo draft, with the words in their places and look, ready to be typed over. Built as a community
 * template is (L-27); the picture's origin names the post, so posting the new meme can say what it is a version of ([hubParentId]).
 */
class MakeHubVersionUseCase(
    private val hub: Hub,
    private val assets: TemplateAssets,
    private val fills: TemplateFills,
    private val openTemplate: OpenTemplateInEditorUseCase,
    private val repository: ProjectRepository,
    private val quickFills: QuickFills,
    private val analytics: Analytics,
) {
    suspend operator fun invoke(postId: String): HubVersion {
        analytics.log(AnalyticsEvent.HubVersionStart)
        val recipe = when (val read = hub.recipeOf(postId)) {
            is Outcome.Success -> read.value
            is Outcome.Failure -> return if (read.error == AppError.Offline) HubVersion.Offline else HubVersion.Failed
        }
        val slots = recipe.spec.captionSlots.take(MAX_WORDS_PLACES).map { it.withinReason() }
        val template = Template(
            id = "$TEMPLATE_PREFIX$postId", kind = TemplateKind.PHOTO_TEMPLATE, title = LocalizedText(emptyMap()), categoryId = "", posterPath = null, previewPath = "",
            // Only the places of the words: the rest of a stranger's recipe is nothing this app asked for.
            assetPaths = listOf(recipe.picturePath), spec = TemplateSpec(version = 1, captionSlots = slots), licenseType = "", sourceUrl = "", credit = null,
        )
        when (val state = assets.prepare(template).last()) {
            is TemplateAssetsState.Failed -> return when (state.reason) {
                DownloadFailure.NETWORK -> HubVersion.Offline
                DownloadFailure.STORAGE_FULL -> HubVersion.NoSpace
                else -> HubVersion.Failed
            }
            else -> Unit
        }
        val fill = TemplateFill(fills.of(template.id).projectId, captions = slots.associate { it.id to it.sampleFor(ENGLISH) })
        val projectId = when (val opened = openTemplate(template, fill)) {
            is Outcome.Success -> opened.value.projectId
            is Outcome.Failure -> return if (opened.error == AppError.StorageFull) HubVersion.NoSpace else HubVersion.Failed
        }
        val words = (repository.get(projectId) as? Outcome.Success)?.value?.quickSlots().orEmpty().filterIsInstance<QuickSlot.Words>()
        if (words.isNotEmpty()) quickFills.put(projectId, QuickFill(words, typesAtOnce = true))
        return HubVersion.Opened(projectId)
    }

    private fun CaptionSlotSpec.withinReason() = copy(
        centerX = centerX.within(0f, 1f, 0.5f),
        centerY = centerY.within(0f, 1f, 0.5f),
        scale = scale.within(MIN_SCALE, MAX_SCALE, 1f),
        rotation = rotation.within(-FULL_TURN, FULL_TURN, 0f),
    )

    private fun Float.within(min: Float, max: Float, otherwise: Float) = if (isFinite()) coerceIn(min, max) else otherwise

    private companion object {
        const val ENGLISH = "en"
        const val MAX_WORDS_PLACES = 8
        const val MIN_SCALE = 0.05f
        const val MAX_SCALE = 10f
        const val FULL_TURN = 360f
    }
}

/** What the ids of the templates built from hub posts start with; saved in drafts as the picture's origin (`template/hub/<post id>`): never rename it. */
internal const val TEMPLATE_PREFIX = "hub/"

/** Hands the post's picture or video to the phone's share sheet. */
class ShareHubPostUseCase(private val hub: Hub, private val mediaFiles: MediaFiles, private val places: AppFilePlaces, private val sharer: Sharer, private val leftoverCleaner: LeftoverMediaCleaner) {
    suspend operator fun invoke(post: HubPost, shareSheetTitle: String): Outcome<Unit> {
        val file = when (val fetched = hub.fileOf(post)) {
            is Outcome.Success -> fetched.value
            is Outcome.Failure -> return fetched
        }
        // The folder other apps may read; the next thing shared, or the next start's cleaner, empties it.
        leftoverCleaner.awaitDone()
        mediaFiles.deleteFolder(MediaPaths.OUTBOX)
        val path = "${MediaPaths.OUTBOX}/memix-${post.id.take(SHORT_ID)}.${if (post.isVideo) "mp4" else "jpg"}"
        return when (mediaFiles.write(file, path)) {
            CopyResult.STORAGE_FULL -> Outcome.Failure(AppError.StorageFull)
            CopyResult.UNREADABLE -> Outcome.Failure(AppError.NotFound)
            CopyResult.COPIED -> if (sharer.open(ShareTarget.MORE, SharedFile(places.forOthers(path), if (post.isVideo) "video/mp4" else "image/jpeg"), shareSheetTitle)) Outcome.Success(Unit) else Outcome.Failure(AppError.NotFound)
        }
    }

    private companion object {
        const val SHORT_ID = 8
    }
}

/** Who this phone is, as its own memes and comments say. */
internal fun MyHub.authorId(): String? = posts.firstOrNull()?.post?.authorId ?: comments.firstOrNull()?.comment?.authorId

/** My memes: what this phone posted, what became of it, and taking it back. */
class MyHubPostsUseCase(private val hub: Hub, private val memory: HubMemory) {
    suspend fun all(): Outcome<MyHub> {
        val key = memory.keyOrNull() ?: return Outcome.Success(MyHub(emptyList(), emptyList()))
        val mine = hub.mine(key)
        if (mine is Outcome.Success) mine.value.authorId()?.let { memory.setAuthorId(it) }
        return mine
    }

    /** Whether there may be anything to delete. */
    suspend fun hasAny(): Boolean = memory.keyOrNull() != null

    suspend fun allowVersions(postId: String, allow: Boolean): Outcome<Unit> = withKey { hub.allowVersions(it, postId, allow) }

    suspend fun delete(postId: String): Outcome<Unit> = withKey { hub.delete(it, postId) }

    suspend fun deleteComment(commentId: String): Outcome<Unit> = withKey { hub.deleteComment(it, commentId) }

    suspend fun deleteEverything(): Outcome<Unit> {
        val result = withKey { hub.deleteEverything(it) }
        if (result is Outcome.Success) memory.forgetPerson()
        return result
    }

    private suspend fun withKey(call: suspend (String) -> Outcome<Unit>): Outcome<Unit> = memory.keyOrNull()?.let { call(it) } ?: Outcome.Success(Unit)
}
