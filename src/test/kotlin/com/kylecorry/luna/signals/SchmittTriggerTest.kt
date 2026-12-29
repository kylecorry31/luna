package com.kylecorry.luna.signals

import com.kylecorry.lynx.checkStateMachine
import com.kylecorry.lynx.verifyForAll
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SchmittTriggerTest {
    @Test
    fun holdsStateInsideTheBandInBothDirections() {
        verifyForAll(listOf(true, false)) { above ->
            checkStateMachine(
                seed = 21,
                model = { TriggerModel() },
                system = { SchmittTrigger(10f, 2f, above) },
                generate = { nextInt(7, 14).toFloat() }
            ) { model, trigger, value ->
                val distance = if (above) value - 10f else 10f - value
                val expected = when {
                    model.active == null -> distance >= 0
                    distance >= 2f -> true
                    distance < -2f -> false
                    else -> model.active!!
                }
                model.active = expected
                trigger.update(value) == expected && trigger.update(value) == expected
            }
            true
        }
    }

    private class TriggerModel(var active: Boolean? = null)


    @Test
    fun updateAppliesHysteresisWhenTriggeringAboveThreshold() {
        val trigger = SchmittTrigger(threshold = 10f, hysteresisAmount = 1f)

        assertFalse(trigger.update(9f))
        assertFalse(trigger.update(10f))
        assertTrue(trigger.update(11f))
        assertTrue(trigger.update(9f))
        assertFalse(trigger.update(8f))
    }

    @Test
    fun updateCanTriggerWhenValueIsBelowThreshold() {
        val trigger = SchmittTrigger(threshold = 10f, hysteresisAmount = 2f, trueIfAbove = false)

        assertFalse(trigger.update(11f))
        assertFalse(trigger.update(11f))
        assertFalse(trigger.update(9f))
        assertTrue(trigger.update(8f))
        assertTrue(trigger.update(12f))
        assertFalse(trigger.update(13f))
    }
}
