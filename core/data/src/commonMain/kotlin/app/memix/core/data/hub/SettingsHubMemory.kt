package app.memix.core.data.hub

import app.memix.core.domain.hub.HubMemory
import app.memix.core.domain.hub.HubName
import app.memix.core.domain.hub.HubReaction
import com.russhwolf.settings.Settings
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** [HubMemory] in the app's key-value settings (L-73). Storage is read and written on [ioDispatcher], one call after the other. */
internal class SettingsHubMemory(private val settings: Settings, private val ioDispatcher: CoroutineDispatcher) : HubMemory {
    // Null until storage was read once.
    private val open = MutableStateFlow<Boolean?>(null)
    private val reactions = MutableStateFlow<Map<String, HubReaction>?>(null)
    private val fromYear = MutableStateFlow(NOT_READ)
    private val lock = Mutex()

    override fun observeOpen(): Flow<Boolean> = flow {
        stored { if (open.value == null) open.value = getBoolean(OPEN, false) }
        emitAll(open.filterNotNull())
    }

    override suspend fun setOpen(open: Boolean) = stored {
        putBoolean(OPEN, open)
        this@SettingsHubMemory.open.value = open
    }

    // Two version 4 UUIDs come from the platform's secure random source: 244 random bits.
    override suspend fun key(): String = stored { getStringOrNull(KEY) ?: (Uuid.random().toHexString() + Uuid.random().toHexString()).also { putString(KEY, it) } }

    override suspend fun keyOrNull(): String? = stored { getStringOrNull(KEY) }

    override suspend fun authorId(): String? = stored { getStringOrNull(AUTHOR) }

    override suspend fun setAuthorId(id: String) = stored { putString(AUTHOR, id) }

    override suspend fun name(): HubName = stored { HubName.of(getStringOrNull(NAME) ?: HubName.random().code.also { putString(NAME, it) }) }

    override suspend fun setName(name: HubName) = stored { putString(NAME, name.code) }

    override fun observeMayTakePartFrom(): Flow<Int?> = flow {
        stored { if (fromYear.value == NOT_READ) fromYear.value = getInt(FROM_YEAR, NOT_ASKED) }
        emitAll(fromYear.map { year -> year.takeIf { it != NOT_ASKED } })
    }

    override suspend fun setMayTakePartFrom(year: Int) = stored {
        putInt(FROM_YEAR, year)
        fromYear.value = year
    }

    override fun observeReactions(): Flow<Map<String, HubReaction>> = flow {
        stored { loadReactions() }
        emitAll(reactions.filterNotNull())
    }

    override suspend fun setReaction(postId: String, reaction: HubReaction?) = stored {
        val others = loadReactions() - postId
        // The newest ones: an old post is no longer in any list.
        val next = (if (reaction == null) others else others + (postId to reaction)).entries.toList().takeLast(MAX_REACTIONS).associate { it.key to it.value }
        reactions.value = next
        putString(REACTIONS, next.entries.joinToString(SEPARATOR) { "${it.key}:${it.value.code}" })
    }

    override suspend fun forgetPerson() = stored {
        listOf(KEY, AUTHOR, NAME, REACTIONS).forEach { remove(it) }
        reactions.value = emptyMap()
    }

    // An id alone is from before there were four ways to react.
    private fun Settings.loadReactions(): Map<String, HubReaction> = reactions.value
        ?: getString(REACTIONS, "").split(SEPARATOR).filter { it.isNotEmpty() }
            .associate { saved -> saved.substringBefore(':') to (HubReaction.entries.firstOrNull { it.code == saved.substringAfter(':', "") } ?: HubReaction.LAUGH) }
            .also { reactions.value = it }

    private suspend fun <T> stored(block: Settings.() -> T): T = lock.withLock { withContext(ioDispatcher) { settings.block() } }

    // Saved on phones: never rename them.
    private companion object {
        const val OPEN = "hub.open"
        const val KEY = "hub.key"
        const val AUTHOR = "hub.author"
        const val NAME = "hub.name"
        const val FROM_YEAR = "hub.mayTakePartFrom"
        const val REACTIONS = "hub.laughs"
        const val SEPARATOR = " "
        const val MAX_REACTIONS = 2_000

        // Neither is a year; only NOT_ASKED can come out of storage.
        const val NOT_READ = -2
        const val NOT_ASKED = -1
    }
}
