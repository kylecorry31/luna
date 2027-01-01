package com.kylecorry.luna.hooks

import kotlin.reflect.KProperty

/**
 * A value that reports when it changes. Setting it to a value that equals the current one does nothing.
 */
class State<T>(
    initialValue: T,
    private val onChange: () -> Unit
) {

    @Volatile
    var value: T = initialValue
        private set

    /**
     * Changes the value. This is always the same function, so it can be compared.
     */
    val setter: (T) -> Unit = {
        if (value != it) {
            value = it
            onChange()
        }
    }

    operator fun getValue(thisRef: Any?, property: KProperty<*>): T {
        return value
    }

    operator fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
        setter(value)
    }

}
