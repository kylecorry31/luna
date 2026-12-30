package com.kylecorry.luna.cache

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class MultiTierCache<K, T>(vararg val caches: Cache<K, T>) : Cache<K, T> {
    // Writes hold this, so a value read before one of them is not copied into a higher tier after it
    private val writeMutex = Mutex()

    @Volatile
    private var writeCount = 0L

    init {
        require(caches.isNotEmpty()) { "At least one cache is required" }
    }

    override suspend fun get(key: K): T? {
        val writesBefore = writeCount
        for (i in caches.indices) {
            val value = caches[i].get(key) ?: continue
            // Populate the higher tier caches
            if (i > 0) {
                writeMutex.withLock {
                    if (writeCount == writesBefore) {
                        for (j in 0..<i) {
                            caches[j].put(key, value)
                        }
                    }
                }
            }
            return value
        }
        return null
    }

    override suspend fun peek(key: K): T? {
        for (cache in caches) {
            return cache.peek(key) ?: continue
        }
        return null
    }

    override suspend fun put(key: K, value: T) = write {
        for (cache in caches) {
            cache.put(key, value)
        }
    }

    override suspend fun getOrPut(key: K, lookup: suspend () -> T): T {
        val writesBefore = writeCount
        val value = getOrPut(key, 0, lookup)
        writeMutex.withLock {
            // The higher tiers may have stored a value which a write has since replaced or removed
            if (writeCount != writesBefore) {
                for (i in 0..<caches.lastIndex) {
                    caches[i].invalidate(key)
                }
            }
        }
        return value
    }

    override suspend fun invalidate(key: K) = write {
        for (cache in caches) {
            cache.invalidate(key)
        }
    }

    override suspend fun clear() = write {
        for (cache in caches) {
            cache.clear()
        }
    }

    private suspend fun write(block: suspend () -> Unit) {
        writeMutex.withLock {
            try {
                block()
            } finally {
                writeCount++
            }
        }
    }

    private suspend fun getOrPut(key: K, cacheIndex: Int, lookup: suspend () -> T): T {
        if (cacheIndex == caches.lastIndex) {
            return caches[cacheIndex].getOrPut(key, lookup)
        }

        return caches[cacheIndex].getOrPut(key) {
            getOrPut(key, cacheIndex + 1, lookup)
        }
    }
}
