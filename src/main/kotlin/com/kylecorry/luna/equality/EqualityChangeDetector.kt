package com.kylecorry.luna.equality

class EqualityChangeDetector : ChangeDetector {

    private val lock = Any()
    private var cachedValues: MutableList<Any?>? = null

    override fun hasChanges(values: Array<out Any?>): Boolean = synchronized(lock) {
        val cached = cachedValues
        if (cached == null || cached.size != values.size) {
            cachedValues = values.toMutableList()
            return true
        }

        var changed = false
        values.forEachIndexed { index, value ->
            if (value != cached[index]) {
                cached[index] = value
                changed = true
            }
        }

        return changed
    }

    override fun reset() = synchronized(lock) {
        cachedValues = null
    }

}