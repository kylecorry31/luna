package com.kylecorry.luna.cache

import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.edgeCaseInt
import com.kylecorry.lynx.system
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.random.Random

/**
 * The in memory cache with both a size limit and an expiry.
 * Generated: random sequences of operations on a few keys, with time passing between them. The cache is
 * compared to a model.
 */
class MemoryLRUCachePropertyTest {

    private class TestClock(var now: Instant = Instant.EPOCH) : Clock() {
        override fun instant() = now
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId) = this
    }

    private sealed interface Operation {
        data class Put(val key: Int, val value: Int) : Operation
        data class Get(val key: Int) : Operation
        data class GetOrPut(val key: Int, val value: Int) : Operation
        data class Peek(val key: Int) : Operation
        data class Invalidate(val key: Int) : Operation
        data class Wait(val seconds: Long) : Operation
        data object Clear : Operation
    }

    private val keys = 0..3
    private val size = 2
    private val duration = Duration.ofSeconds(10)

    // Waits are short compared to the expiry, apart from the longest, so most entries live for a few operations
    private fun Random.operation(): Operation {
        val key = edgeCaseInt(keys)
        return when (nextInt(12)) {
            0, 1, 2 -> Operation.Put(key, nextInt(100))
            3, 4 -> Operation.Get(key)
            5 -> Operation.GetOrPut(key, nextInt(100))
            6, 7 -> Operation.Peek(key)
            8 -> Operation.Invalidate(key)
            9, 10 -> Operation.Wait(edgeCaseInt(0..11).toLong())
            else -> Operation.Clear
        }
    }

    private data class Entry(val value: Int, val usedAt: Instant)

    private class Model(private val size: Int, private val duration: Duration) {
        // Ordered from least to most recently used
        private val entries = LinkedHashMap<Int, Entry>()

        // An expired entry is removed when it is read
        fun read(key: Int, now: Instant, markAsUsed: Boolean): Int? {
            val entry = entries[key] ?: return null
            if (Duration.between(entry.usedAt, now) > duration) {
                entries.remove(key)
                return null
            }
            if (markAsUsed) put(key, entry.value, now)
            return entry.value
        }

        fun put(key: Int, value: Int, now: Instant) {
            entries.remove(key)
            entries[key] = Entry(value, now)
            if (entries.size > size) entries.remove(entries.keys.first())
        }

        fun remove(key: Int) {
            entries.remove(key)
        }

        fun clear() = entries.clear()
    }

    @Test
    fun `the cache holds the same entries as an LRU model with expiry`() {
        checkThat(system {
            val clock = TestClock()
            clock to MemoryLRUCache<Int, Int>(size, duration, clock)
        })
            .behavesLike { Model(size, duration) }
            .underRandomOperations { operation() }
            .whenApplying { model, (clock, cache), operation ->
                runBlocking {
                    val now = clock.now
                    when (operation) {
                        is Operation.Put -> {
                            cache.put(operation.key, operation.value)
                            model.put(operation.key, operation.value, now)
                            true
                        }

                        is Operation.Get -> cache.get(operation.key) == model.read(operation.key, now, true)

                        is Operation.GetOrPut -> {
                            val cached = model.read(operation.key, now, true)
                            if (cached == null) model.put(operation.key, operation.value, now)
                            cache.getOrPut(operation.key) { operation.value } == (cached ?: operation.value)
                        }

                        is Operation.Peek -> cache.peek(operation.key) == model.read(operation.key, now, false)

                        is Operation.Invalidate -> {
                            cache.invalidate(operation.key)
                            model.remove(operation.key)
                            true
                        }

                        is Operation.Wait -> {
                            clock.now = now.plusSeconds(operation.seconds)
                            true
                        }

                        Operation.Clear -> {
                            cache.clear()
                            model.clear()
                            true
                        }
                    }
                }
            }
    }
}
