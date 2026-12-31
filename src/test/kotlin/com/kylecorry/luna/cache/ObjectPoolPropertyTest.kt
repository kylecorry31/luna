package com.kylecorry.luna.cache

import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyOf
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.anyWeighted
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.system
import com.kylecorry.lynx.value
import org.junit.jupiter.api.Test

/**
 * A pool of reusable objects.
 * Generated: random sequences of getting, releasing, resetting and clearing.
 */
class ObjectPoolPropertyTest {

    private sealed interface Operation {
        data object Get : Operation
        data class Release(val index: Int) : Operation
        data object Reset : Operation
        data object Clear : Operation
    }

    // Gets are the most common, so the pool is often full
    private fun anyOperation() = anyWeighted(
        4 to anyOf(Operation.Get),
        2 to anyValue { Operation.Release(anyInt(0, 2).value) },
        1 to anyOf(Operation.Reset),
        1 to anyOf(Operation.Clear)
    )

    private class Model {
        val borrowed = mutableListOf<Any>()
        val available = mutableSetOf<Any>()
    }

    @Test
    fun `available objects are reused and the pool never exceeds its capacity`() {
        val capacity = 3
        checkThat(system { ObjectPool(capacity) { Any() } })
            .behavesLike { Model() }
            .underRandomOperations(anyOperation())
            .whenApplying { model, pool, operation ->
                val isCorrect = when (operation) {
                    Operation.Get -> if (model.borrowed.size == capacity) {
                        runCatching { pool.get() }.exceptionOrNull() is RuntimeException
                    } else {
                        val item = pool.get()
                        val isNew = item !in model.borrowed
                        val isReused = model.available.isEmpty() || model.available.remove(item)
                        model.borrowed.add(item)
                        isNew && isReused
                    }

                    is Operation.Release -> {
                        if (operation.index < model.borrowed.size) {
                            val item = model.borrowed.removeAt(operation.index)
                            pool.release(item)
                            model.available.add(item)
                        }
                        true
                    }

                    Operation.Reset -> {
                        pool.reset()
                        model.available.addAll(model.borrowed)
                        model.borrowed.clear()
                        true
                    }

                    Operation.Clear -> {
                        pool.clear()
                        model.borrowed.clear()
                        model.available.clear()
                        true
                    }
                }
                isCorrect && pool.size == model.borrowed.size + model.available.size
            }
    }
}
