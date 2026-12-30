package com.kylecorry.luna.cache

import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class ObjectPoolTest {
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
