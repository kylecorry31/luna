package com.kylecorry.luna.text

import com.kylecorry.lynx.edgeInt
import com.kylecorry.lynx.edgeLong
import com.kylecorry.lynx.forRandom
import org.junit.jupiter.api.Test

/**
 * Parsing numbers.
 * Generated: any integer, and any bit pattern of a floating point number.
 */
class StringExtensionsPropertyTest {

    @Test
    fun `an integer reads back from its text`() {
        forRandom(1000) { edgeInt() }.holds { value ->
            value.toString().toIntCompat() == value
        }
    }

    @Test
    fun `a long reads back from its text`() {
        forRandom(1000) { edgeLong() }.holds { value ->
            value.toString().toLongCompat() == value
        }
    }

    // Infinity and NaN are rejected
    @Test
    fun `a finite number reads back with either decimal separator`() {
        forRandom(1000) { edgeLong() }.holds { bits ->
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
