package com.kylecorry.luna.hooks

import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.edgeCaseInt
import com.kylecorry.lynx.system
import org.junit.jupiter.api.Test
import kotlin.random.Random

/**
 * A value which is only recomputed when its dependencies change.
 * Generated: random sequences of reads with different dependencies, including computations which return
 * null or throw, and resets.
 */
class MemoizedValuePropertyTest {

    private enum class Action { Compute, ComputeNull, Fail, Reset }

    private data class Operation(val action: Action, val dependencies: List<Int>)

    // Short lists of two values, so the same dependencies often repeat
    private fun Random.operation() = Operation(Action.entries.random(this), List(edgeCaseInt(0..2)) { nextInt(2) })

    private class Model {
        var dependencies: List<Int>? = null
        var value: Int? = null
    }

    @Test
    fun `the value is only recomputed after the dependencies change, a failure or a reset`() {
        checkThat(system { MemoizedValue<Int?>() })
            .behavesLike { Model() }
            .underRandomOperations { operation() }
            .whenApplying { model, memo, (action, dependencies) ->
                if (action == Action.Reset) {
                    memo.reset()
                    model.dependencies = null
                    return@whenApplying true
                }

                val isMiss = model.dependencies != dependencies
                val computed = if (action == Action.ComputeNull) null else dependencies.sum()
                var computations = 0
                val result = runCatching {
                    memo.getOrPut(*dependencies.toTypedArray()) {
                        computations++
                        check(action != Action.Fail) { "Computation failed" }
                        computed
                    }
                }

                if (isMiss && action == Action.Fail) {
                    model.dependencies = null
                    result.exceptionOrNull() is IllegalStateException && computations == 1
                } else {
                    if (isMiss) {
                        model.dependencies = dependencies
                        model.value = computed
                    }
                    result.getOrThrow() == model.value && computations == if (isMiss) 1 else 0
                }
            }
    }
}
