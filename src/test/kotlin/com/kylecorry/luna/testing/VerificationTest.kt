package com.kylecorry.luna.testing

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class VerificationTest {
    @Test
    fun stateMachineResetsAndReplaysSequences() {
        fun sample(): List<Int> {
            val inputs = mutableListOf<Int>()
            checkStateMachine(
                iterations = 3, steps = 4, seed = 12,
                model = { mutableListOf<Int>() },
                system = { mutableListOf<Int>() },
                generate = { model -> model.size to nextInt() }
            ) { model, system, (size, value) ->
                assertEquals(inputs.size % 4, size)
                inputs.add(value)
                model.add(value)
                system.add(value)
                model == system
            }
            return inputs
        }
        val inputs = sample()
        assertEquals(12, inputs.size)
        assertEquals(inputs, sample())
    }

    @Test
    fun stateMachineStopsAtFirstMismatchAndReportsHistory() {
        val failure = assertThrows<AssertionError> {
            checkStateMachine(
                seed = 8,
                model = { mutableListOf<Int>() },
                system = { Unit },
                generate = { it.size }
            ) { model, _, operation ->
                model.add(operation)
                operation < 2
            }
        }
        assertTrue(failure.message!!.contains("seed=8, iteration=1, step=3, operations=[0, 1, 2]"))
    }

    @Test
    fun stateMachineRequiresPositiveBounds() {
        fun checkBounds(iterations: Int, steps: Int) {
            checkStateMachine(iterations, steps, model = { Unit }, system = { Unit },
                generate = { Unit }) { _, _, _ -> true }
        }
        assertThrows<IllegalArgumentException> { checkBounds(0, 1) }
        assertThrows<IllegalArgumentException> { checkBounds(1, 0) }
    }

    @Test
    fun checksUntilFirstCounterexample() {
        val seen = mutableListOf<Int>()
        val error = assertThrows<AssertionError> {
            verifyForAll(1..5) {
                seen.add(it)
                it < 3
            }
        }
        assertEquals(listOf(1, 2, 3), seen)
        assertTrue(error.message!!.contains("input=3"))
    }

    @Test
    fun checksEachReachableStateOnce() {
        val seen = mutableListOf<Int>()
        verifyInvariant(0, { listOf((it + 1) % 3, 0) }) { seen.add(it) }
        assertEquals(listOf(0, 1, 2), seen)
    }

    @Test
    fun reportsShortestPath() {
        val graph = listOf(listOf(1, 2), listOf(3), listOf(4), listOf(4), emptyList())
        val error = assertThrows<AssertionError> {
            verifyInvariant(0, graph::get) { it != 4 }
        }
        assertTrue(error.message!!.contains("0 -> 2 -> 4"))
    }

    @Test
    fun replaysGeneratedInputs() {
        fun sample(): List<Int> {
            val seen = mutableListOf<Int>()
            checkProperty(10, 42, { nextInt() }) { seen.add(it) }
            return seen
        }
        val values = sample()
        assertEquals(10, values.size)
        assertEquals(values, sample())
    }

    @Test
    fun reportsReplayDetailsAndCause() {
        val cause = IllegalStateException()
        val error = assertThrows<AssertionError> {
            checkProperty(seed = 42, generate = { 7 }) { throw cause }
        }
        assertSame(cause, error.cause)
        assertTrue(error.message!!.contains("seed=42, iteration=1, input=7"))
    }

    @Test
    fun reportsSeedWhenGenerationFails() {
        val error = assertThrows<AssertionError> {
            checkProperty<Int>(seed = 17, generate = { error("invalid generator") }) { true }
        }
        assertTrue(error.message!!.contains("seed=17, iteration=1"))
    }

    @Test
    fun rejectsEmptyChecks() {
        assertThrows<IllegalArgumentException> { verifyForAll(emptyList<Int>()) { true } }
        assertThrows<IllegalArgumentException> { checkProperty(0, generate = { 1 }) { true } }
    }
}
