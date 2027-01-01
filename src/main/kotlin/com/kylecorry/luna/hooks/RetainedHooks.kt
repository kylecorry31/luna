package com.kylecorry.luna.hooks

/**
 * The parts of [ComponentHooks] that are kept when it is replaced, such as when a screen is recreated. Give the same instance
 * to the new one.
 */
class RetainedHooks {

    private val states = mutableMapOf<Int, State<*>>()
    private val values = mutableMapOf<Int, MemoizedValue<*>>()

    /**
     * Set by the current [ComponentHooks], since this outlives it
     */
    @Volatile
    internal var onStateChanged: () -> Unit = {}

    @Suppress("UNCHECKED_CAST")
    internal fun <T> state(position: Int, initialValue: T): State<T> {
        return states.getOrPut(position) { State(initialValue) { onStateChanged() } } as State<T>
    }

    @Suppress("UNCHECKED_CAST")
    internal fun <T> value(position: Int): MemoizedValue<T> {
        return values.getOrPut(position) { MemoizedValue<T>() } as MemoizedValue<T>
    }
}
