package com.kylecorry.luna.equality

class HashChangeDetector : ChangeDetector {

    private val lock = Any()
    private var cachedHashes: MutableList<Int>? = null

    override fun hasChanges(values: Array<out Any?>): Boolean = synchronized(lock) {
        val cached = cachedHashes
        if (cached == null || cached.size != values.size) {
            cachedHashes = values.mapTo(mutableListOf()) { it.hashCode() }
            return true
        }

        var changed = false
        values.forEachIndexed { index, value ->
            val hash = value.hashCode()
            if (hash != cached[index]) {
                cached[index] = hash
                changed = true
            }
        }

        return changed
    }

    override fun reset() = synchronized(lock) {
        cachedHashes = null
    }

}