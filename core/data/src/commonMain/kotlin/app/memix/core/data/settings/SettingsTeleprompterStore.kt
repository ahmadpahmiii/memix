package app.memix.core.data.settings

import app.memix.core.domain.camera.Teleprompter
import app.memix.core.domain.camera.TeleprompterSize
import app.memix.core.domain.camera.TeleprompterStore
import com.russhwolf.settings.Settings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** [TeleprompterStore] in the app's key-value settings (L-64). Every call runs on [ioDispatcher]. */
internal class SettingsTeleprompterStore(
    private val settings: Settings,
    private val ioDispatcher: CoroutineDispatcher,
) : TeleprompterStore {
    override suspend fun load(): Teleprompter = withContext(ioDispatcher) {
        val size = settings.getStringOrNull(SIZE)
        Teleprompter(
            words = settings.getString(WORDS, ""),
            wordsPerMinute = settings.getInt(SPEED, Teleprompter.DEFAULT_SPEED).coerceIn(Teleprompter.SPEEDS),
            size = TeleprompterSize.entries.find { it.name == size } ?: TeleprompterSize.MEDIUM,
        )
    }

    override suspend fun save(teleprompter: Teleprompter) = withContext(ioDispatcher) {
        settings.putString(WORDS, teleprompter.words)
        settings.putInt(SPEED, teleprompter.wordsPerMinute)
        settings.putString(SIZE, teleprompter.size.name)
    }

    // Keys are saved on phones: never rename them.
    private companion object {
        const val WORDS = "teleprompter.words"
        const val SPEED = "teleprompter.wordsPerMinute"
        const val SIZE = "teleprompter.size"
    }
}
