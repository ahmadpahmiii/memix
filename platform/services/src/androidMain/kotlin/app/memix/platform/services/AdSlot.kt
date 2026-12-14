package app.memix.platform.services

import app.memix.core.domain.Logger
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Where one kind of full-screen ad stands: at most one loaded or loading at a time (P5-02, P5-03; one slot each for the interstitial
 * and the rewarded ad). Holds what the two kinds share: a request id, so an answer to a request that was given up on is ignored; a
 * load the SDK never answers, which must not stop every later one; and Google's one-hour expiry, dropped early.
 *
 * Main thread only: the SDK delivers its callbacks there, and every caller runs there.
 */
internal class AdSlot<T : Any>(private val kind: String, private val logger: Logger) {
    sealed interface State<out T> {
        data object Empty : State<Nothing>
        data class Loading(val requestId: Int, val since: TimeMark) : State<Nothing>
        data class Ready<T>(val ad: T, val loadedAt: TimeMark) : State<T>
        data class Failed(val code: Int, val message: String) : State<Nothing>
    }

    private val mutableState = MutableStateFlow<State<T>>(State.Empty)
    private var lastRequestId = 0

    val state: StateFlow<State<T>> get() = mutableState

    /** The id of a new request, or null when an ad is loaded or a request is on its way: the caller then does not ask. */
    fun beginLoad(): Int? {
        dropExpired()
        when (val now = mutableState.value) {
            is State.Ready -> return null
            is State.Loading -> if (now.since.elapsedNow() < LOAD_GIVE_UP) return null
            State.Empty, is State.Failed -> Unit
        }
        val request = ++lastRequestId
        mutableState.value = State.Loading(request, TimeSource.Monotonic.markNow())
        logger.debug(TAG, "$kind: loading")
        return request
    }

    /** False when [request] was given up on: the answer is ignored and the ad dropped, never kept. */
    fun onLoaded(request: Int, ad: T): Boolean {
        if (request != lastRequestId) {
            logger.debug(TAG, "$kind: late answer to an old request ignored")
            return false
        }
        mutableState.value = State.Ready(ad, TimeSource.Monotonic.markNow())
        logger.debug(TAG, "$kind: loaded")
        return true
    }

    fun onFailed(request: Int, code: Int, message: String) {
        if (request != lastRequestId) return
        mutableState.value = State.Failed(code, message)
        logger.debug(TAG, "$kind: failed to load ($code) $message")
    }

    /** True when an unexpired ad is loaded; it stays loaded. */
    fun hasReady(): Boolean {
        dropExpired()
        return mutableState.value is State.Ready
    }

    /** The loaded ad, handed over once; null when nothing unexpired is loaded. */
    fun take(): T? {
        dropExpired()
        val ready = mutableState.value as? State.Ready<T> ?: return null
        mutableState.value = State.Empty
        return ready.ad
    }

    /** Waits at most [timeout] for the request in flight to end in an ad or a failure; the state then says which, or is still Loading. */
    suspend fun awaitAnswer(timeout: Duration): State<T> =
        withTimeoutOrNull(timeout) { state.first { it is State.Ready || it is State.Failed || it === State.Empty } } ?: mutableState.value

    // Google: a loaded ad expires after an hour. Dropped a little earlier, so a stale one is never the one the person sees fail.
    private fun dropExpired() {
        val ready = mutableState.value as? State.Ready<T> ?: return
        if (ready.loadedAt.elapsedNow() < AD_LIFETIME) return
        logger.debug(TAG, "$kind: loaded ad is too old, dropped")
        mutableState.value = State.Empty
    }

    private companion object {
        const val TAG = "MemixAds"
        val LOAD_GIVE_UP = 1.minutes
        val AD_LIFETIME = 55.minutes
    }
}
