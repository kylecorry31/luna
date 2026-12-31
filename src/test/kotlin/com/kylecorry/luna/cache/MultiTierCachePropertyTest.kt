package com.kylecorry.luna.cache

import com.kylecorry.luna.test_utils.ManualDispatcher
import com.kylecorry.lynx.anyElement
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyList
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.system
import com.kylecorry.lynx.value
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.jupiter.api.Test

/**
 * A cache made of a fast top tier over a slower bottom tier.
 * Generated: random sequences of operations on a few keys, and random orders in which overlapping
 * operations on one key make progress.
 */
class MultiTierCachePropertyTest {

    private enum class Action { Put, Get, Peek, GetOrPut, EvictTop, Invalidate, Clear }

    private data class Operation(val action: Action, val key: Int, val value: Int)

    private val keys = 0..2

    private fun anyOperation() = anyValue {
        Operation(
            action = anyElement(Action.entries).value,
            key = anyElement(keys).value,
            value = anyInt().value
        )
    }

    private class Model {
        val values = mutableMapOf<Int, Int>()

        // The keys which have been copied into the top tier
        val promoted = mutableSetOf<Int>()
    }

    @Test
    fun `each tier holds what the operations put in it`() {
        checkThat(system { MultiTierCache(MemoryLRUCache<Int, Int>(), MemoryLRUCache()) })
            .behavesLike { Model() }
            .underRandomOperations(anyOperation())
            .whenApplying { model, cache, (action, key, value) ->
                runBlocking {
                    val (top, bottom) = cache.caches
                    val expected = model.values[key]
                    val isCorrect = when (action) {
                        Action.Put -> {
                            cache.put(key, value)
                            model.values[key] = value
                            model.promoted.add(key)
                            true
                        }

                        Action.Get -> {
                            if (expected != null) model.promoted.add(key)
                            cache.get(key) == expected
                        }

                        Action.Peek -> cache.peek(key) == expected

                        Action.GetOrPut -> {
                            model.promoted.add(key)
                            cache.getOrPut(key) { value } == model.values.getOrPut(key) { value }
                        }

                        Action.EvictTop -> {
                            top.invalidate(key)
                            model.promoted.remove(key)
                            true
                        }

                        Action.Invalidate -> {
                            cache.invalidate(key)
                            model.values.remove(key)
                            model.promoted.remove(key)
                            true
                        }

                        Action.Clear -> {
                            cache.clear()
                            model.values.clear()
                            model.promoted.clear()
                            true
                        }
                    }
                    isCorrect && keys.all {
                        val topValue = if (it in model.promoted) model.values[it] else null
                        top.peek(it) == topValue && bottom.peek(it) == model.values[it]
                    }
                }
            }
    }

    // Pauses before and after every operation, so other operations can happen in between
    private class SlowCache(private val cache: Cache<Int, Int>) : Cache<Int, Int> by cache {
        override suspend fun get(key: Int): Int? = slowly { cache.get(key) }
        override suspend fun put(key: Int, value: Int) = slowly { cache.put(key, value) }
        override suspend fun invalidate(key: Int) = slowly { cache.invalidate(key) }
        override suspend fun clear() = slowly { cache.clear() }
        override suspend fun getOrPut(key: Int, lookup: suspend () -> Int): Int {
            return slowly { cache.getOrPut(key, lookup) }
        }

        private suspend fun <T> slowly(block: suspend () -> T): T {
            yield()
            val result = block()
            yield()
            return result
        }
    }

    /** @param order which waiting operation continues next, repeating once it runs out */
    private data class Overlap(val operations: List<Operation>, val order: List<Int>)

    // Operations on one key, since operations on different keys do not affect each other's values
    private fun anyWrite() = anyValue {
        Operation(
            action = anyElement(Action.entries - Action.Peek).value,
            key = 0,
            value = anyInt(0, 5).value
        )
    }

    private fun anyOverlap() = anyValue {
        Overlap(
            operations = anyList(anyWrite(), 2..5).value,
            order = anyList(anyElement(0..7), 40..40).value
        )
    }

    @Test
    fun `the top tier never keeps a value the bottom tier no longer has`() {
        checkThat(anyOverlap()).satisfies { (operations, order) ->
            val top = MemoryLRUCache<Int, Int>()
            val bottom = MemoryLRUCache<Int, Int>()
            val cache = MultiTierCache(SlowCache(top), SlowCache(bottom))
            val dispatcher = ManualDispatcher()
            val scope = CoroutineScope(dispatcher)
            runBlocking { bottom.put(0, -1) }

            operations.forEach { (action, key, value) ->
                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    when (action) {
                        Action.Put -> cache.put(key, value)
                        Action.Get -> cache.get(key)
                        Action.GetOrPut -> cache.getOrPut(key) { value }
                        Action.EvictTop -> top.invalidate(key)
                        Action.Invalidate -> cache.invalidate(key)
                        Action.Clear -> cache.clear()
                        Action.Peek -> error("Does not change the cache")
                    }
                }
            }
            var step = 0
            while (dispatcher.hasPending) {
                dispatcher.runOne(order[step++ % order.size])
            }

            runBlocking {
                val inTop = top.peek(0)
                inTop == null || inTop == bottom.peek(0)
            }
        }
    }
}
