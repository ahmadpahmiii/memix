package app.memix.core.data.settings

import app.memix.core.domain.image.ImportedLooks
import app.memix.core.model.project.ImportedLook
import com.russhwolf.settings.Settings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** [ImportedLooks] as one JSON list in the app's key-value settings. Every read and write runs on [ioDispatcher]. */
internal class SettingsImportedLooks(private val settings: Settings, private val ioDispatcher: CoroutineDispatcher) : ImportedLooks {
    private val shown = MutableStateFlow<List<ImportedLook>?>(null)

    override val looks: Flow<List<ImportedLook>> = shown.onStart { saved() }.filterNotNull()

    override suspend fun save(looks: List<ImportedLook>) {
        withContext(ioDispatcher) { settings.putString(KEY, Json.encodeToString(looks)) }
        shown.value = looks
    }

    override suspend fun saved(): List<ImportedLook> = shown.value ?: read().also { shown.value = it }

    private suspend fun read(): List<ImportedLook> = withContext(ioDispatcher) {
        try {
            settings.getStringOrNull(KEY)?.let { Json.decodeFromString<List<ImportedLook>>(it) }.orEmpty()
        } catch (e: SerializationException) {
            // Only this class writes the list; a broken one costs the names, never a draft.
            emptyList()
        }
    }

    private companion object {
        // Saved on phones: never rename it.
        const val KEY = "looks.imported"
    }
}
