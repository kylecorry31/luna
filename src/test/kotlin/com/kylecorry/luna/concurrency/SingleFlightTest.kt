package com.kylecorry.luna.concurrency

import org.junit.jupiter.api.Assertions.assertTrue
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.supervisorScope
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.util.concurrent.atomic.AtomicInteger

class SingleFlightTest {

    @Test
    fun sharesInFlightWorkForSameKey() = runBlocking {
        val singleFlight = SingleFlight<String, Int>()
        val calls = AtomicInteger(0)
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()

        val first = async {
            singleFlight.invoke("key") {
                calls.incrementAndGet()
                started.complete(Unit)
                release.await()
                42
            }
        }

        started.await()

        val followers = (0..<10).map {
            async {
                singleFlight.invoke("key") {
                    calls.incrementAndGet()
                    -1
                }
            }
        }

        release.complete(Unit)

        assertEquals(42, first.await())
        assertEquals(List(10) { 42 }, followers.awaitAll())
        assertEquals(1, calls.get())
    }

    @Test
    fun runsWorkSeparatelyForDifferentKeys() = runBlocking {
        val singleFlight = SingleFlight<String, Int>()
        val calls = AtomicInteger(0)
        val release = CompletableDeferred<Unit>()

        val first = async {
            singleFlight.invoke("first") {
                calls.incrementAndGet()
                release.await()
                1
            }
        }

        val second = async {
            singleFlight.invoke("second") {
                calls.incrementAndGet()
                release.await()
                2
            }
        }

        release.complete(Unit)

        assertEquals(1, first.await())
        assertEquals(2, second.await())
        assertEquals(2, calls.get())
    }

    @Test
    fun removesInFlightWorkAfterSuccess() = runBlocking {
        val singleFlight = SingleFlight<String, Int>()
        val calls = AtomicInteger(0)

        val first = singleFlight.invoke("key") {
            calls.incrementAndGet()
        }

        val second = singleFlight.invoke("key") {
            calls.incrementAndGet()
        }

        assertEquals(1, first)
        assertEquals(2, second)
        assertEquals(2, calls.get())
    }

    @Test
    fun sharesExceptionForSameKeyAndRemovesInFlightWorkAfterFailure() = runBlocking {
        supervisorScope {
            val singleFlight = SingleFlight<String, Int>()
            val calls = AtomicInteger(0)
            val expected = IllegalStateException("boom")
            val started = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()

            val first = async {
                runCatching {
                    singleFlight.invoke("key") {
                        calls.incrementAndGet()
                        started.complete(Unit)
                        release.await()
                        throw expected
                    }
                }.exceptionOrNull()
            }

            started.await()

            val followers = (0..<5).map {
                async {
                    runCatching {
                        singleFlight.invoke("key") {
                            calls.incrementAndGet()
                            -1
                        }
                    }.exceptionOrNull()
                }
            }

            release.complete(Unit)

            val failures = listOf(first.await()) + followers.awaitAll()
            failures.forEach {
                assertEquals(expected::class.java, it?.javaClass)
                assertEquals(expected.message, it?.message)
            }
            assertEquals(1, calls.get())

            val next = singleFlight.invoke("key") {
                calls.incrementAndGet()
            }

            assertEquals(2, next)
            assertEquals(2, calls.get())
        }
    }

    @Test
    fun allowsNullKeys() = runBlocking {
        val singleFlight = SingleFlight<String?, Int>()
        val calls = AtomicInteger(0)

        val result = singleFlight.invoke(null) {
            calls.incrementAndGet()
        }

        assertEquals(1, result)
        assertEquals(1, calls.get())
    }

    @Test
    fun waitersRetryWhenTheLeaderIsCancelled() = runBlocking {
        val singleFlight = SingleFlight<String, Int>()
        val calls = AtomicInteger(0)
        val started = CompletableDeferred<Unit>()

        val leader = launch {
            singleFlight.invoke("key") {
                started.complete(Unit)
                awaitCancellation()
            }
        }
        started.await()

        val waiters = (0..<5).map {
            async(start = CoroutineStart.UNDISPATCHED) {
                singleFlight.invoke("key") {
                    delay(20)
                    calls.incrementAndGet()
                }
            }
        }
        leader.cancel()

        assertEquals(List(5) { 1 }, withTimeout(2000) { waiters.awaitAll() })
    }

    @Test
    fun cancellingAWaiterDoesNotAffectOthers() = runBlocking {
        val singleFlight = SingleFlight<String, Int>()
        val release = CompletableDeferred<Unit>()

        val leader = async(start = CoroutineStart.UNDISPATCHED) {
            singleFlight.invoke("key") {
                release.await()
                1
            }
        }
        val cancelled = async(start = CoroutineStart.UNDISPATCHED) { singleFlight.invoke("key") { 2 } }
        val waiter = async(start = CoroutineStart.UNDISPATCHED) { singleFlight.invoke("key") { 3 } }

        cancelled.cancelAndJoin()
        release.complete(Unit)

        assertTrue(cancelled.isCancelled)
        assertEquals(1, withTimeout(2000) { leader.await() })
        assertEquals(1, withTimeout(2000) { waiter.await() })
    }

    @Test
    fun sharesATimeoutInsideTheWorkWithoutRetrying() = runBlocking {
        supervisorScope {
            val singleFlight = SingleFlight<String, Int>()
            val calls = AtomicInteger(0)

            val results = (0..<3).map {
                async(start = CoroutineStart.UNDISPATCHED) {
                    runCatching {
                        singleFlight.invoke("key") {
                            calls.incrementAndGet()
                            withTimeout(20) { awaitCancellation() }
                        }
                    }.exceptionOrNull()
                }
            }

            results.awaitAll().forEach { assertTrue(it is TimeoutCancellationException) }
            assertEquals(1, calls.get())
        }
    }

    @Test
    fun keyIsUsableAfterTheLeaderIsCancelledUnderContention() = runBlocking(Dispatchers.Default) {
        val singleFlight = SingleFlight<Int, Int>()
        val contention = (0..<8).map { worker ->
            launch {
                while (isActive) {
                    singleFlight.invoke(-1 - worker) { 0 }
                }
            }
        }

        val results = try {
            (0..<200).map { key ->
                val started = CompletableDeferred<Unit>()
                val leader = launch {
                    singleFlight.invoke(key) {
                        started.complete(Unit)
                        awaitCancellation()
                    }
                }
                started.await()
                leader.cancelAndJoin()
                withTimeoutOrNull(1000) { runCatching { singleFlight.invoke(key) { key } }.getOrNull() }
            }
        } finally {
            contention.forEach { it.cancel() }
        }

        assertEquals((0..<200).toList(), results)
    }
}
