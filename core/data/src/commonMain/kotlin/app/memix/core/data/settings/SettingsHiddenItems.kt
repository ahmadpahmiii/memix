package app.memix.core.data.settings

import app.memix.core.domain.community.HiddenItems
import com.russhwolf.settings.Settings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * [HiddenItems] in the app's key-value settings (L-71). Storage is read and written on [ioDispatcher].
 * shortcut: one line of ids, fine for thousands; a table when people hide more than that.
 */
internal class SettingsHiddenItems(private val settings: Settings, private val ioDispatcher: CoroutineDispatcher) : HiddenItems {
    // Null until storage was read once.
    private val ids = MutableStateFlow<Set<String>?>(null)
    private val lock = Mutex()

    override fun observe(): Flow<Set<String>> = flow {
        lock.withLock { load() }
        emitAll(ids.filterNotNull())
    }

    override suspend fun set(itemId: String, hidden: Boolean) = lock.withLock {
        val next = if (hidden) load() + itemId else load() - itemId
        withContext(ioDispatcher) { settings.putString(HIDDEN_IDS, next.joinToString(SEPARATOR)) }
        ids.value = next
    }

    private suspend fun load(): Set<String> = ids.value ?: withContext(ioDispatcher) {
        settings.getString(HIDDEN_IDS, "").split(SEPARATOR).filterTo(LinkedHashSet()) { it.isNotEmpty() }
    }.also { ids.value = it }

    // Saved on phones: never rename it.
    private companion object {
        const val HIDDEN_IDS = "community.hiddenIds"
        const val SEPARATOR = " "
    }
}
