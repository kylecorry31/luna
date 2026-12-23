package com.kylecorry.luna.time

import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import kotlin.coroutines.CoroutineContext

/**
 * A timer based on coroutine delays (based on uptime)
 * @param scope The scope to run the timer on
 * @param observeOn The context to observe the action on
 * @param actionBehavior The behavior to use when the action is already running when the timer is triggered (periodic only).
 * @param action The action to run
 */
class CoroutineTimer(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val observeOn: CoroutineContext = Dispatchers.Main,
    private val actionBehavior: TimerActionBehavior = TimerActionBehavior.Wait,
    private val action: suspend () -> Unit
) : ITimer {

    private val lock = Any()
    private val runMutex = Mutex()

    @Volatile
    private var job: Job? = null

    override fun interval(period: Duration, initialDelay: Duration) {
        interval(period.toMillis(), initialDelay.toMillis())
    }

    override fun interval(periodMillis: Long, initialDelayMillis: Long) {
        start {
            delay(initialDelayMillis)
            var actionJob: Job? = null
            while (isActive) {
                when (actionBehavior) {
                    TimerActionBehavior.Wait -> action()
                    TimerActionBehavior.Skip -> if (actionJob?.isActive != true) {
                        actionJob = launch { action() }
                    }
                    TimerActionBehavior.Replace -> {
                        actionJob?.cancelAndJoin()
                        actionJob = launch { action() }
                    }
                }
                delay(periodMillis)
            }
        }
    }

    override fun once(delay: Duration) {
        once(delay.toMillis())
    }

    override fun once(delayMillis: Long) {
        start {
            delay(delayMillis)
            action()
        }
    }

    override fun stop() {
        synchronized(lock) { job?.cancel() }
    }

    override fun isRunning(): Boolean {
        return job?.isActive == true
    }

    private fun start(block: suspend CoroutineScope.() -> Unit) {
        synchronized(lock) {
            job?.cancel()
            // The job is started after it is assigned so the action can always stop it
            val newJob = scope.launch(start = CoroutineStart.LAZY) {
                // A cancelled action may still be finishing
                runMutex.withLock {
                    withContext(observeOn, block)
                }
            }
            job = newJob
            newJob.start()
        }
    }
}
