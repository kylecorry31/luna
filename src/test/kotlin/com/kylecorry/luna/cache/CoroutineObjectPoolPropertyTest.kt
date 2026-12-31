package com.kylecorry.luna.cache

import com.kylecorry.luna.test_utils.ManualDispatcher
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.edgeCaseInt
import com.kylecorry.lynx.everySample
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import kotlin.random.Random

/**
 * Sharing a limited number of objects between coroutines.
 * Generated: a pool size and random sequences of callers acquiring, releasing and being cancelled, and
 * of object creations succeeding or failing. Closing the pool is not covered, nor is releasing an object
 * twice, which the pool does not guard against.
 */
class CoroutineObjectPoolPropertyTest {

    private sealed interface Operation {
        data object Acquire : Operation
        data class Create(val index: Int, val succeeds: Boolean) : Operation
        data class Release(val index: Int) : Operation
        data class Cancel(val index: Int) : Operation
    }

    private data class Case(val maxSize: Int, val operations: List<Operation>)

    // Small pools, so callers often have to wait
    private fun Random.case() = Case(
        edgeCaseInt(1..3),
        List(edgeCaseInt(0..40)) {
            when (nextInt(6)) {
                0, 1 -> Operation.Acquire
                2 -> Operation.Create(edgeCaseInt(0..3), nextBoolean())
                3, 4 -> Operation.Release(edgeCaseInt(0..3))
                else -> Operation.Cancel(edgeCaseInt(0..3))
            }
        }
    )

    private data class State(
        val live: Int,
        val held: Int,
        val creating: Int,
        val waiting: Int,
        val destroyed: Int,
        val heldTwice: Boolean
    )

    // The state of the pool after each operation, once every coroutine has done all it can
    private fun run(case: Case): List<State> {
        val dispatcher = ManualDispatcher()
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        val creating = mutableListOf<CompletableDeferred<Boolean>>()
        val callers = mutableListOf<Job>()
        val held = mutableListOf<Any>()
        var created = 0
        var destroyed = 0
        val pool = CoroutineObjectPool<Any>(case.maxSize, cleanup = { destroyed++ }) {
            val result = CompletableDeferred<Boolean>()
            creating.add(result)
            try {
                check(result.await()) { "Creation failed" }
            } finally {
                creating.remove(result)
            }
            created++
            Any()
        }

        return case.operations.map { operation ->
            when (operation) {
                Operation.Acquire -> callers.add(scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    // A failed creation is reported to the caller
                    runCatching { pool.acquire() }.onSuccess { held.add(it) }
                })

                is Operation.Create -> creating.getOrNull(operation.index)?.complete(operation.succeeds)

                is Operation.Release -> if (operation.index < held.size) {
                    val item = held.removeAt(operation.index)
                    runBlocking { pool.release(item) }
                }

                is Operation.Cancel -> callers.filter { it.isActive }.getOrNull(operation.index)?.cancel()
            }
            dispatcher.runUntilIdle()
            State(
                live = created - destroyed,
                held = held.size,
                creating = creating.size,
                waiting = callers.count { it.isActive } - creating.size,
                destroyed = destroyed,
                heldTwice = held.distinct().size != held.size
            )
        }
    }

    @Test
    fun `objects and creations in progress never exceed the maximum size`() {
        checkThat(everySample(500) { case() }).satisfies { case ->
            run(case).all { it.live + it.creating <= case.maxSize }
        }
    }

    @Test
    fun `an object is never held by two callers`() {
        checkThat(everySample(500) { case() }).satisfies { case ->
            run(case).none { it.heldTwice }
        }
    }

    @Test
    fun `a released object is kept for reuse`() {
        checkThat(everySample(500) { case() }).satisfies { case ->
            run(case).all { it.destroyed == 0 }
        }
    }

    @Test
    fun `a caller only waits when every slot is taken`() {
        checkThat(everySample(500) { case() }).satisfies { case ->
            run(case).all { it.waiting == 0 || it.held + it.creating == case.maxSize }
        }
    }
}
