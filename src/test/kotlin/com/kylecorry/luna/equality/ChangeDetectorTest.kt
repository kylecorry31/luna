package com.kylecorry.luna.equality

import com.kylecorry.lynx.checkStateMachine
import org.junit.jupiter.api.Test

class ChangeDetectorTest {

    @Test
    fun detectsEqualityChanges() = checkChanges { EqualityChangeDetector() }

    @Test
    fun detectsHashChanges() = checkChanges { HashChangeDetector() }

    private class Model(var previous: List<Int?>? = null)

    private fun checkChanges(create: () -> ChangeDetector) {
        // Distinct hashes, including null, let both detectors share a reference model.
        val values = listOf(null, 1, 2)
        checkStateMachine(
            seed = 41,
            model = { Model() },
            system = create,
            generate = {
                if (nextInt(6) == 0) null else List(nextInt(5)) { values.random(this) }
            }
        ) { model, detector, dependencies ->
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
}
