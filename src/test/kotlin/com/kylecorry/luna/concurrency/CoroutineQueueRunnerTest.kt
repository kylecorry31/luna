package com.kylecorry.luna.concurrency

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext

class CoroutineQueueRunnerTest {

    @Test
    fun testReplace() = runBlocking {
        val runner = CoroutineQueueRunner()

        var task1Complete = false
        var task2Complete = false

        runner.replace {
            delay(50)
            task1Complete = true
        }

        delay(10)

        runner.replace {
            delay(50)
            task2Complete = true
        }

        delay(150)

        assertEquals(false, task1Complete)
        assertEquals(true, task2Complete)
    }

    @Test
    fun testSkipIfRunning() = runBlocking {
        val runner = CoroutineQueueRunner()

        var task1Complete = false
        var task2Complete = false

        runner.skipIfRunning {
            delay(50)
            task1Complete = true
        }

        delay(10)

        runner.skipIfRunning {
            delay(50)
            task2Complete = true
        }

        delay(150)

        assertEquals(true, task1Complete)
        assertEquals(false, task2Complete)
    }

    @Test
    fun testCancel() = runBlocking {
        val runner = CoroutineQueueRunner()

        var task1Complete = false

        runner.skipIfRunning {
            delay(50)
            task1Complete = true
        }
        runner.cancelAndJoin()

        delay(150)

        assertEquals(false, task1Complete)
    }

    @Test
    fun testEnqueue() = runBlocking {
        val runner = CoroutineQueueRunner(1)

        var task1Complete = false
        var task2Complete = false
        var task3Complete = false

        runner.enqueue {
            delay(50)
            task1Complete = true
        }

        delay(10)

        runner.enqueue {
            delay(50)
            task2Complete = true
        }

        delay(10)

        runner.enqueue {
            delay(50)
            task3Complete = true
        }

        delay(200)

        assertEquals(true, task1Complete)
        assertEquals(true, task2Complete)
        assertEquals(false, task3Complete)
    }

    @Test
    fun testCancelWithQueue() = runBlocking {
        val runner = CoroutineQueueRunner(1)

        var task1Complete = false
        var task2Complete = false
        var task3Complete = false

        runner.enqueue {
            delay(50)
            task1Complete = true
        }

        delay(10)

        runner.enqueue {
            delay(50)
            task2Complete = true
        }

        delay(10)

        runner.enqueue {
            delay(50)
            task3Complete = true
        }

        runner.cancelAndJoin()

        delay(200)

        assertEquals(false, task1Complete)
        assertEquals(false, task2Complete)
        assertEquals(false, task3Complete)
    }

    @Test
    fun testRunWithExceptionNotIgnored() = runBlocking {
        val runner = CoroutineQueueRunner(2)

        var task1Complete = false
        var task2Complete = false
        var task3Complete = false

        runner.enqueue {
            delay(50)
            task1Complete = true
        }

        delay(10)

        runner.enqueue {
            delay(50)
            task2Complete = true
            throw Exception("Test")
        }

        delay(10)

        runner.enqueue {
            delay(50)
            task3Complete = true
        }

        delay(200)

        assertEquals(true, task1Complete)
        assertEquals(true, task2Complete)
        assertEquals(false, task3Complete)
    }

    @Test
    fun testRunWithExceptionsIgnored() = runBlocking {
        val runner = CoroutineQueueRunner(2, ignoreExceptions = true)

        var task1Complete = false
        var task2Complete = false
        var task3Complete = false

        runner.enqueue {
            delay(50)
            task1Complete = true
        }

        delay(10)

        runner.enqueue {
            delay(50)
            task2Complete = true
            throw Exception("Test")
        }

        delay(10)

        runner.enqueue {
            delay(50)
            task3Complete = true
        }

        delay(200)

        assertEquals(true, task1Complete)
        assertEquals(true, task2Complete)
        assertEquals(true, task3Complete)
    }

    @Test
    fun canEnqueueAfterCancel() = runBlocking {
        val runner = CoroutineQueueRunner(1)

        var task1Complete = false
        var task2Complete = false

        runner.enqueue {
            delay(50)
            task1Complete = true
        }

        delay(10)

        runner.cancelAndJoin()

        runner.enqueue {
            delay(50)
            task2Complete = true
        }

        delay(200)

        assertEquals(false, task1Complete)
        assertEquals(true, task2Complete)
    }


    @Test
    fun keepsTheQueuePolicyAfterTheConsumerRestarts() = runBlocking {
        val runner = CoroutineQueueRunner(queueSize = 1, queuePolicy = BufferOverflow.DROP_LATEST)
        runner.cancelAndJoin()

        // The consumer is restarted by the first enqueue, which must not fall back to a suspending
        // channel - a full queue drops the latest task instead of rejecting it.
        assertEquals(true, runner.enqueue { delay(100) })
        assertEquals(true, runner.enqueue { delay(100) })
        assertEquals(true, runner.enqueue { delay(100) })

        runner.cancelAndJoin()
    }

    @Test
    fun doesNotLoseTasksWhenEnqueuedConcurrentlyAfterCancel() = runBlocking {
        repeat(50) {
            val runner = CoroutineQueueRunner(queueSize = 16)
            runner.cancelAndJoin()

            val completed = AtomicInteger(0)
            // Every enqueue races to restart the consumer, and each accepted task must run on the
            // channel its consumer is reading from.
            (0 until 8).map {
                async(Dispatchers.Default) {
                    runner.enqueue { completed.incrementAndGet() }
                }
            }.awaitAll()

            delay(100)
            assertEquals(8, completed.get())
            runner.cancelAndJoin()
        }
    }

    @Test
    fun runsTasksAfterAnException() = runBlocking {
        val runner = CoroutineQueueRunner()
        val didRun = CompletableDeferred<Unit>()

        runner.enqueue { throw IllegalStateException("Test exception") }
        delay(100)
        assertTrue(runner.enqueue { didRun.complete(Unit) })

        withTimeout(1000) { didRun.await() }
    }

    @Test
    fun skipIfRunningOnlyAcceptsOneConcurrentTask() = runBlocking(Dispatchers.Default) {
        repeat(300) {
            val runner = CoroutineQueueRunner(queueSize = 2)
            val runs = AtomicInteger(0)
            val release = CompletableDeferred<Unit>()

            val accepted = (0..<4).map {
                async {
                    runner.skipIfRunning {
                        runs.incrementAndGet()
                        release.await()
                    }
                }
            }.awaitAll()

            assertEquals(1, accepted.count { it })
            release.complete(Unit)
            runner.cancelAndJoin()
            assertTrue(runs.get() <= 1)
        }
    }

    @Test
    fun skipIfRunningSkipsWhileAnEnqueuedTaskIsStarting() = runBlocking(Dispatchers.Default) {
        repeat(300) {
            val runner = CoroutineQueueRunner(queueSize = 2)
            val release = CompletableDeferred<Unit>()

            runner.enqueue { release.await() }
            repeat(20) {
                assertFalse(runner.skipIfRunning {})
            }

            release.complete(Unit)
            runner.cancelAndJoin()
        }
    }

    @Test
    fun skipIfRunningSkipsWhileTasksAreQueued() = runBlocking {
        val runner = CoroutineQueueRunner(queueSize = 2)
        val first = CompletableDeferred<Unit>()
        val secondStarted = CompletableDeferred<Unit>()

        runner.enqueue { first.await() }
        runner.enqueue {
            secondStarted.complete(Unit)
            awaitCancellation()
        }
        first.complete(Unit)

        withTimeout(1000) { secondStarted.await() }
        assertFalse(runner.skipIfRunning {})
        runner.cancelAndJoin()
    }

    @Test
    fun skipIfRunningAcceptsATaskOnceIdle() = runBlocking {
        val runner = CoroutineQueueRunner()
        repeat(3) {
            val didRun = CompletableDeferred<Unit>()
            assertTrue(runner.skipIfRunning { didRun.complete(Unit) })
            withTimeout(1000) { didRun.await() }
            delay(20)
        }
    }

    @Test
    fun skipIfRunningAcceptsATaskAfterCancel() = runBlocking {
        val runner = CoroutineQueueRunner()
        val didRun = CompletableDeferred<Unit>()

        runner.skipIfRunning { awaitCancellation() }
        delay(20)
        runner.cancel()

        assertTrue(runner.skipIfRunning { didRun.complete(Unit) })
        withTimeout(1000) { didRun.await() }
    }

    @Test
    fun skipIfRunningAcceptsTasksThatCompleteImmediately() = runBlocking {
        val runner = CoroutineQueueRunner(
            scope = CoroutineScope(Dispatchers.Unconfined),
            dispatcher = Dispatchers.Unconfined
        )
        var runs = 0

        repeat(3) { assertTrue(runner.skipIfRunning { runs++ }) }

        assertEquals(3, runs)
    }

    @Test
    fun rejectedTasksDoNotMakeTheRunnerBusy() = runBlocking {
        val release = CompletableDeferred<Unit>()
        val runner = CoroutineQueueRunner(queueSize = 0, queuePolicy = BufferOverflow.SUSPEND)
        delay(50)

        assertTrue(runner.enqueue { release.await() })
        assertFalse(runner.enqueue { })
        assertFalse(runner.skipIfRunning { })
        release.complete(Unit)
        delay(50)

        assertTrue(runner.skipIfRunning { })
    }

    @Test
    fun runnerIsIdleAfterATaskIsRejected() = runBlocking {
        val pending = ArrayDeque<Runnable>()
        val dispatcher = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) {
                pending.add(block)
            }
        }
        val runner = CoroutineQueueRunner(
            queueSize = 0,
            scope = CoroutineScope(dispatcher),
            queuePolicy = BufferOverflow.SUSPEND
        )

        // Without a buffer, tasks are rejected until the consumer starts
        assertFalse(runner.enqueue { })
        pending.removeFirst().run()

        assertTrue(runner.skipIfRunning { })
    }
}
