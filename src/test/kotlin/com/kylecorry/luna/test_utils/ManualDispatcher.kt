package com.kylecorry.luna.test_utils

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import kotlin.coroutines.CoroutineContext

/**
 * Runs coroutines only when told to, on the calling thread, so a test chooses the order in which they
 * are resumed and the same choices always give the same result.
 */
class ManualDispatcher : CoroutineDispatcher() {
    private val pending = mutableListOf<Runnable>()

    val hasPending: Boolean
        get() = pending.isNotEmpty()

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        pending.add(block)
    }

    /** Runs one waiting coroutine, chosen by [choice] modulo the number waiting */
    fun runOne(choice: Int = 0) {
        pending.removeAt(choice.mod(pending.size)).run()
    }

    fun runUntilIdle() {
        while (hasPending) {
            runOne()
        }
    }
}
