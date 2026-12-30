package app.memix.feature.hub

import androidx.compose.runtime.Immutable
import app.memix.core.domain.drafts.DescribeEditTimeUseCase
import app.memix.core.domain.drafts.EditedTime
import app.memix.core.domain.hub.HubPost

/** A post as a card shows it. [laughs] already counts the user's own. */
@Immutable
data class HubPostUi(val post: HubPost, val laughed: Boolean, val laughs: Int, val isMine: Boolean, val time: EditedTime)

/** Turns posts into cards. [laughedBefore] is what the user had laughed at when the posts were read, so the server's count and the user's own taps add up. */
internal class HubPostCards(private val describeTime: DescribeEditTimeUseCase) {
    fun of(posts: List<HubPost>, laughedBefore: Set<String>, laughed: Set<String>, authorId: String?): List<HubPostUi> {
        val now = describeTime.nowEpochUs()
        return posts.map { post ->
            val laughs = post.id in laughed
            HubPostUi(
                post,
                laughed = laughs,
                laughs = (post.laughs + laughs.asOne() - (post.id in laughedBefore).asOne()).coerceAtLeast(laughs.asOne()),
                isMine = post.authorId == authorId,
                time = describeTime(post.postedAtMs * MICROS_PER_MILLI, now),
            )
        }
    }

    private fun Boolean.asOne() = if (this) 1 else 0

    private companion object {
        const val MICROS_PER_MILLI = 1_000L
    }
}
