package app.memix

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.disk.DiskCache
import coil3.annotation.ExperimentalCoilApi
import coil3.network.CacheStrategy
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.Options
import okio.FileSystem

private const val POSTER_CACHE_FOLDER = "template-posters"

// About a thousand posters at their 60 KB limit (spec P4-05 → Posters and the cache).
private const val POSTER_CACHE_MAX_BYTES = 64L * 1024 * 1024

/**
 * The one image loader (Coil 3). Posters come from the catalog's media address and are kept in a disk cache in the temporary
 * folder, read first by [PosterCacheStrategy] without asking the network, so a poster seen once shows again offline.
 * Pictures are decoded at the size they are drawn.
 */
internal fun memixImageLoader(context: PlatformContext): ImageLoader =
    ImageLoader.Builder(context)
        .components { add(KtorNetworkFetcherFactory(cacheStrategy = { PosterCacheStrategy })) }
        .diskCache {
            DiskCache.Builder()
                .directory(FileSystem.SYSTEM_TEMPORARY_DIRECTORY / POSTER_CACHE_FOLDER)
                .maxSizeBytes(POSTER_CACHE_MAX_BYTES)
                .build()
        }
        .build()

/**
 * A saved poster is served as it is, whatever its Cache-Control says, and is never revalidated: a poster's path never changes (a
 * new file is a new path), and revalidating would fail offline. Only successful answers are saved, so a poster that was not
 * uploaded yet (a 404) is asked for again later instead of being remembered as missing.
 */
@OptIn(ExperimentalCoilApi::class)
private object PosterCacheStrategy : CacheStrategy {
    override suspend fun read(cacheResponse: NetworkResponse, networkRequest: NetworkRequest, options: Options): CacheStrategy.ReadResult =
        if (cacheResponse.isSuccess()) CacheStrategy.ReadResult(cacheResponse) else CacheStrategy.ReadResult(networkRequest)

    override suspend fun write(
        cacheResponse: NetworkResponse?,
        networkRequest: NetworkRequest,
        networkResponse: NetworkResponse,
        options: Options,
    ): CacheStrategy.WriteResult =
        if (networkResponse.isSuccess()) CacheStrategy.WriteResult(networkResponse) else CacheStrategy.WriteResult.DISABLED

    private fun NetworkResponse.isSuccess() = code in HTTP_OK_RANGE

    private val HTTP_OK_RANGE = 200..299
}
