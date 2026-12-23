package com.kylecorry.luna.cache

import kotlinx.coroutines.channels.Channel
import java.util.concurrent.atomic.AtomicInteger

class CoroutineObjectPool<T : Any>(
    private val maxSize: Int,
    private val cleanup: suspend (T) -> Unit = {},
    private val factory: suspend () -> T
) {
    // A null wakes up a waiter to create an object, since a slot was freed by a failed creation
    private val channel: Channel<T?> = Channel(maxSize) { returnToChannel(it) }
    private val created = AtomicInteger(0)

    suspend fun acquire(): T {
        channel.tryReceive().getOrNull()?.let { return it }

        while (true) {
            if (created.incrementAndGet() <= maxSize) {
                return try {
                    factory()
                } catch (e: Throwable) {
                    created.decrementAndGet()
                    returnToChannel(null)
                    throw e
                }
            } else {
                created.decrementAndGet()
            }

            channel.receive()?.let { return it }
        }
    }

    private fun returnToChannel(obj: T?) {
        channel.trySend(obj)
    }

    suspend fun release(obj: T) {
        if (!channel.trySend(obj).isSuccess) {
            cleanup(obj)
            created.decrementAndGet()
        }
    }

    suspend fun close() {
        channel.close()
        for (obj in channel) {
            if (obj == null) continue
            cleanup(obj)
            created.decrementAndGet()
        }
    }
}

suspend inline fun <T : Any, R> CoroutineObjectPool<T>.use(
    block: suspend (T) -> R
): R {
    val obj = acquire()
    try {
        return block(obj)
    } finally {
        release(obj)
    }
}
