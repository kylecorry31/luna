package com.kylecorry.luna.equality

import com.kylecorry.lynx.anyList
import com.kylecorry.lynx.anyOf
import com.kylecorry.lynx.anyOrNull
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.system
import org.junit.jupiter.api.Test

/**
 * Detecting whether a list of dependencies changed since the last check.
 * Generated: random sequences of dependency lists and resets.
 */
class ChangeDetectorPropertyTest {

    private class Model(var previous: List<Int?>? = null)

    // Null means reset. The values have distinct hashes, so both detectors behave the same.
    private fun anyDependenciesOrReset() = anyOrNull(anyList(anyOf(null, 1, 2), 0..4), nullProbability = 1.0 / 6)

    private fun checkChanges(create: () -> ChangeDetector) {
        checkThat(system { create() })
            .behavesLike { Model() }
            .underRandomOperations(anyDependenciesOrReset())
            .whenApplying { model, detector, dependencies ->
                if (dependencies == null) {
                    detector.reset()
                    model.previous = null
                    true
                } else {
                    val changed = dependencies != model.previous
                    model.previous = dependencies
                    detector.hasChanges(dependencies.toTypedArray()) == changed &&
                        !detector.hasChanges(dependencies.toTypedArray())
                }
            }
    }

    @Test
    fun `the equality detector reports a change only when the values differ`() {
        checkChanges { EqualityChangeDetector() }
    }

    @Test
    fun `the hash detector reports a change only when the hashes differ`() {
        checkChanges { HashChangeDetector() }
    }
}
