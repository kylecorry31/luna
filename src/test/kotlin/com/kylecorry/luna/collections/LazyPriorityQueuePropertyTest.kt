package com.kylecorry.luna.collections

import com.kylecorry.lynx.edgeInt
import com.kylecorry.lynx.forRandom
import com.kylecorry.lynx.system
import org.junit.jupiter.api.Test
import java.util.concurrent.CyclicBarrier
import kotlin.concurrent.thread
import kotlin.random.Random

/**
 * A priority queue which can be added to without blocking.
 * Generated: random sequences of operations compared to a sorted list, and amounts of work for threads
 * which add to and clear the queue at the same time.
 */
class LazyPriorityQueuePropertyTest {

    private sealed interface Operation {
        data class Enqueue(val value: Int) : Operation
        data class Dequeue(val count: Int) : Operation
        data object Reverse : Operation
        data object Clear : Operation
    }

    // Enqueues are the most common, so the queue has something in it
    private fun Random.operation(): Operation {
        return when (nextInt(7)) {
            0, 1, 2 -> Operation.Enqueue(edgeInt(0..4))
            3, 4 -> Operation.Dequeue(edgeInt(0..4))
            5 -> Operation.Reverse
            else -> Operation.Clear
        }
    }

    // A queue whose priority order can be flipped
    private class ReversibleQueue {
        var reversed = false
        val queue = LazyPriorityQueue<Int>(10) { a, b ->
            if (reversed) b.compareTo(a) else a.compareTo(b)
        }
    }

    @Test
    fun `items are dequeued in priority order`() {
        system { ReversibleQueue() }
            .behavesLike { mutableListOf<Int>() }
            .forRandomSequences(
                of = { operation() }
            ) { items, system, operation ->
                val queue = system.queue
                val isCorrect = when (operation) {
                    is Operation.Enqueue -> {
                        items.add(operation.value)
                        queue.enqueue(operation.value)
                        true
                    }

                    is Operation.Dequeue -> {
                        if (system.reversed) items.sortDescending() else items.sort()
                        val expected = items.take(operation.count)
                        items.subList(0, expected.size).clear()
                        queue.dequeue(operation.count) == expected
                    }

                    Operation.Reverse -> {
                        system.reversed = !system.reversed
                        queue.recalculatePriorities()
                        true
                    }

                    Operation.Clear -> {
                        items.clear()
                        queue.clear()
                        true
                    }
                }
                isCorrect && queue.count() == items.size
            }
    }

    private data class Work(val enqueues: Int, val clears: Int)

    private fun Random.work() = Work(edgeInt(1..200), edgeInt(1..50))

    // The threads do not interleave the same way twice, so a seed does not replay a failure
    @Test
    fun `the count matches the items left after enqueueing and clearing at the same time`() {
        forRandom(500, maxShrinks = 0) { work() }.holds { work ->
            val queue = LazyPriorityQueue<Int>(10, naturalOrder())
            val start = CyclicBarrier(2)
            val enqueuer = thread {
                start.await()
                repeat(work.enqueues) { queue.enqueue(it) }
            }
            val clearer = thread {
                start.await()
                repeat(work.clears) { queue.clear() }
            }
            enqueuer.join()
            clearer.join()
            queue.count() == queue.dequeue(work.enqueues).size
        }
    }
}
