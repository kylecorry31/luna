package com.kylecorry.luna.cache

import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.everyReachableState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.time.Duration.Companion.milliseconds

class MemoryLRUCacheTest {
    private val fixedClock = Clock.fixed(Instant.EPOCH, ZoneOffset.UTC)

    private data class Access(val key: Int, val write: Boolean)

    @Test
    fun evictsLeastRecentlyUsedAcrossBoundedAccessSequences() {
        val keys = 0..2
        val accesses = keys.flatMap { listOf(Access(it, true), Access(it, false)) }
        checkThat(everyReachableState(from = emptyList<Access>(), via = { history ->
            if (history.size == 4) emptyList() else accesses.map { history + it }
        })).satisfies { history ->
            runBlocking {
                val cache = MemoryLRUCache<Int, Int>(2, Duration.ofSeconds(1), fixedClock)
                val model = LinkedHashMap<Int, Int>(3, 0.75f, true)
                history.forEachIndexed { index, (key, write) ->
                    if (write) {
                        model[key] = index
                        if (model.size > 2) model.remove(model.keys.first())
                        cache.put(key, index)
                    } else {
                        assertEquals(model[key], cache.get(key))
                    }
                }
                keys.all { cache.peek(it) == model[it] }
            }
        }
    }


    @Test
    fun getReturnsNullWhenEmpty() = runBlocking {
        val cache = MemoryLRUCache<String, String>()

        assertNull(cache.get("key"))
    }

    @Test
    fun putStoresValue() = runBlocking {
        val cache = MemoryLRUCache<String, String>()

        cache.put("key", "value")

        assertEquals("value", cache.get("key"))
    }

    @Test
    fun getReturnsNullAfterValueExpires() = runBlocking {
        val cache = MemoryLRUCache<String, String>(duration = Duration.ofMillis(10))

        cache.put("key", "value")
        delay(20.milliseconds)

        assertNull(cache.get("key"))
    }

    @Test
    fun getOrPutReturnsCachedValueWithoutLookup() = runBlocking {
        val cache = MemoryLRUCache<String, String>()
        var lookups = 0

        cache.put("key", "cached")
        val value = cache.getOrPut("key") {
            lookups++
            "lookup"
        }

        assertEquals("cached", value)
        assertEquals(0, lookups)
    }

    @Test
    fun getOrPutReturnsCachedNullValueWithoutLookup() = runBlocking {
        val cache = MemoryLRUCache<String, String?>()
        var lookups = 0

        cache.put("key", null)
        val value = cache.getOrPut("key") {
            lookups++
            "lookup"
        }

        assertNull(value)
        assertEquals(0, lookups)
    }

    @Test
    fun getOrPutStoresLookupValueWhenMissing() = runBlocking {
        val cache = MemoryLRUCache<String, String>()
        var lookups = 0

        val value = cache.getOrPut("key") {
            lookups++
            "lookup"
        }

        assertEquals("lookup", value)
        assertEquals("lookup", cache.get("key"))
        assertEquals(1, lookups)
    }

    @Test
    fun concurrentGetOrPutOnlyRunsOneLookupPerKey() = runBlocking {
        val cache = MemoryLRUCache<String, String>()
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
        assertEquals("lookup", cache.get("key"))
        assertEquals(1, lookups)
    }

    @Test
    fun getOrPutStoresNullLookupValueWhenMissing() = runBlocking {
        val cache = MemoryLRUCache<String, String?>()
        var lookups = 0

        val value = cache.getOrPut("key") {
            lookups++
            null
        }

        assertNull(value)
        assertNull(cache.get("key"))
        assertEquals(1, lookups)

        cache.getOrPut("key") {
            lookups++
            "lookup"
        }

        assertEquals(1, lookups)
    }

    @Test
    fun invalidateRemovesValue() = runBlocking {
        val cache = MemoryLRUCache<String, String>()

        cache.put("key", "value")
        cache.invalidate("key")

        assertNull(cache.get("key"))
    }

    @Test
    fun clearRemovesAllValues() = runBlocking {
        val cache = MemoryLRUCache<String, String>()

        cache.put("one", "1")
        cache.put("two", "2")
        cache.clear()

        assertNull(cache.get("one"))
        assertNull(cache.get("two"))
    }

    @Test
    fun putEvictsLeastRecentlyUsedValueWhenOverSize() = runBlocking {
        val cache = MemoryLRUCache<String, String>(2, Duration.ofSeconds(1), fixedClock)

        cache.put("one", "1")
        cache.put("two", "2")
        cache.put("three", "3")

        assertNull(cache.get("one"))
        assertEquals("2", cache.get("two"))
        assertEquals("3", cache.get("three"))
    }

    @Test
    fun getMarksValueAsRecentlyUsed() = runBlocking {
        val cache = MemoryLRUCache<String, String>(2, Duration.ofSeconds(1), fixedClock)

        cache.put("one", "1")
        cache.put("two", "2")
        cache.get("one")
        cache.put("three", "3")

        assertEquals("1", cache.get("one"))
        assertNull(cache.get("two"))
        assertEquals("3", cache.get("three"))
    }

    @Test
    fun peekDoesNotMarkValueAsRecentlyUsed() = runBlocking {
        val cache = MemoryLRUCache<String, String>(2, Duration.ofSeconds(1), fixedClock)

        cache.put("one", "1")
        cache.put("two", "2")
        assertEquals("1", cache.peek("one"))
        cache.put("three", "3")

        assertNull(cache.get("one"))
        assertEquals("2", cache.get("two"))
        assertEquals("3", cache.get("three"))
    }

    @Test
    fun getOrPutMarksCachedValueAsRecentlyUsed() = runBlocking {
        val cache = MemoryLRUCache<String, String>(2, Duration.ofSeconds(1), fixedClock)

        cache.put("one", "1")
        cache.put("two", "2")
        cache.getOrPut("one") { "lookup" }
        cache.put("three", "3")

        assertEquals("1", cache.get("one"))
        assertNull(cache.get("two"))
        assertEquals("3", cache.get("three"))
    }

    @Test
    fun concurrentAccessDoesNotFailDuringEviction() = runBlocking {
        val cache = MemoryLRUCache<String, String>(size = 16)

        val jobs = (0..<32).map { worker ->
            launch(Dispatchers.Default) {
                repeat(250) { iteration ->
                    val key = "$worker-$iteration"
                    cache.put(key, key)
                    cache.get(key)
                }
            }
        }

        jobs.joinAll()
    }
}
