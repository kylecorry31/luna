package com.kylecorry.luna.concurrency

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.CoroutineContext

class CoroutineQueueRunner(
    private val queueSize: Int = 1,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val dispatcher: CoroutineContext = Dispatchers.Default,
    private val ignoreExceptions: Boolean = false,
    private val queuePolicy: BufferOverflow = BufferOverflow.DROP_LATEST
) {
    private class TaskQueue(size: Int, policy: BufferOverflow) {
        val channel = Channel<suspend () -> Unit>(size, policy)

        /** True when there are no queued or running tasks */
        var isIdle = true
    }

    private val lock = Any()
    private val replaceMutex = Mutex()
    private var queue = TaskQueue(queueSize, queuePolicy)
    private var consumerJob: Job = launchConsumer(queue)

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun launchConsumer(queue: TaskQueue): Job {
        return scope.launch {
            for (task in queue.channel) {
                try {
                    withContext(dispatcher) {
                        task.invoke()
                    }
                } catch (e: Exception) {
                    if (!ignoreExceptions) {
                        throw e
                    }
                }
                synchronized(lock) {
                    queue.isIdle = queue.channel.isEmpty
                }
            }
        }
    }

    suspend fun enqueue(task: suspend () -> Unit): Boolean {
        return synchronized(lock) { send(task) }
    }

    suspend fun replace(task: suspend () -> Unit) {
        replaceMutex.withLock {
            cancelAndJoin()
            enqueue(task)
        }
    }

    suspend fun skipIfRunning(task: suspend () -> Unit): Boolean {
        return synchronized(lock) {
            activeQueue().isIdle && send(task)
        }
    }

    suspend fun cancelAndJoin() {
        val job = synchronized(lock) { consumerJob }
        job.cancelAndJoin()
        synchronized(lock) { queue.channel.close() }
    }

    fun cancel() {
        synchronized(lock) {
            consumerJob.cancel()
            queue.channel.close()
        }
    }

    private fun send(task: suspend () -> Unit): Boolean {
        val queue = activeQueue()
        val wasIdle = queue.isIdle
        // This must be set first since the task may complete during the send (ex. an unconfined dispatcher)
        queue.isIdle = false
        val wasSent = queue.channel.trySend(task).isSuccess
        if (!wasSent) {
            queue.isIdle = wasIdle
        }
        return wasSent
    }

    private fun activeQueue(): TaskQueue {
        if (!consumerJob.isActive) {
            queue = TaskQueue(queueSize, queuePolicy)
            consumerJob = launchConsumer(queue)
        }
        return queue
    }
}
