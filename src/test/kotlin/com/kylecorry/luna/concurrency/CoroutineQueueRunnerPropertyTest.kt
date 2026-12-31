package com.kylecorry.luna.concurrency

import com.kylecorry.luna.test_utils.ManualDispatcher
import com.kylecorry.lynx.anyElement
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyList
import com.kylecorry.lynx.anyPair
import com.kylecorry.lynx.checkThat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.jupiter.api.Test

/**
 * Running tasks one at a time, with replacing and cancelling.
 * Generated: random sequences of calls, mixed with tasks finishing and coroutines being given a chance
 * to run. A cancelled task keeps running until it is finished, like one which is still cleaning up.
 * The queue is large enough that nothing is dropped, except where its size is generated too.
 */
class CoroutineQueueRunnerPropertyTest {

    private enum class Operation { Enqueue, SkipIfRunning, Replace, Cancel, Finish, Run }

    private fun anyOperations() = anyList(anyElement(Operation.entries), 0..30)

    // Small sizes, so the queue is often full
    private fun anySizedQueueOperations() = anyPair(anyInt(0, 3), anyOperations())

    private class Task(val id: Int) {
        val finish = CompletableDeferred<Unit>()
    }

    private class Result(
        /** The most tasks which were running at the same time */
        val maxRunning: Int,
        /** Tasks accepted since the last cancel or replace (including the replacement), in order */
        val expected: List<Int>,
        /** Every task which started, in order */
        val started: List<Int>
    )

    private fun run(operations: List<Operation>, queueSize: Int = 100): Result {
        val dispatcher = ManualDispatcher()
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        val runner = CoroutineQueueRunner(queueSize = queueSize, scope = scope, dispatcher = dispatcher)
        val running = mutableListOf<Task>()
        val started = mutableListOf<Int>()
        val expected = mutableListOf<Int>()
        var maxRunning = 0
        var nextId = 0

        fun work(task: Task): suspend () -> Unit = {
            running.add(task)
            started.add(task.id)
            maxRunning = maxOf(maxRunning, running.size)
            try {
                task.finish.await()
            } finally {
                withContext(NonCancellable) { task.finish.await() }
                running.remove(task)
            }
        }

        fun finishRunningTasks() {
            running.toList().forEach { it.finish.complete(Unit) }
        }

        runBlocking {
            operations.forEach { operation ->
                when (operation) {
                    Operation.Enqueue -> {
                        val task = Task(nextId++)
                        if (runner.enqueue(work(task))) expected.add(task.id)
                    }

                    Operation.SkipIfRunning -> {
                        val task = Task(nextId++)
                        if (runner.skipIfRunning(work(task))) expected.add(task.id)
                    }

                    Operation.Replace -> {
                        val task = Task(nextId++)
                        expected.clear()
                        expected.add(task.id)
                        scope.launch(start = CoroutineStart.UNDISPATCHED) { runner.replace(work(task)) }
                    }

                    Operation.Cancel -> {
                        expected.clear()
                        runner.cancel()
                    }

                    Operation.Finish -> finishRunningTasks()
                    Operation.Run -> dispatcher.runUntilIdle()
                }
            }
        }

        do {
            finishRunningTasks()
            dispatcher.runUntilIdle()
        } while (running.isNotEmpty())

        return Result(maxRunning, expected, started)
    }

    @Test
    fun `at most one task runs at a time`() {
        checkThat(anyOperations()).satisfies { operations ->
            run(operations).maxRunning <= 1
        }
    }

    @Test
    fun `every task accepted since the last cancel or replace runs in order`() {
        checkThat(anyOperations()).satisfies { operations ->
            val result = run(operations)
            result.started.filter { it in result.expected } == result.expected
        }
    }

    @Test
    fun `a task is accepted only if it will run`() {
        checkThat(anySizedQueueOperations()).satisfies { queueSize, operations ->
            val result = run(operations, queueSize)
            result.started.filter { it in result.expected } == result.expected
        }
    }
}
