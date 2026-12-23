package app.memix.core.data.template

import app.memix.core.data.StalledException
import app.memix.core.data.db.MemixDatabase
import app.memix.core.data.sound.SoundFileSource
import app.memix.core.data.sound.SoundFileUnavailableException
import app.memix.core.data.withStallWatch
import app.memix.core.domain.AppConfig
import app.memix.core.domain.Logger
import app.memix.core.domain.media.CopyResult
import app.memix.core.domain.media.MediaFiles
import app.memix.core.domain.media.mediaUrl
import app.memix.core.domain.sound.DownloadFailure
import app.memix.core.domain.sound.NetworkStatus
import app.memix.core.domain.template.TemplateAssetPaths
import app.memix.core.domain.template.TemplateAssets
import app.memix.core.domain.template.TemplateAssetsState
import app.memix.core.model.template.Template
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "TemplateAssets"

/** A template's video is a few MB at most; anything bigger is not a template file. */
private const val MAX_FILE_BYTES = 16L * 1024 * 1024
private const val SPACE_RESERVE_BYTES = 1L * 1024 * 1024

/**
 * The template files as `templates/<template id>/<file name>`, written whole under a temporary name ([MediaFiles.write]) so a partial file is
 * never used. The bytes come from [source] at `media_base_url` + the catalog path, one file after the other, each retried twice on a
 * network failure (the sound downloads' rule, P3-04); a try that gets no bytes for [TemplateAssetRules.stallTime] ends the download at once as a network failure (no retry).
 * A debug fixture's files are on the phone already ([fixtures]) and are never fetched.
 *
 * [TemplateFileCache] keeps each file's size and last use and trims the files to [TemplateAssetRules.cacheLimitBytes] after a download.
 * The files of a template being fetched, or [whileInUse], are never trimmed.
 */
internal class FileTemplateAssets(
    private val source: SoundFileSource,
    private val mediaFiles: MediaFiles,
    private val appConfig: AppConfig,
    private val network: NetworkStatus,
    private val fixtures: TemplateFixtures?,
    private val logger: Logger,
    private val ioDispatcher: CoroutineDispatcher,
    database: Lazy<MemixDatabase>,
    clock: Clock,
    private val rules: TemplateAssetRules = TemplateAssetRules(),
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + ioDispatcher),
) : TemplateAssets {
    private val cache = TemplateFileCache(database, mediaFiles, clock, logger, ioDispatcher, rules.cacheLimitBytes)

    // The launch sweep (leftover temporary files, rows and files that disagree). The singleton is made with the Template screen, before
    // anything is fetched, and a fetch waits for the sweep, so no write of this run is in progress while it runs.
    private val sweep = scope.launch { cache.sweep() }

    override fun prepare(template: Template): Flow<TemplateAssetsState> = channelFlow {
        // Held before the files are looked at, so none of them goes between the look and the answer, Ready included.
        sweep.join()
        cache.hold(template.id)
        try {
            val missing = template.assetPaths.filter { localPath(template, it) == null }
            if (missing.isEmpty()) return@channelFlow send(TemplateAssetsState.Ready)
            send(TemplateAssetsState.Getting(fraction = 0f))
            missing.forEachIndexed { index, assetPath ->
                val failure = fetch(template, assetPath) { share -> trySend(TemplateAssetsState.Getting((index + share) / missing.size)) }
                if (failure != null) return@channelFlow send(TemplateAssetsState.Failed(failure, offline = failure == DownloadFailure.NETWORK && !isOnline()))
            }
            send(TemplateAssetsState.Ready)
        } finally {
            cache.release(template.id)
            // Not cancellable: files may be in place already, and a skipped trim would leave the cache over its limit until the next download.
            withContext(NonCancellable) { cache.trim() }
        }
    }.flowOn(ioDispatcher)

    override suspend fun fileOf(template: Template, assetPath: String): String? = withContext(ioDispatcher) {
        sweep.join()
        localPath(template, assetPath)
    }

    override suspend fun <T> whileInUse(template: Template, block: suspend () -> T): T {
        sweep.join()
        cache.hold(template.id)
        try {
            return block()
        } finally {
            cache.release(template.id)
        }
    }

    // A fixture's own file, or the downloaded one when it is there (which counts as a use).
    private suspend fun localPath(template: Template, assetPath: String): String? {
        fixtures?.localFile(assetPath)?.let { return it }
        val path = TemplateAssetPaths.fileOf(template.id, assetPath)
        if (mediaFiles.sizeOf(path) == null) {
            cache.forget(path)
            return null
        }
        cache.used(path)
        return path
    }

    private suspend fun isOnline(): Boolean = network.observeOnline().first()

    // Null when the file is on the phone now; else why not.
    private suspend fun fetch(template: Template, assetPath: String, onShare: (Float) -> Unit): DownloadFailure? {
        val index = template.assetPaths.indexOf(assetPath)
        val url = template.assetUrls.getOrNull(index) ?: mediaUrl(appConfig.mediaBaseUrl, assetPath) ?: return DownloadFailure.UNAVAILABLE
        var retries = 0
        while (true) {
            try {
                val bytes = withStallWatch(rules.stallTime) { sawBytes ->
                    source.fetch(url, MAX_FILE_BYTES) { received, total ->
                        sawBytes(received)
                        total?.takeIf { it > 0 }?.let { onShare((received.toFloat() / it).coerceIn(0f, 1f)) }
                    }
                }
                return keep(template, assetPath, bytes)
            } catch (e: CancellationException) {
                throw e
            } catch (e: SoundFileUnavailableException) {
                return DownloadFailure.UNAVAILABLE
            } catch (e: StalledException) {
                // No retry: a silent connection is not worth another 20 s twice; the screen's Try again is the retry.
                logger.debug(TAG, "Attempt stalled")
                return DownloadFailure.NETWORK
            } catch (e: Exception) {
                // The class only: a message can hold the address.
                logger.debug(TAG, "Attempt failed: ${e::class.simpleName}")
                if (retries >= rules.retryWaits.size) return DownloadFailure.NETWORK
                delay(rules.retryWaits[retries++])
            }
        }
    }

    // Not cancellable: a cancel between the write and the row would leave a finished file the cache does not count until the next launch.
    private suspend fun keep(template: Template, assetPath: String, bytes: ByteArray): DownloadFailure? = withContext(NonCancellable) {
        if (mediaFiles.allocatableBytes() < bytes.size + SPACE_RESERVE_BYTES) return@withContext DownloadFailure.STORAGE_FULL
        val path = TemplateAssetPaths.fileOf(template.id, assetPath)
        when (mediaFiles.write(bytes, path)) {
            CopyResult.COPIED -> {
                cache.recorded(path, bytes.size.toLong())
                null
            }
            CopyResult.STORAGE_FULL -> DownloadFailure.STORAGE_FULL
            CopyResult.UNREADABLE -> DownloadFailure.UNAVAILABLE
        }
    }
}
