package com.kylecorry.luna.cache

import com.kylecorry.lynx.checkStateMachine
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class ObjectPoolTest {

    private enum class Action { Get, Release, Reset, Clear }

    private class Model {
        val borrowed = mutableListOf<Any>()
        val available = mutableSetOf<Any>()
    }

    @Test
    fun reusesAvailableObjectsAndEnforcesCapacity() {
        val capacity = 3
        checkStateMachine(
            seed = 42,
            model = { Model() },
            system = { ObjectPool(capacity) { Any() } },
            generate = { model ->
                val action = if (nextBoolean()) Action.Get else Action.entries.random(this)
                action to model.borrowed.indices.randomOrNull(this)
            }
        ) { model, pool, (action, index) ->
            when (action) {
                Action.Get -> if (model.borrowed.size == capacity) {
                    assertThrows<RuntimeException> { pool.get() }
                } else {
                    val item = pool.get()
                    assertTrue(item !in model.borrowed)
                    if (model.available.isNotEmpty()) assertTrue(model.available.remove(item))
                    model.borrowed.add(item)
                }
                Action.Release -> if (index != null) {
                    val item = model.borrowed.removeAt(index)
                    pool.release(item)
                    model.available.add(item)
                }
                Action.Reset -> {
                    pool.reset()
                    model.available.addAll(model.borrowed)
                    model.borrowed.clear()
                }
                Action.Clear -> {
                    pool.clear()
                    model.borrowed.clear()
                    model.available.clear()
                }
            }
            pool.size == model.borrowed.size + model.available.size
        }
    }

    @Test
    fun resetReturnsEveryBorrowedObjectToThePool() {
        val pool = ObjectPool(3) { Any() }
        val original = List(3) { pool.get() }
        pool.reset()
        val reused = List(3) { pool.get() }
        assertTrue(reused.toSet() == original.toSet())
    }

    @Test
    fun releaseRequiresTheBorrowedInstance() {
        val pool = ObjectPool(2) { mutableListOf<Int>() }
        val first = pool.get()
        val second = pool.get()
        pool.release(mutableListOf())
        assertThrows<RuntimeException> { pool.get() }
        pool.release(second)
        assertSame(second, pool.get())
        pool.release(first)
        pool.release(second)
        val reused = listOf(pool.get(), pool.get())
        assertTrue(reused.any { it === first } && reused.any { it === second })
    }
}
