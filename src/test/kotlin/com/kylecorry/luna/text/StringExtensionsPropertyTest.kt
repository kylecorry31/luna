package com.kylecorry.luna.text

import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyLong
import com.kylecorry.lynx.checkThat
import org.junit.jupiter.api.Test

/**
 * Parsing numbers.
 * Generated: any integer, and any bit pattern of a floating point number.
 */
class StringExtensionsPropertyTest {

    // The bits of a floating point number, so that every value can be generated
    private fun anyBits() = anyLong()

    @Test
    fun `an integer reads back from its text`() {
        checkThat(anyInt()).satisfies { value ->
            value.toString().toIntCompat() == value
        }
    }

    @Test
    fun `a long reads back from its text`() {
        checkThat(anyLong()).satisfies { value ->
            value.toString().toLongCompat() == value
        }
    }

    // Infinity and NaN are rejected
    @Test
    fun `a finite number reads back with either decimal separator`() {
        checkThat(anyBits()).satisfies { bits ->
            val double = Double.fromBits(bits)
            val float = Float.fromBits(bits.toInt())
            listOf('.', ',').all { separator ->
                val parsedDouble = double.toString().replace('.', separator).toDoubleCompat()
                val parsedFloat = float.toString().replace('.', separator).toFloatCompat()
                parsedDouble?.toBits() == double.takeIf { it.isFinite() }?.toBits() &&
                    parsedFloat?.toBits() == float.takeIf { it.isFinite() }?.toBits()
            }
        }
    }
}
