package app.memix.feature.hub

import androidx.compose.runtime.Immutable
import app.memix.core.domain.drafts.DescribeEditTimeUseCase
import app.memix.core.domain.drafts.EditedTime
import app.memix.core.domain.hub.HubPost
import app.memix.core.domain.hub.HubReaction

/** A post as a card shows it. [reactions] already counts the user's own, [reaction]. */
@Immutable
data class HubPostUi(val post: HubPost, val reaction: HubReaction?, val reactions: Map<HubReaction, Int>, val isMine: Boolean, val time: EditedTime) {
    val reactionCount: Int get() = reactions.values.sum()
}

/** Turns posts into cards. The reactions "before" are the user's own when the posts were read, so the server's count and the user's taps since then add up. */
internal class HubPostCards(private val describeTime: DescribeEditTimeUseCase) {
    fun of(posts: List<HubPost>, reactedBefore: Map<String, HubReaction>, reacted: Map<String, HubReaction>, authorId: String?): List<HubPostUi> {
        val now = describeTime.nowEpochUs()
        return posts.map { post ->
            val mine = reacted[post.id]
            HubPostUi(
                post,
                reaction = mine,
                reactions = HubReaction.entries.associateWith { kind ->
                    val isMine = (mine == kind).asOne()
                    ((post.reactions[kind] ?: 0) + isMine - (reactedBefore[post.id] == kind).asOne()).coerceAtLeast(isMine)
                },
                isMine = post.authorId == authorId,
                time = describeTime(post.postedAtMs * MICROS_PER_MILLI, now),
            )
        }
    }

    fun nowMs(): Long = describeTime.nowEpochUs() / MICROS_PER_MILLI

    fun timeOf(epochMs: Long): EditedTime = describeTime(epochMs * MICROS_PER_MILLI, describeTime.nowEpochUs())

    private fun Boolean.asOne() = if (this) 1 else 0

    private companion object {
        const val MICROS_PER_MILLI = 1_000L
    }
}
