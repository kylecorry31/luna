package com.kylecorry.luna.concurrency

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive

/**
 * Shares the result of in-flight work between concurrent callers with the same key.
 * If the caller running the work is cancelled, one of the waiting callers runs its own work instead.
 */
class SingleFlight<K, V> {

    private val lock = Any()

    // A null result means the caller running the work was cancelled
    private val inFlight = mutableMapOf<K, CompletableDeferred<Result<V>?>>()

    suspend fun invoke(key: K, block: suspend () -> V): V {
        while (true) {
            val candidate = CompletableDeferred<Result<V>?>()
            val actual = synchronized(lock) {
                inFlight.getOrPut(key) { candidate }
            }

            if (actual === candidate) {
                return run(key, candidate, block)
            }

            actual.await()?.let { return it.getOrThrow() }
        }
    }

    private suspend fun run(
        key: K,
        deferred: CompletableDeferred<Result<V>?>,
        block: suspend () -> V
    ): V {
        val result = runCatching { block() }
        val wasCancelled = result.isFailure && !currentCoroutineContext().isActive
        // The key must be removed first, otherwise a retrying caller could find this work again
        synchronized(lock) { inFlight.remove(key) }
        deferred.complete(if (wasCancelled) null else result)
        return result.getOrThrow()
    }
}
