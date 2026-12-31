package com.kylecorry.luna.equality

import com.kylecorry.lynx.edgeInt
import com.kylecorry.lynx.system
import org.junit.jupiter.api.Test
import kotlin.random.Random

/**
 * Detecting whether a list of dependencies changed since the last check.
 * Generated: random sequences of dependency lists and resets.
 */
class ChangeDetectorPropertyTest {

    private class Model(var previous: List<Int?>? = null)

    // Null means reset. The values have distinct hashes, so both detectors behave the same.
    private fun Random.dependenciesOrReset(): List<Int?>? {
        val values = listOf(null, 1, 2)
        return if (nextInt(6) == 0) null else List(edgeInt(0..4)) { values.random(this) }
    }

    private fun checkChanges(create: () -> ChangeDetector) {
        system { create() }
            .behavesLike { Model() }
            .forRandomSequences(
                of = { dependenciesOrReset() }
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

    @Test
    fun `the equality detector reports a change only when the values differ`() {
        checkChanges { EqualityChangeDetector() }
    }

    @Test
    fun `the hash detector reports a change only when the hashes differ`() {
        checkChanges { HashChangeDetector() }
    }
}
