package app.memix.core.domain.community

import kotlinx.coroutines.flow.Flow

/**
 * The ids of the sounds, templates and stickers other people shared that this phone leaves out of every list (L-71). It stays on the phone: nobody is told.
 * Implemented in :core:data.
 */
interface HiddenItems {
    fun observe(): Flow<Set<String>>

    suspend fun set(itemId: String, hidden: Boolean)
}

/** "Hide this sound" and "Hide this template", next to Report, and the way back. */
class HideCommunityItemUseCase(private val items: HiddenItems) {
    suspend operator fun invoke(itemId: String, hide: Boolean) = items.set(itemId, hide)

    fun observeHidden(): Flow<Set<String>> = items.observe()
}
