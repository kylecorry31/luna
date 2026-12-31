package com.kylecorry.luna.cache

import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.edgeCaseInt
import com.kylecorry.lynx.system
import org.junit.jupiter.api.Test
import kotlin.random.Random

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
    private fun Random.operation(): Operation {
        return when (nextInt(8)) {
            0, 1, 2, 3 -> Operation.Get
            4, 5 -> Operation.Release(edgeCaseInt(0..2))
            6 -> Operation.Reset
            else -> Operation.Clear
        }
    }

    private class Model {
        val borrowed = mutableListOf<Any>()
        val available = mutableSetOf<Any>()
    }

    @Test
    fun `available objects are reused and the pool never exceeds its capacity`() {
        val capacity = 3
        checkThat(system { ObjectPool(capacity) { Any() } })
            .behavesLike { Model() }
            .underRandomOperations { operation() }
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
