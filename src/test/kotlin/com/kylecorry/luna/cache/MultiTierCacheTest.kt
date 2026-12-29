package com.kylecorry.luna.cache

import com.kylecorry.lynx.checkStateMachine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.milliseconds

class MultiTierCacheTest {
    private enum class Action { Put, Get, Peek, GetOrPut, EvictTop, Invalidate, Clear }

    private class Model {
        val values = mutableMapOf<Int, Int>()
        val promoted = mutableSetOf<Int>()
    }

    @Test
    fun maintainsTierContentsAcrossOperations() {
        val keys = 0..2
        checkStateMachine(
            seed = 81,
            model = { Model() },
            system = { MultiTierCache(MemoryLRUCache<Int, Int>(), MemoryLRUCache()) },
            generate = { Triple(Action.entries.random(this), keys.random(this), nextInt()) }
        ) { model, cache, (action, key, value) ->
            runBlocking {
                val (top, bottom) = cache.caches
                val expected = model.values[key]
                when (action) {
                    Action.Put -> {
                        cache.put(key, value)
                        model.values[key] = value
                        model.promoted.add(key)
                    }
                    Action.Get -> {
                        assertEquals(expected, cache.get(key))
                        if (expected != null) model.promoted.add(key)
                    }
                    Action.Peek -> assertEquals(expected, cache.peek(key))
                    Action.GetOrPut -> {
                        var lookups = 0
                        val result = cache.getOrPut(key) {
                            lookups++
                            value
                        }
                        assertEquals(if (expected == null) 1 else 0, lookups)
                        assertEquals(model.values.getOrPut(key) { value }, result)
                        model.promoted.add(key)
                    }
                    Action.EvictTop -> {
                        top.invalidate(key)
                        model.promoted.remove(key)
                    }
                    Action.Invalidate -> {
                        cache.invalidate(key)
                        model.values.remove(key)
                        model.promoted.remove(key)
                    }
                    Action.Clear -> {
                        cache.clear()
                        model.values.clear()
                        model.promoted.clear()
                    }
                }
                keys.all { k ->
                    val topValue = if (k in model.promoted) model.values[k] else null
                    top.peek(k) == topValue && bottom.peek(k) == model.values[k]
                }
            }
        }
    }


    @Test
    fun constructorRequiresAtLeastOneCache() {
        assertThrows(IllegalArgumentException::class.java) {
            MultiTierCache<String, String>()
        }
    }

    @Test
    fun getOrPutReturnsTopTierCachedValueWithoutLookup() = runBlocking {
        val top = MemoryLRUCache<String, String>()
        val bottom = MemoryLRUCache<String, String>()
        val cache = MultiTierCache(top, bottom)
        var lookups = 0

        top.put("key", "cached")
        val value = cache.getOrPut("key") {
            lookups++
            "lookup"
        }

        assertEquals("cached", value)
        assertEquals(0, lookups)
    }

    @Test
    fun getOrPutPromotesLowerTierCachedValueWithoutLookup() = runBlocking {
        val top = MemoryLRUCache<String, String>()
        val bottom = MemoryLRUCache<String, String>()
        val cache = MultiTierCache(top, bottom)
        var lookups = 0

        bottom.put("key", "cached")
        val value = cache.getOrPut("key") {
            lookups++
            "lookup"
        }

        assertEquals("cached", value)
        assertEquals("cached", top.get("key"))
        assertEquals(0, lookups)
    }

    @Test
    fun peekReturnsLowerTierCachedValueWithoutPromoting() = runBlocking {
        val top = MemoryLRUCache<String, String>()
        val bottom = MemoryLRUCache<String, String>()
        val cache = MultiTierCache(top, bottom)

        bottom.put("key", "cached")
        val value = cache.peek("key")

        assertEquals("cached", value)
        assertNull(top.peek("key"))
    }

    @Test
    fun getOrPutStoresLookupValueInAllTiersWhenMissing() = runBlocking {
        val top = MemoryLRUCache<String, String>()
        val bottom = MemoryLRUCache<String, String>()
        val cache = MultiTierCache(top, bottom)
        var lookups = 0

        val value = cache.getOrPut("key") {
            lookups++
            "lookup"
        }

        assertEquals("lookup", value)
        assertEquals("lookup", top.get("key"))
        assertEquals("lookup", bottom.get("key"))
        assertEquals(1, lookups)
    }

    @Test
    fun getOrPutPromotesNullLowerTierCachedValueWithoutLookup() = runBlocking {
        val top = MemoryLRUCache<String, String?>()
        val bottom = MemoryLRUCache<String, String?>()
        val cache = MultiTierCache(top, bottom)
        var lookups = 0

        bottom.getOrPut("key") { null }
        val value = cache.getOrPut("key") {
            lookups++
            "lookup"
        }
        val cachedValue = cache.getOrPut("key") {
            lookups++
            "lookup"
        }

        assertNull(value)
        assertNull(cachedValue)
        assertEquals(0, lookups)
    }

    @Test
    fun getOrPutStoresNullLookupValueInAllTiersWhenMissing() = runBlocking {
        val top = MemoryLRUCache<String, String?>()
        val bottom = MemoryLRUCache<String, String?>()
        val cache = MultiTierCache(top, bottom)
        var lookups = 0

        val value = cache.getOrPut("key") {
            lookups++
            null
        }
        top.invalidate("key")
        val cachedValue = cache.getOrPut("key") {
            lookups++
            "lookup"
        }

        assertNull(value)
        assertNull(cachedValue)
        assertEquals(1, lookups)
    }

    @Test
    fun invalidateRemovesValueFromAllTiers() = runBlocking {
        val top = MemoryLRUCache<String, String>()
        val bottom = MemoryLRUCache<String, String>()
        val cache = MultiTierCache(top, bottom)

        cache.put("key", "value")
        cache.invalidate("key")

        assertNull(top.get("key"))
        assertNull(bottom.get("key"))
    }

    @Test
    fun clearRemovesValuesFromAllTiers() = runBlocking {
        val top = MemoryLRUCache<String, String>()
        val bottom = MemoryLRUCache<String, String>()
        val cache = MultiTierCache(top, bottom)

        top.put("top", "1")
        bottom.put("bottom", "2")
        cache.clear()

        assertNull(top.get("top"))
        assertNull(bottom.get("bottom"))
    }

    @Test
    fun concurrentGetOrPutOnlyRunsOneLookupPerKey() = runBlocking {
        val top = MemoryLRUCache<String, String>()
        val bottom = MemoryLRUCache<String, String>()
        val cache = MultiTierCache(top, bottom)
        var lookups = 0

        val values = (0..<32).map {
            async(Dispatchers.Default) {
                cache.getOrPut("key") {
                    lookups++
                    delay(20.milliseconds)
                    "lookup"
                }
            }
        }.awaitAll()

        assertEquals(List(32) { "lookup" }, values)
        assertEquals("lookup", top.get("key"))
        assertEquals("lookup", bottom.get("key"))
        assertEquals(1, lookups)
    }
}
