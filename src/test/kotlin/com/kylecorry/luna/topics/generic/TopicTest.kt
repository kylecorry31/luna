package com.kylecorry.luna.topics.generic

import org.junit.jupiter.api.Assertions.assertTrue
import java.util.Optional
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.util.*
import java.util.concurrent.atomic.AtomicBoolean

class TopicTest {

    @Test
    fun canPublish() {
        var value: Int? = null
        val subscriber: (Int) -> Boolean = {
            value = it
            true
        }

        val topic = Topic<Int>()

        topic.subscribe(subscriber)

        topic.publish(1)
        assertEquals(1, value)
        assertEquals(1, topic.value.get())

        topic.publish(2)
        assertEquals(2, value)
        assertEquals(2, topic.value.get())
    }

    @Test
    fun canHaveDefaultValue() {
        val topic = Topic(defaultValue = Optional.of(1))
        assertEquals(1, topic.value.get())
    }

    @Test
    fun canMap() {
        var value: Int? = null
        val subscriber: (Int) -> Boolean = {
            value = it
            true
        }

        val topic = Topic<Int>()
        val mapped = topic.map { it * 2 }

        mapped.subscribe(subscriber)

        topic.publish(1)
        assertEquals(2, value)

        topic.publish(2)
        assertEquals(4, value)
    }

    @Test
    fun canSuspendMap() = runBlocking {
        var value: Int? = null
        val subscriber: (Int) -> Boolean = {
            value = it
            true
        }

        val topic = Topic<Int>()
        val mapped = topic.suspendMap { it * 2 }

        mapped.subscribe(subscriber)

        topic.publish(1)
        delay(20)
        assertEquals(2, value)

        topic.publish(2)
        delay(20)
        assertEquals(4, value)
    }

    @Test
    fun canTap() {
        var value: Int? = null
        val subscriber: (Int) -> Boolean = {
            true
        }

        val topic = Topic<Int>()
        val mapped = topic.tap { value = 2 }

        mapped.subscribe(subscriber)

        topic.publish(1)
        assertEquals(2, value)

        topic.publish(2)
        assertEquals(2, value)
    }

    @Test
    fun canFilter() {
        var value: Int? = null
        val subscriber: (Int) -> Boolean = {
            value = it
            true
        }

        val topic = Topic<Int>()
        val mapped = topic.filter { it % 2 == 0 }

        mapped.subscribe(subscriber)

        topic.publish(1)
        assertEquals(null, value)

        topic.publish(2)
        assertEquals(2, value)
    }

    @Test
    fun canDistinct() {
        var value: Int? = null
        var count = 0
        val subscriber: (Int) -> Boolean = {
            value = it
            count++
            true
        }

        val topic = Topic<Int>()
        val mapped = topic.distinct()

        mapped.subscribe(subscriber)

        topic.publish(1)
        topic.publish(1)
        topic.publish(1)
        assertEquals(1, value)
        assertEquals(1, count)

        topic.publish(2)
        topic.publish(2)
        assertEquals(2, value)
        assertEquals(2, count)

        topic.publish(1)
        assertEquals(1, value)
        assertEquals(3, count)

    }


    @Test
    fun canReplay() {
        var value: Int? = null
        val subscriber: (Int) -> Boolean = {
            value = it
            true
        }

        val topic = Topic<Int>()
        val mapped = topic.replay()

        mapped.subscribe { true }
        topic.publish(1)

        mapped.subscribe(subscriber)
        assertEquals(1, value)

        topic.publish(2)
        assertEquals(2, value)
    }

    @Test
    fun canCollect() {
        var value: List<Int>? = null
        val subscriber: (List<Int>) -> Boolean = {
            value = it
            true
        }

        val topic = Topic<Int>()
        val mapped = topic.collect(2, 5)

        mapped.subscribe(subscriber)

        topic.publish(1)
        assertEquals(null, value)

        topic.publish(2)
        assertEquals(listOf(1, 2), value)

        topic.publish(3)
        assertEquals(listOf(1, 2, 3), value)

        topic.publish(4)
        assertEquals(listOf(1, 2, 3, 4), value)

        topic.publish(5)
        assertEquals(listOf(1, 2, 3, 4, 5), value)

        topic.publish(6)
        assertEquals(listOf(2, 3, 4, 5, 6), value)
    }

    @Test
    fun canChainOperators() {
        var value: Int? = null
        var count = 0
        val subscriber: (Int) -> Boolean = {
            value = it
            count++
            true
        }

        val topic = Topic<Int>()
        val mapped = topic
            .map {
                it * 2
            }
            .filter {
                it % 3 == 0
            }
            .distinct()

        mapped.subscribe(subscriber)

        topic.publish(1)
        assertEquals(0, count)
        assertEquals(null, value)

        topic.publish(3)
        assertEquals(1, count)
        assertEquals(6, value)

        topic.publish(3)
        assertEquals(1, count)
        assertEquals(6, value)

        topic.publish(5)
        assertEquals(1, count)
        assertEquals(6, value)

        topic.publish(6)
        assertEquals(2, count)
        assertEquals(12, value)

        topic.publish(3)
        assertEquals(3, count)
        assertEquals(6, value)
    }

    @Test
    fun canReadWhenASubscriberPublishes() = runBlocking {
        val topic = Topic<Int>()
        val republished = AtomicBoolean(false)
        topic.subscribe { value ->
            if (republished.compareAndSet(false, true)) {
                topic.publish(value + 1)
            }
            true
        }

        val read = async { topic.read() }
        delay(50)
        topic.publish(1)

        // The re-entrant publish resumes the read first, and the outer publish must not resume it again
        assertEquals(2, withTimeout(1000) { read.await() })
    }

    @Test
    fun canReadWhenPublishedConcurrently() = runBlocking {
        repeat(100) {
            val topic = Topic<Int>()
            val read = async(Dispatchers.Default) { topic.read() }
            delay(10)
            val publishers = (0 until 4).map { value ->
                async(Dispatchers.Default) { topic.publish(value) }
            }
            publishers.awaitAll()
            withTimeout(1000) { read.await() }
        }
    }

    @Test
    fun canGetOrNull() {
        val topic = Topic<Int>()
        assertEquals(null, topic.getOrNull())

        topic.publish(5)
        assertEquals(5, topic.getOrNull())
    }

    @Test
    fun replayUsesTheCurrentValueOfTheSource() {
        val topic = Topic(defaultValue = Optional.of(1))
        val replayed = topic.map { it * 10 }.distinct().tap { }.filter { it > 0 }.replay()
        val values = mutableListOf<Int>()
        val subscriber: (Int) -> Boolean = { values.add(it) }

        topic.publish(2)
        assertEquals(20, replayed.value.get())
        replayed.subscribe(subscriber)
        assertEquals(listOf(20), values)

        replayed.unsubscribe(subscriber)
        topic.publish(3)
        assertEquals(30, replayed.value.get())
        replayed.subscribe(subscriber)
        topic.publish(4)
        assertEquals(listOf(20, 30, 40), values)
    }

    @Test
    fun distinctPublishesAChangeBackToAnOldValue() {
        val topic = Topic(defaultValue = Optional.of(1))
        val distinct = topic.distinct()
        val values = mutableListOf<Int>()

        topic.publish(2)
        distinct.subscribe { values.add(it) }
        topic.publish(1)

        assertEquals(listOf(1), values)
    }

    @Test
    fun filterValueMatchesThePredicate() {
        val topic = Topic(defaultValue = Optional.of(1))
        val filtered = topic.filter { it > 5 }
        assertEquals(null, filtered.getOrNull())

        val subscriber: (Int) -> Boolean = { true }
        filtered.subscribe(subscriber)
        topic.publish(6)
        topic.publish(2)
        filtered.unsubscribe(subscriber)

        assertEquals(6, filtered.getOrNull())
    }

    @Test
    fun mapsAreNotRecomputedWhileSubscribed() {
        val topic = Topic(defaultValue = Optional.of(1))
        var calls = 0
        val mapped = topic.map {
            calls++
            it
        }
        mapped.subscribe { true }
        calls = 0

        topic.publish(2)

        assertEquals(2, mapped.getOrNull())
        assertEquals(1, calls)
    }

    @Test
    fun readingAReplayedValueStopsTheSource() = runBlocking {
        var isStarted = false
        val topic = Topic.lazy({ isStarted = true }, { isStarted = false }, Optional.of(1))

        assertEquals(1, topic.replay().read())

        assertEquals(false, isStarted)
    }

    @Test
    fun canSuspendMapAfterAnException() = runBlocking {
        val topic = Topic<Int>()
        val mapped = topic.suspendMap {
            check(it != 1)
            it
        }
        mapped.subscribe { true }

        topic.publish(1)
        delay(50)
        topic.publish(2)
        delay(50)

        assertEquals(2, mapped.getOrNull())
    }

    @Test
    fun valueIsCurrentAfterASubscriberLeavesWhileSubscribing() {
        val topic = Topic(defaultValue = Optional.of(1))
        // The source publishes 1 while being subscribed to, which differs from the initial value
        val mapped = TopicOperator<Int, Int>(
            topic.replay(),
            currentValue = { topic.value }
        ) { result, _, value -> result.publish(value) }

        mapped.subscribe { false }
        topic.publish(2)

        assertEquals(2, mapped.getOrNull())
    }

    @Test
    fun keepsAValuePublishedWhileSubscribing() {
        val topic = Topic(defaultValue = Optional.of(1))
        val collected = topic.replay().collect()

        collected.subscribe { true }

        assertEquals(listOf(1, 1), collected.getOrNull())
    }

    @Test
    fun collectStartsWithTheCurrentValueWhenItIsEnoughHistory() {
        val topic = Topic<Int>(defaultValue = Optional.of(1))

        assertEquals(listOf(1), topic.collect(minHistory = 1).value.get())
        assertTrue(topic.collect(minHistory = 2).value.isEmpty)
    }
}
