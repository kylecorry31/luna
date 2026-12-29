package com.kylecorry.luna.hooks

import com.kylecorry.lynx.checkStateMachine
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class MemoizedValueTest {

    private enum class Action { Compute, ComputeNull, Fail, Reset }

    private class Model {
        var dependencies: List<Int>? = null
        var value: Int? = null
    }

    @Test
    fun cachesNullsAndRetriesAfterFailuresAndResets() {
        checkStateMachine(
            seed = 17,
            model = { Model() },
            system = { MemoizedValue<Int?>() },
            generate = { Action.entries.random(this) to List(nextInt(3)) { nextInt(2) } }
        ) { model, memo, (action, dependencies) ->
            if (action == Action.Reset) {
                memo.reset()
                model.dependencies = null
                return@checkStateMachine true
            }

            val miss = model.dependencies != dependencies
            val value = if (action == Action.ComputeNull) null else dependencies.sum()
            var calls = 0
            fun read() = memo.getOrPut(*dependencies.toTypedArray()) {
                calls++
                if (action == Action.Fail) error("computation failed")
                value
            }

            if (miss && action == Action.Fail) {
                assertThrows<IllegalStateException> { read() }
                model.dependencies = null
            } else {
                if (miss) {
                    model.dependencies = dependencies
                    model.value = value
                }
                assertEquals(model.value, read())
            }
            calls == if (miss) 1 else 0
        }
    }
}
