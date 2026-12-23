package com.kylecorry.luna.time

import org.junit.jupiter.params.provider.EnumSource
import org.junit.jupiter.params.ParameterizedTest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.milliseconds

class CoroutineTimerTest {

    @Test
    fun testOnceRunsAction() = runBlocking {
        val didRun = AtomicBoolean(false)
        val timer = CoroutineTimer(scope = this, observeOn = Dispatchers.Default) {
            didRun.set(true)
        }

        timer.once(120)

        delay(30.milliseconds)
        assertFalse(didRun.get())

        delay(130.milliseconds)
        assertTrue(didRun.get())

        timer.stop()
    }

    @Test
    fun testStopPreventsPendingOnce() = runBlocking {
        val didRun = AtomicBoolean(false)
        val timer = CoroutineTimer(scope = this, observeOn = Dispatchers.Default) {
            didRun.set(true)
        }

        timer.once(100)
        delay(20.milliseconds)
        timer.stop()

        delay(120.milliseconds)
        assertFalse(didRun.get())
    }

    @Test
    fun testIntervalRunsRepeatedly() = runBlocking {
        val runs = AtomicInteger(0)
        val timer = CoroutineTimer(scope = this, observeOn = Dispatchers.Default) {
            runs.incrementAndGet()
        }

        timer.interval(20)
        delay(90.milliseconds)
        timer.stop()

        assertTrue(runs.get() >= 3)
    }

    @Test
    fun testIntervalWithSkipSkipsWhileActionIsRunning() = runBlocking {
        val runs = AtomicInteger(0)
        val timer = CoroutineTimer(
            scope = this,
            observeOn = Dispatchers.Default,
            actionBehavior = TimerActionBehavior.Skip
        ) {
            runs.incrementAndGet()
            delay(100.milliseconds)
        }

        timer.interval(20)
        delay(70.milliseconds)
        timer.stop()

        assertEquals(1, runs.get())
    }

    @Test
    fun testIntervalWithReplaceCancelsCurrentAction() = runBlocking {
        val cancellations = AtomicInteger(0)
        val timer = CoroutineTimer(
            scope = this,
            observeOn = Dispatchers.Default,
            actionBehavior = TimerActionBehavior.Replace
        ) {
            try {
                delay(100.milliseconds)
            } catch (e: CancellationException) {
                cancellations.incrementAndGet()
                throw e
            }
        }

        timer.interval(20)
        delay(80.milliseconds)
        timer.stop()

        assertTrue(cancellations.get() > 0)
    }

    @ParameterizedTest
    @EnumSource(TimerActionBehavior::class)
    fun testStopImmediatelyAfterStartPreventsTheAction(behavior: TimerActionBehavior) = runBlocking {
        val runs = AtomicInteger(0)
        val timers = (0..<200).map {
            CoroutineTimer(observeOn = Dispatchers.Default, actionBehavior = behavior) {
                runs.incrementAndGet()
            }
        }

        timers.forEachIndexed { i, timer ->
            if (i % 2 == 0) timer.once(20) else timer.interval(20, 20)
            timer.stop()
        }

        delay(150.milliseconds)
        assertEquals(0, runs.get())
    }

    @Test
    fun testIsRunning() = runBlocking {
        val timer = CoroutineTimer(observeOn = Dispatchers.Default) {}
        assertFalse(timer.isRunning())

        timer.once(20)
        assertTrue(timer.isRunning())
        delay(100.milliseconds)
        assertFalse(timer.isRunning())

        timer.interval(20)
        delay(50.milliseconds)
        assertTrue(timer.isRunning())
        timer.stop()
        assertFalse(timer.isRunning())
    }

    @Test
    fun testRestartReplacesThePendingAction() = runBlocking {
        val runs = AtomicInteger(0)
        val timers = (0..<200).map {
            CoroutineTimer(observeOn = Dispatchers.Default) { runs.incrementAndGet() }
        }

        timers.forEach {
            it.once(60_000)
            it.once(10)
        }
        delay(200.milliseconds)

        assertEquals(200, runs.get())
    }

    @Test
    fun testCanRestartAfterAnException() = runBlocking {
        val runs = AtomicInteger(0)
        val timer = CoroutineTimer(observeOn = Dispatchers.Default) {
            runs.incrementAndGet()
            throw IllegalStateException("Test exception")
        }

        timer.once(0)
        delay(100.milliseconds)
        timer.once(0)
        delay(100.milliseconds)

        assertEquals(2, runs.get())
    }

    @ParameterizedTest
    @EnumSource(TimerActionBehavior::class)
    fun testStopCancelsTheRunningAction(behavior: TimerActionBehavior) = runBlocking {
        val started = AtomicInteger(0)
        val completed = AtomicInteger(0)
        val timer = CoroutineTimer(observeOn = Dispatchers.Default, actionBehavior = behavior) {
            started.incrementAndGet()
            delay(100.milliseconds)
            completed.incrementAndGet()
        }

        timer.interval(1000)
        delay(50.milliseconds)
        timer.stop()
        delay(150.milliseconds)

        assertEquals(1, started.get())
        assertEquals(0, completed.get())
    }

    @ParameterizedTest
    @EnumSource(TimerActionBehavior::class)
    fun testActionsDoNotOverlap(behavior: TimerActionBehavior) = runBlocking {
        val running = AtomicInteger(0)
        val maxRunning = AtomicInteger(0)
        val timer = CoroutineTimer(observeOn = Dispatchers.Default, actionBehavior = behavior) {
            maxRunning.accumulateAndGet(running.incrementAndGet(), ::maxOf)
            Thread.sleep(15)
            running.decrementAndGet()
        }

        repeat(5) {
            timer.interval(5)
            delay(20.milliseconds)
        }
        timer.stop()

        assertEquals(1, maxRunning.get())
    }

    @Test
    fun testActionCanRestartTheTimer() = runBlocking {
        val runs = AtomicInteger(0)
        lateinit var timer: CoroutineTimer
        timer = CoroutineTimer(observeOn = Dispatchers.Default) {
            if (runs.incrementAndGet() < 3) {
                timer.once(5)
            }
        }

        timer.once(5)
        delay(150.milliseconds)

        assertEquals(3, runs.get())
    }
}
