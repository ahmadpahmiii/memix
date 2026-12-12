package app.memix.core.domain.template

import app.memix.core.domain.sound.DownloadFailure
import app.memix.core.model.template.Template
import app.memix.core.model.template.TemplateAssetCatalog
import kotlinx.coroutines.flow.Flow

/** Where the files a template builds its project from are (spec P4-05 → Open in editor → Assets). */
sealed interface TemplateAssetsState {
    /** Downloading; [fraction] is 0 to 1 over all the files, null while the sizes are not known. */
    data class Getting(val fraction: Float?) : TemplateAssetsState

    /** Every file is on the phone. */
    data object Ready : TemplateAssetsState

    /** The files could not be fetched. [offline]: the phone reported no connection, so "connect once" is the way forward. */
    data class Failed(val reason: DownloadFailure, val offline: Boolean) : TemplateAssetsState
}

/**
 * The files of a template (its video, a character, a picture) kept on the phone under `templates/<template id>/`. Implemented in
 * :core:data. A project made from the template gets its own copies ([OpenTemplateInEditorUseCase]), so these files are only a
 * cache: the least recently used are removed when the cache passes [TemplateAssetCatalog.CACHE_LIMIT_BYTES], never those of a template
 * being fetched or [whileInUse]. A file that has gone is simply fetched again by [prepare].
 */
interface TemplateAssets {
    /**
     * Makes sure every file of [template] is on the phone: ready at once when they are (offline too), else downloaded, one file after
     * the other, retried twice on a network failure. Collect to run it; stop collecting to cancel it. The flow ends with [TemplateAssetsState.Ready]
     * or [TemplateAssetsState.Failed]. A template with no files is ready at once.
     */
    fun prepare(template: Template): Flow<TemplateAssetsState>

    /** The phone's file for [assetPath] (one of the template's asset paths), relative to the app's files directory, or null when it is not there. */
    suspend fun fileOf(template: Template, assetPath: String): String?

    /**
     * Runs [block] while the files of [template] are protected from the trim of the cache (L-10), so a file read through [fileOf] is
     * still there when [block] has copied or linked it. Nothing else changes; [block]'s result is returned.
     */
    suspend fun <T> whileInUse(template: Template, block: suspend () -> T): T
}

/** Where template files live, relative to the app's files directory. */
object TemplateAssetPaths {
    const val FOLDER = "templates"
    private val SAFE_NAME = Regex("[^A-Za-z0-9._-]")
    private const val MAX_NAME = 80

    /** `templates/<template id>`, the template's folder, with anything unusual in the id replaced. */
    fun folderOf(templateId: String): String = "$FOLDER/${templateId.replace(SAFE_NAME, "_")}"

    /** `templates/<template id>/<file name>`: the name is the catalog key's last part with anything unusual replaced, so a key can never steer the path. */
    fun fileOf(templateId: String, catalogKey: String): String {
        val name = catalogKey.substringAfterLast('/').replace(SAFE_NAME, "_").takeLast(MAX_NAME).ifEmpty { "file" }
        return "${folderOf(templateId)}/$name"
    }
}
