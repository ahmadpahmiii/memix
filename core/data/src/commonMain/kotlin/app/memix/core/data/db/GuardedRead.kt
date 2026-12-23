package app.memix.core.data.db

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach

/**
 * A table read that can't end the app. Screens collect these flows in their ViewModel's scope, where an uncaught database error
 * (a damaged file, a disk that is full) is a crash. Here [onFailed] logs it and the flow ends: what was already read stays on
 * screen, and [ifNothingRead] is sent only when the very first read failed.
 *
 * Not for a list with its own error state: the drafts list lets the error through, so Drafts can offer "Try again".
 */
internal fun <T> Flow<T>.guardedRead(ifNothingRead: T, onFailed: (Exception) -> Unit): Flow<T> = flow {
    var hasRead = false
    emitAll(
        onEach { hasRead = true }.catch { e ->
            // Out of memory and other errors aren't a failed read.
            if (e !is Exception) throw e
            onFailed(e)
            if (!hasRead) emit(ifNothingRead)
        },
    )
}
