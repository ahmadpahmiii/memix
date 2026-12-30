package app.memix.core.domain.hub

import app.memix.core.domain.Outcome
import app.memix.core.domain.community.CommunityShareResult
import app.memix.core.model.template.TemplateSpec
import kotlin.random.Random
import kotlinx.coroutines.flow.Flow

/*
 * The meme hub (L-73, spec docs/ux/specs/L-73-meme-hub.md): photo memes people chose to post, which others laugh at and make their own version of. The owner looks at
 * each one before anyone else can see it. Nobody signs in: a phone makes a random number the first time its user posts or laughs, and that number is the person.
 */

/** The version of the sharing statement the person agrees to. New words, new number, here and in supabase/functions/hub. */
const val HUB_TERMS_VERSION = 1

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
    /** The meme this is a version of, when it is still there. */
    val parentId: String?,
    val parentName: HubName?,
    val laughs: Int,
    val versions: Int,
    val postedAtMs: Long,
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
    /** The post this meme is a version of. */
    val parentId: String?,
)

/** Where the hub is. Implemented in :core:data. [key] is the number of [HubMemory.key]. */
interface Hub {
    /** Whether the owner opened the hub in [country] (two letters). */
    suspend fun isOpen(country: String): Outcome<Boolean>

    /** The first [HUB_FEED_SIZE] posts in [languages]. */
    suspend fun feed(sort: HubSort, languages: List<String>): Outcome<HubFeed>

    suspend fun post(id: String): Outcome<HubPost>

    /** The newest versions of [postId]. */
    suspend fun versionsOf(postId: String): Outcome<List<HubPost>>

    /** Where the words of [postId] go, and the file key of its picture without them (or with them, when it has none that can change). */
    suspend fun recipeOf(postId: String): Outcome<HubRecipe>

    /** The file of the post's picture. */
    suspend fun pictureOf(post: HubPost): Outcome<ByteArray>

    suspend fun laugh(key: String, postId: String, laughs: Boolean, country: String): Outcome<Unit>

    suspend fun report(key: String, postId: String, reason: HubReportReason): Outcome<Unit>

    suspend fun send(key: String, meme: HubPostToSend, name: HubName, language: String, country: String, allowsVersions: Boolean): CommunityShareResult

    suspend fun mine(key: String): Outcome<List<MyHubPost>>

    suspend fun allowVersions(key: String, postId: String, allow: Boolean): Outcome<Unit>

    suspend fun delete(key: String, postId: String): Outcome<Unit>

    /** Deletes every post, every laugh and the number itself. */
    suspend fun deleteEverything(key: String): Outcome<Unit>
}

class HubRecipe(val spec: TemplateSpec, val picturePath: String)

/** What this phone remembers of the hub. It stays on the phone. Implemented in :core:data; main-safe. */
interface HubMemory {
    /** Whether the hub was open here when the server was last asked. */
    fun observeOpen(): Flow<Boolean>

    suspend fun setOpen(open: Boolean)

    /** The number this phone posts and laughs with, made at the first call. */
    suspend fun key(): String

    /** The number, or null when nobody posted or laughed yet. */
    suspend fun keyOrNull(): String?

    /** Who this phone is among [HubPost.authorId]s, once its own posts were read. */
    suspend fun authorId(): String?

    suspend fun setAuthorId(id: String)

    suspend fun name(): HubName

    suspend fun setName(name: HubName)

    /** The first year in which the user may laugh and post; null when they weren't asked yet. */
    suspend fun mayTakePartFrom(): Int?

    suspend fun setMayTakePartFrom(year: Int)

    fun observeLaughs(): Flow<Set<String>>

    suspend fun setLaughs(postId: String, laughs: Boolean)

    /** Forgets the number, the name and the laughs; the year stays, so nobody is asked until the answer fits. */
    suspend fun forgetPerson()
}

/** A list ends: a small feed that ends is finished, one that repeats is dead. */
const val HUB_FEED_SIZE = 40
