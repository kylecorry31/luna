package com.kylecorry.luna.cache

import com.kylecorry.luna.concurrency.SingleFlight
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * A coroutine safe LRU cache, backed by memory
 */
class MemoryLRUCache<K, T>(
    private val size: Int? = null,
    private val duration: Duration? = null
) : Cache<K, T> {

    private var clock = Clock.systemUTC()

    internal constructor(size: Int, duration: Duration, clock: Clock) : this(size, duration) {
        this.clock = clock
    }

    // Keep insertion order so peek can read without promoting an entry.
    private val values = linkedMapOf<K, CachedValue<T>>()
    private val stateMutex = Mutex()
    private val singleFlight = SingleFlight<K, T>()

    override suspend fun get(key: K): T? {
        return getCached(key, updateLastUsed = true)?.value
    }

    override suspend fun peek(key: K): T? {
        return getCached(key, updateLastUsed = false)?.value
    }

    private suspend fun getCached(key: K, updateLastUsed: Boolean): CachedValue<T>? {
        return stateMutex.withLock {
            val cached = values[key] ?: return@withLock null
            if (duration != null) {
                val now = clock.instant()
                if (cached.cachedAt > now || Duration.between(cached.cachedAt, now) > duration) {
                    values.remove(key)
                    return@withLock null
                }
                if (updateLastUsed) cached.cachedAt = now
            }
            if (updateLastUsed && size != null) {
                values.remove(key)
                values[key] = cached
            }
            cached
        }
    }

    override suspend fun put(key: K, value: T) {
        stateMutex.withLock {
            if (size != null) values.remove(key)
            values[key] = CachedValue(value, if (duration == null) Instant.EPOCH else clock.instant())
            if (size != null && values.size > size) {
                values.remove(values.keys.first())
            }
        }
    }

    override suspend fun getOrPut(key: K, lookup: suspend () -> T): T {
        val cached = getCached(key, updateLastUsed = true)
        if (cached != null) {
            return cached.value
        }
        return singleFlight.invoke(key) {
            val raced = getCached(key, updateLastUsed = true)
            if (raced != null) {
                return@invoke raced.value
            }

            val newValue = lookup()
            put(key, newValue)
            newValue
        }
    }

    override suspend fun invalidate(key: K) {
        stateMutex.withLock {
            values.remove(key)
        }
    }

    override suspend fun clear() {
        stateMutex.withLock {
            values.clear()
        }
    }

    private class CachedValue<T>(val value: T, var cachedAt: Instant)
}
