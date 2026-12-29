package com.kylecorry.luna.cache

class ObjectPool<T>(
    private val maxSize: Int? = null,
    private val factory: () -> T
) {

    private val inUse = mutableListOf<T>()
    private val available = ArrayDeque<T>()
    private val lock = Any()

    val size: Int
        get() = synchronized(lock) { inUse.size + available.size }

    /**
     * Gets an object from the pool, or creates a new one if the pool is empty
     */
    fun get(): T {
        synchronized(lock) {
            if (available.isNotEmpty()) {
                val existing = available.removeFirst()
                inUse.add(existing)
                return existing
            }

            if (maxSize != null && inUse.size >= maxSize) {
                throw RuntimeException("The pool is already at the maximum size")
            }

            val obj = factory.invoke()
            inUse.add(obj)
            return obj
        }
    }

    /**
     * Returns the borrowed instance to the pool. Unrecognized instances are ignored.
     */
    fun release(obj: T) {
        synchronized(lock) {
            val index = inUse.indexOfFirst { it === obj }
            if (index >= 0) {
                available.addLast(inUse.removeAt(index))
            }
        }
    }

    /**
     * Moves all objects back into the pool
     */
    fun reset() {
        synchronized(lock) {
            available.addAll(inUse)
            inUse.clear()
        }
    }

    /**
     * Releases all objects and empties the pool
     */
    fun clear() {
        synchronized(lock) {
            inUse.clear()
            available.clear()
        }
    }

}