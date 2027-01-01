package com.kylecorry.luna.hooks

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ComponentHooksTest {

    private var requests = 0
    private val retained = RetainedHooks()
    private val hooks = ComponentHooks(retained) { requests++ }

    @Test
    fun `effects run after the update`() {
        val events = mutableListOf<String>()
        hooks.update {
            hooks.effect { events.add("effect") }
            events.add("update")
        }
        assertEquals(listOf("update", "effect"), events)
    }

    @Test
    fun `an effect that resets the hooks stops the effects after it`() {
        val events = mutableListOf<String>()
        hooks.update {
            hooks.effect {
                onDispose { events.add("cleanup") }
                hooks.reset()
            }
            hooks.effect { events.add("second") }
        }
        assertEquals(listOf("cleanup"), events)
    }

    @Test
    fun `changing state needs an update`() {
        assertTrue(hooks.needsUpdate)
        lateinit var state: State<Int>
        hooks.update { state = hooks.state(0) }
        assertFalse(hooks.needsUpdate)

        state.setter(1)

        assertTrue(hooks.needsUpdate)
        assertEquals(1, requests)
        assertEquals(1, state.value)
    }

    @Test
    fun `setting state to an equal value keeps the original`() {
        val original = listOf(1)
        lateinit var state: State<List<Int>>
        hooks.update { state = hooks.state(original) }

        state.setter(mutableListOf(1))

        assertSame(original, state.value)
        assertEquals(0, requests)
    }

    @Test
    fun `state set by an effect needs another update`() {
        hooks.update {
            val state = hooks.state(0)
            hooks.effect { state.setter(1) }
        }
        assertTrue(hooks.needsUpdate)
    }

    @Test
    fun `only retained hooks are kept after a reset`() {
        val before = createAll(hooks)
        hooks.reset()
        assertTrue(hooks.needsUpdate)

        assertEquals(listOf(true, true, false, false, false), isSame(before, createAll(hooks)))
    }

    @Test
    fun `retained state updates the component that replaced the original`() {
        lateinit var state: State<Int>
        hooks.update { state = hooks.retainedState(0) }
        var replacementRequests = 0
        val replacement = ComponentHooks(retained) { replacementRequests++ }

        state.setter(1)

        assertEquals(0, requests)
        assertEquals(1, replacementRequests)
        var value = 0
        replacement.update { value = replacement.retainedState(0).value }
        assertEquals(1, value)
    }

    @Test
    fun `a different order is reported`() {
        hooks.update { hooks.memo { 0 } }
        assertThrows(IllegalStateException::class.java) {
            hooks.update { hooks.ref(0) }
        }
    }

    @Test
    fun `hooks that moved start over when the order is not checked`() {
        val events = mutableListOf<String>()
        val unchecked = ComponentHooks(isOrderChecked = false) {}
        unchecked.update { unchecked.effect { onDispose { events.add("cleanup") } } }

        var value = 0
        unchecked.update { value = unchecked.ref(5).current }

        assertEquals(5, value)
        assertEquals(listOf("cleanup"), events)
    }

    private fun createAll(hooks: ComponentHooks): List<Any> {
        var created = emptyList<Any>()
        hooks.update {
            created = listOf(
                hooks.retainedState(0),
                hooks.retainedMemo { Any() },
                hooks.state(0),
                hooks.memo { Any() },
                hooks.ref(0)
            )
        }
        return created
    }

    private fun isSame(first: List<Any>, second: List<Any>): List<Boolean> {
        return first.zip(second) { a, b -> a === b }
    }
}
