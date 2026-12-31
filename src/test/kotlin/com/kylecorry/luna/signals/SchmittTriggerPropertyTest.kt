package com.kylecorry.luna.signals

import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.system
import com.kylecorry.lynx.value
import org.junit.jupiter.api.Test

/**
 * A switch with hysteresis.
 * Generated: random sequences of values around the threshold, including both edges of the band.
 */
class SchmittTriggerPropertyTest {

    private class Model(var active: Boolean? = null)

    // Whole numbers, so that the edges of the band are hit exactly
    private fun anyReading() = anyValue { anyInt(7, 13).value.toFloat() }

    private fun checkHysteresis(trueIfAbove: Boolean) {
        checkThat(system { SchmittTrigger(10f, 2f, trueIfAbove) })
            .behavesLike { Model() }
            .underRandomOperations(anyReading())
            .whenApplying { model, trigger, value ->
                // How far the value is past the threshold, in the direction which activates
                val distance = if (trueIfAbove) value - 10f else 10f - value
                val expected = when {
                    model.active == null -> distance >= 0
                    distance >= 2f -> true
                    distance < -2f -> false
                    else -> model.active!!
                }
                model.active = expected
                // The same value twice must give the same answer
                trigger.update(value) == expected && trigger.update(value) == expected
            }
    }

    @Test
    fun `a trigger activated above the threshold holds its state inside the band`() {
        checkHysteresis(trueIfAbove = true)
    }

    @Test
    fun `a trigger activated below the threshold holds its state inside the band`() {
        checkHysteresis(trueIfAbove = false)
    }
}
