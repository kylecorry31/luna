package com.kylecorry.luna.collections

import java.util.PriorityQueue
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

class LazyPriorityQueue<T : Any>(initialCapacity: Int, comparator: Comparator<T>) {
    private val stagingQueue = ConcurrentLinkedQueue<T>()
    private val priorityQueue = PriorityQueue(initialCapacity, comparator)
    private val count = AtomicInteger(0)
    private val stagedCount = AtomicInteger(0)
    private val priorityQueueLock = ReentrantLock()

    @Volatile
    private var prioritiesChanged = false

    /**
     * Enqueue an item into the priority queue.
     */
    fun enqueue(item: T) {
        stagingQueue.add(item)
        count.incrementAndGet()
        stagedCount.incrementAndGet()
    }

    /**
     * Recalculate the priorities during the next dequeue
     */
    fun recalculatePriorities() {
        prioritiesChanged = true
    }

    /**
     * Dequeue the highest priority items from the queue
     */
    fun dequeue(count: Int = 1): List<T> = priorityQueueLock.withLock {
        // Read the staging queue
        val stagedItems = (0 until stagedCount.get()).mapNotNull {
            val item = stagingQueue.poll()
            if (item != null) {
                stagedCount.decrementAndGet()
            }
            item
        }

        // Reprioritize
        if (prioritiesChanged) {
            // Clear the flag first, so if this changes it will get picked up on the next dequeue
            prioritiesChanged = false
            val originalItems = priorityQueue.toList()
            priorityQueue.clear()
            priorityQueue.addAll(originalItems)
        }

        // Prioritize the new items
        priorityQueue.addAll(stagedItems)

        // Dequeue
        return (0 until count).mapNotNull {
            val item = priorityQueue.poll()
            if (item != null) {
                this.count.decrementAndGet()
            }
            item
        }
    }

    /**
     * Clear the queue
     */
    fun clear() = priorityQueueLock.withLock {
        // The counts are reduced by what is removed, since items may be enqueued while this runs
        var removed = priorityQueue.size
        repeat(stagingQueue.size) {
            if (stagingQueue.poll() != null) {
                stagedCount.decrementAndGet()
                removed++
            }
        }
        priorityQueue.clear()
        count.addAndGet(-removed)
        prioritiesChanged = false
    }

    fun count(): Int {
        return count.get().coerceAtLeast(0)
    }

}
