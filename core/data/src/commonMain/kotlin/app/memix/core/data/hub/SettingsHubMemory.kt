package app.memix.core.data.hub

import app.memix.core.domain.hub.HubMemory
import app.memix.core.domain.hub.HubName
import com.russhwolf.settings.Settings
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** [HubMemory] in the app's key-value settings (L-73). Storage is read and written on [ioDispatcher], one call after the other. */
internal class SettingsHubMemory(private val settings: Settings, private val ioDispatcher: CoroutineDispatcher) : HubMemory {
    // Null until storage was read once.
    private val open = MutableStateFlow<Boolean?>(null)
    private val laughs = MutableStateFlow<Set<String>?>(null)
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

    override suspend fun mayTakePartFrom(): Int? = stored { getIntOrNull(FROM_YEAR) }

    override suspend fun setMayTakePartFrom(year: Int) = stored { putInt(FROM_YEAR, year) }

    override fun observeLaughs(): Flow<Set<String>> = flow {
        stored { loadLaughs() }
        emitAll(laughs.filterNotNull())
    }

    override suspend fun setLaughs(postId: String, laughs: Boolean) = stored {
        // The newest ones: an old post is no longer in any list.
        val next = (if (laughs) loadLaughs() - postId + postId else loadLaughs() - postId).toList().takeLast(MAX_LAUGHS).toSet()
        this@SettingsHubMemory.laughs.value = next
        putString(LAUGHS, next.joinToString(SEPARATOR))
    }

    override suspend fun forgetPerson() = stored {
        listOf(KEY, AUTHOR, NAME, LAUGHS).forEach { remove(it) }
        laughs.value = emptySet()
    }

    private fun Settings.loadLaughs(): Set<String> =
        laughs.value ?: getString(LAUGHS, "").split(SEPARATOR).filterTo(LinkedHashSet()) { it.isNotEmpty() }.also { laughs.value = it }

    private suspend fun <T> stored(block: Settings.() -> T): T = lock.withLock { withContext(ioDispatcher) { settings.block() } }

    // Saved on phones: never rename them.
    private companion object {
        const val OPEN = "hub.open"
        const val KEY = "hub.key"
        const val AUTHOR = "hub.author"
        const val NAME = "hub.name"
        const val FROM_YEAR = "hub.mayTakePartFrom"
        const val LAUGHS = "hub.laughs"
        const val SEPARATOR = " "
        const val MAX_LAUGHS = 2_000
    }
}
