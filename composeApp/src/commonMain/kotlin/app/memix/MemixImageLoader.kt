package app.memix

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.disk.DiskCache
import coil3.network.ktor3.KtorNetworkFetcherFactory
import okio.FileSystem

private const val POSTER_CACHE_FOLDER = "template-posters"

// About a thousand posters at their 60 KB limit (spec P4-05 → Posters and the cache).
private const val POSTER_CACHE_MAX_BYTES = 64L * 1024 * 1024

/**
 * The one image loader (Coil 3). Posters come from the catalog's media address and are kept in a disk cache in the temporary
 * folder, which Coil's default strategy reads first without asking the network, so a poster seen once shows again offline.
 * Pictures are decoded at the size they are drawn.
 */
internal fun memixImageLoader(context: PlatformContext): ImageLoader =
    ImageLoader.Builder(context)
        .components { add(KtorNetworkFetcherFactory()) }
        .diskCache {
            DiskCache.Builder()
                .directory(FileSystem.SYSTEM_TEMPORARY_DIRECTORY / POSTER_CACHE_FOLDER)
                .maxSizeBytes(POSTER_CACHE_MAX_BYTES)
                .build()
        }
        .build()
