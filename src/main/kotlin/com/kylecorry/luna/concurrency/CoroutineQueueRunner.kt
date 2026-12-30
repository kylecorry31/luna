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
        val channel: Channel<suspend () -> Unit> = createChannel(size, policy)

        /** True when there are no queued or running tasks */
        var isIdle = true

        // A DROP_LATEST channel reports a dropped task as sent. A suspending channel drops the same
        // tasks when only trySend is used, but reports it.
        private fun createChannel(size: Int, policy: BufferOverflow): Channel<suspend () -> Unit> {
            // A CONFLATED size only allows SUSPEND, so it is left for the channel to reject
            if (policy != BufferOverflow.DROP_LATEST || size == Channel.CONFLATED) {
                return Channel(size, policy)
            }
            // A dropping channel always has room for at least one task
            val hasNoSize = size == Channel.RENDEZVOUS || size == Channel.BUFFERED
            return Channel(if (hasNoSize) 1 else size)
        }
    }

    private val lock = Any()

    // Held while consuming, so a new consumer waits for a cancelled one to finish its task
    private val consumerMutex = Mutex()
    private var queue = TaskQueue(queueSize, queuePolicy)
    private var consumerJob: Job = launchConsumer(queue)

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun launchConsumer(queue: TaskQueue): Job {
        return scope.launch {
            consumerMutex.withLock {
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
    }

    /**
     * Queues [task], returning false if it was dropped because the queue is full
     */
    suspend fun enqueue(task: suspend () -> Unit): Boolean {
        return synchronized(lock) { send(task) }
    }

    /**
     * Cancels every task and runs [task] instead, returning once the cancelled tasks have finished
     */
    suspend fun replace(task: suspend () -> Unit) {
        // Queued in the same step as the cancel, so nothing can get in ahead of the replacement
        val cancelled = synchronized(lock) {
            cancelConsumer().also { send(task) }
        }
        cancelled.join()
    }

    suspend fun skipIfRunning(task: suspend () -> Unit): Boolean {
        return synchronized(lock) {
            activeQueue().isIdle && send(task)
        }
    }

    suspend fun cancelAndJoin() {
        synchronized(lock) { cancelConsumer() }.join()
    }

    fun cancel() {
        synchronized(lock) { cancelConsumer() }
    }

    private fun cancelConsumer(): Job {
        consumerJob.cancel()
        queue.channel.close()
        return consumerJob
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
