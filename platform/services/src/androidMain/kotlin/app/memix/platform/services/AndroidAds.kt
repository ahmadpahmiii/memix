package app.memix.platform.services

import android.content.Context
import app.memix.core.domain.Logger
import app.memix.core.domain.consent.Ads
import com.google.android.gms.ads.MobileAds
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * [Ads] on Google Mobile Ads 25.5.0. The SDK's manifest provider only checks the app id; nothing starts, and no ad request
 * is made, until [initialize] runs, which the consent gate calls only once the SDK says ads may be requested.
 */
internal class AndroidAds(
    private val context: Context,
    private val logger: Logger,
    private val ioDispatcher: CoroutineDispatcher,
) : Ads {
    private val lock = Mutex()
    private var initialized = false

    override suspend fun initialize() {
        lock.withLock {
            if (initialized) return
            // Google asks for a background thread: the first start reads files and spins up the SDK's own threads.
            withContext(ioDispatcher) {
                suspendCancellableCoroutine { continuation ->
                    logger.debug(TAG, "MobileAds.initialize (consent allows ad requests)")
                    MobileAds.initialize(context) { continuation.resume(Unit) }
                }
            }
            initialized = true
            logger.debug(TAG, "MobileAds ready")
        }
    }

    private companion object {
        const val TAG = "MemixAds"
    }
}
