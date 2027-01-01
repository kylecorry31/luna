package com.kylecorry.luna.hooks

import com.kylecorry.lynx.anyElement
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyList
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.system
import com.kylecorry.lynx.value
import org.junit.jupiter.api.Test

/**
 * A component with a few effects, whose values change between updates.
 * Generated: random sequences of updates with different values, and resets.
 */
class ComponentHooksPropertyTest {

    private enum class Action { Update, Reset }

    private data class Operation(val action: Action, val effectValues: List<Int>)

    // Only two values, so an effect often keeps the one it had
    private fun anyOperation() = anyValue {
        Operation(
            action = anyElement(Action.entries).value,
            effectValues = anyList(anyInt(0, 1), 3..3).value
        )
    }

    private class Component {
        val events = mutableListOf<String>()
        private val hooks = ComponentHooks {}

        fun update(effectValues: List<Int>) = hooks.update {
            effectValues.forEachIndexed { index, value ->
                hooks.effect(value) {
                    events.add("start $index with $value")
                    onDispose { events.add("stop $index with $value") }
                }
            }
        }

        fun reset() = hooks.reset()
    }

    /**
     * The value that each effect is running with, by its index
     */
    private class Model {
        val running = sortedMapOf<Int, Int>()

        fun stop(effects: Collection<Int>) = effects.sortedDescending().map { "stop $it with ${running.remove(it)}" }

        fun start(effects: Map<Int, Int>): List<String> {
            running.putAll(effects)
            return effects.map { (index, value) -> "start $index with $value" }
        }
    }

    @Test
    fun `changed effects are all stopped in reverse order and then started in order`() {
        checkThat(system { Component() })
            .behavesLike { Model() }
            .underRandomOperations(anyOperation())
            .whenApplying { model, component, (action, effectValues) ->
                component.events.clear()
                val expected = when (action) {
                    Action.Update -> {
                        component.update(effectValues)
                        val changed = effectValues.withIndex()
                            .filter { (index, value) -> model.running[index] != value }
                            .associate { it.index to it.value }
                        model.stop(changed.keys.filter { it in model.running }) + model.start(changed)
                    }

                    Action.Reset -> {
                        component.reset()
                        model.stop(model.running.keys.toList())
                    }
                }
                component.events == expected
            }
    }
}
