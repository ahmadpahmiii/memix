package app.memix.core.domain.hub

import app.memix.core.domain.Outcome
import app.memix.core.domain.community.CommunityShareResult
import app.memix.core.model.template.TemplateSpec
import kotlin.random.Random
import kotlinx.coroutines.flow.Flow

/*
 * The meme hub (L-73 to L-75, specs docs/ux/specs/L-73-meme-hub.md and L-74-meme-hub-talk-and-video.md): photo and video memes people chose to post, which others react to,
 * comment on, answer with a meme and make their own version of. The owner looks at each meme and each written comment before anyone else can see it. A phone makes a random number the
 * first time its user reacts, comments or posts. Posting needs a Google account (L-76); whoever has one is seen by their username (L-77), everyone else by a made-up name.
 */

/** The version of the sharing statement the person agrees to. New words, new number, here and in supabase/functions/hub. */
const val HUB_TERMS_VERSION = 2

/** "Sleepy Capybara 42": places in the app's own lists of adjectives and animals, so every reader sees it in their own language, and a number. Never typed. */
data class HubName(val adjective: Int, val animal: Int, val number: Int) {
    val code: String get() = "$adjective-$animal-$number"

    companion object {
        /** How many adjectives and animals the lists have (hub_adjectives and hub_animals of :feature:hub). */
        const val ADJECTIVES = 12
        const val ANIMALS = 12

        fun random(): HubName = HubName(Random.nextInt(ADJECTIVES), Random.nextInt(ANIMALS), Random.nextInt(1, 100))

        /** The name with this [code]; a word this app doesn't have yet becomes one it has. */
        fun of(code: String): HubName {
            val parts = code.split('-').map { it.toIntOrNull() ?: 0 }
            return HubName(parts.getOrElse(0) { 0 }.mod(ADJECTIVES), parts.getOrElse(1) { 0 }.mod(ANIMALS), parts.getOrElse(2) { 0 })
        }
    }
}

/** What one tap says about a meme. One per person and meme; [code] is `hub_laughs.kind`. */
enum class HubReaction(val code: String) { LAUGH("laugh"), LOVE("love"), WOW("wow"), SAD("sad") }

/** The video of a video meme: loaded when somebody plays it. */
data class HubVideo(val url: String, val durationMs: Long)

/** A post everyone can see. */
data class HubPost(
    val id: String,
    /** Says which posts are by one person, and nothing else about them. */
    val authorId: String,
    val name: HubName,
    /** The words on the picture, for screen readers. */
    val words: String,
    val widthPx: Int,
    val heightPx: Int,
    val pictureUrl: String?,
    val allowsVersions: Boolean,
    val isVersion: Boolean,
    /** The meme this is a version of or an answer to, when it is still there. */
    val parentId: String?,
    val parentName: HubName?,
    /** How many people reacted in each way; a way nobody chose is left out. */
    val reactions: Map<HubReaction, Int>,
    val versions: Int,
    val postedAtMs: Long,
    val isAnswer: Boolean = false,
    val answers: Int = 0,
    val comments: Int = 0,
    /** A video meme, whose [pictureUrl] is a picture out of it; null for a photo meme. */
    val isVideo: Boolean = false,
    val video: HubVideo? = null,
    /** Null: a made-up name only. */
    val person: HubPerson? = null,
    val parentPerson: HubPerson? = null,
)

/** What somebody said under a meme: one of the app's ready-made replies ([ready], shown in each reader's language) or their own [words]; never both. */
data class HubComment(
    val id: String,
    val postId: String,
    val authorId: String,
    val name: HubName,
    val ready: Int?,
    val words: String?,
    val postedAtMs: Long,
    val person: HubPerson? = null,
)

/** One of this phone's own comments. */
data class MyHubComment(val comment: HubComment, val status: HubPostStatus, val refusal: HubRefusal?)

/** Everything this phone's user put on the hub. */
data class MyHub(val posts: List<MyHubPost>, val comments: List<MyHubComment>)

/** What a comment is made of before it is sent. */
sealed interface HubCommentText {
    /** Place [number] in the app's list (hub_replies of :feature:hub). */
    data class Ready(val number: Int) : HubCommentText

    data class Words(val text: String) : HubCommentText
}

sealed interface HubCommentResult {
    /** [id]: null when the server had it already and didn't say which. */
    data class Sent(val id: String?) : HubCommentResult

    data object Offline : HubCommentResult

    /** Enough for today, from this person or in all. */
    data object Limit : HubCommentResult

    data object Failed : HubCommentResult
}

/** How long a written comment may be, in characters as people count them. Also in supabase/functions/hub. */
const val HUB_COMMENT_LENGTH = 200

/** How many ready-made replies the app has; a post may hold one of a newer app, which is left out. */
const val HUB_READY_REPLIES = 12

/** Whether [words] tell how to reach someone outside the hub: a link, a mail address, a name on another app or a phone number. The same rule as CONTACT in supabase/functions/hub. */
fun hubCommentHasContact(words: String): Boolean = CONTACT.containsMatchIn(words)

private val CONTACT = Regex(
    """https?:|www\.|[\p{L}\p{N}-]\.(com|net|org|id|in|br|mx|me|io|co|ly|gg|app|xyz|link|site|shop|store|online|info)(?![\p{L}\p{N}])|@[\p{L}\p{N}_]|\d(?:[\s().+-]*\d){7,}""",
    RegexOption.IGNORE_CASE,
)

enum class HubSort { HOT, NEW, BEST }

enum class HubPostStatus { WAITING, LIVE, HIDDEN, REFUSED }

/** Why the owner said no; [code] is `hub_posts.reason`. */
enum class HubRefusal(val code: String) { RIGHTS("rights"), PERSON("person"), OFFENSIVE("offensive"), OTHER("other") }

/** One of this phone's own posts. Its picture is there only while it is [HubPostStatus.LIVE]. */
data class MyHubPost(val post: HubPost, val status: HubPostStatus, val refusal: HubRefusal?)

/** What a reporter says is wrong; [code] is `hub_reports.reason`. The first three hide the post for everyone at once. */
enum class HubReportReason(val code: String) { SEXUAL("sexual"), CHILD("child"), ME("me"), HATE("hate"), RIGHTS("rights"), OTHER("other") }

/** A list of the hub; [isSaved]: the phone is offline, and this is what it showed last. */
data class HubFeed(val posts: List<HubPost>, val isSaved: Boolean = false)

/** A finished meme as it is sent. It holds nothing about the person. */
class HubPostToSend(
    val pictureJpeg: ByteArray,
    /** The picture without its words and where they go; null when there are none, or when others may not make a version. */
    val baseJpeg: ByteArray?,
    val spec: TemplateSpec?,
    val words: String,
    /** The post this meme is a version of, or an answer to when [isAnswer]. */
    val parentId: String?,
    val isAnswer: Boolean = false,
    val video: HubVideoToSend? = null,
)

class HubVideoToSend(val mp4: ByteArray, val durationMs: Long)

/** Where the hub is. Implemented in :core:data. [key] is the number of [HubMemory.key]. */
interface Hub {
    /** Whether the owner opened the hub in [country] (two letters). */
    suspend fun isOpen(country: String): Outcome<Boolean>

    /** The first [HUB_FEED_SIZE] posts in [languages]. */
    suspend fun feed(sort: HubSort, languages: List<String>): Outcome<HubFeed>

    suspend fun post(id: String): Outcome<HubPost>

    /** The newest versions of [postId] and memes that answer it. */
    suspend fun madeFrom(postId: String): Outcome<List<HubPost>>

    /** The newest comments under [postId], newest first. */
    suspend fun commentsOn(postId: String): Outcome<List<HubComment>>

    /** Where the words of [postId] go, and the file key of its picture without them (or with them, when it has none that can change). */
    suspend fun recipeOf(postId: String): Outcome<HubRecipe>

    /** The file of the post's video, or of its picture. */
    suspend fun fileOf(post: HubPost): Outcome<ByteArray>

    /** Null takes the reaction back. */
    suspend fun react(key: String, postId: String, reaction: HubReaction?, country: String): Outcome<Unit>

    suspend fun comment(key: String, postId: String, text: HubCommentText, name: HubName, language: String, country: String): HubCommentResult

    suspend fun reportComment(key: String, commentId: String, reason: HubReportReason): Outcome<Unit>

    /** Somebody's username or photo. */
    suspend fun reportPerson(key: String, personId: String): Outcome<Unit>

    /** A comment of this person, or one under a meme of theirs. */
    suspend fun deleteComment(key: String, commentId: String): Outcome<Unit>

    suspend fun report(key: String, postId: String, reason: HubReportReason): Outcome<Unit>

    suspend fun send(key: String, meme: HubPostToSend, name: HubName, language: String, country: String, allowsVersions: Boolean): CommunityShareResult

    suspend fun mine(key: String): Outcome<MyHub>

    suspend fun allowVersions(key: String, postId: String, allow: Boolean): Outcome<Unit>

    suspend fun delete(key: String, postId: String): Outcome<Unit>

    /** Deletes every post, comment and reaction, and the number itself. */
    suspend fun deleteEverything(key: String): Outcome<Unit>
}

class HubRecipe(val spec: TemplateSpec, val picturePath: String)

/** What this phone remembers of the hub. It stays on the phone. Implemented in :core:data; main-safe. */
interface HubMemory {
    /** Whether the hub was open here when the server was last asked. */
    fun observeOpen(): Flow<Boolean>

    suspend fun setOpen(open: Boolean)

    /** The number this phone posts, comments and reacts with, made at the first call. */
    suspend fun key(): String

    /** The number, or null when nobody took part yet. */
    suspend fun keyOrNull(): String?

    /** Who this phone is among [HubPost.authorId]s, once its own posts were read. */
    suspend fun authorId(): String?

    suspend fun setAuthorId(id: String)

    suspend fun name(): HubName

    /** The first year in which the user may react, comment and post; null when they weren't asked yet. */
    fun observeMayTakePartFrom(): Flow<Int?>

    suspend fun setMayTakePartFrom(year: Int)

    /** What the user said about which post. */
    fun observeReactions(): Flow<Map<String, HubReaction>>

    suspend fun setReaction(postId: String, reaction: HubReaction?)

    /** Forgets the number, the name and the reactions; the year stays, so nobody is asked until the answer fits. */
    suspend fun forgetPerson()
}

/** A list ends: a small feed that ends is finished, one that repeats is dead. */
const val HUB_FEED_SIZE = 40
