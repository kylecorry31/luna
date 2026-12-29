package com.kylecorry.luna.text

import com.kylecorry.lynx.checkProperty
import com.kylecorry.lynx.verifyForAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class StringExtensionsTest {

    @Test
    fun integerStringsRoundTrip() {
        checkProperty(iterations = 1000, seed = 73, generate = { nextLong() }) { value ->
            value.toString().toLongCompat() == value &&
                value.toInt().toString().toIntCompat() == value.toInt()
        }
    }

    @Test
    fun integerParsersRespectSignedBounds() {
        verifyForAll(listOf(Int.MIN_VALUE, Int.MAX_VALUE)) { it.toString().toIntCompat() == it }
        verifyForAll(listOf(Long.MIN_VALUE, Long.MAX_VALUE)) { it.toString().toLongCompat() == it }
        verifyForAll(listOf("-2147483649", "2147483648")) { it.toIntCompat() == null }
        verifyForAll(listOf("-9223372036854775809", "9223372036854775808")) {
            it.toLongCompat() == null
        }
    }

    @Test
    fun bracketBalanceMatchesStackForAllShortInputs() {
        fun matchesStack(input: String): Boolean {
            val stack = ArrayDeque<Char>()
            for (char in input) {
                when (char) {
                    '[' -> stack.addLast(char)
                    ']' -> if (stack.removeLastOrNull() == null) return false
                }
            }
            return stack.isEmpty()
        }

        var inputs = listOf("")
        for (length in 0..8) {
            verifyForAll(inputs) { it.areBracketsBalanced('[', ']') == matchesStack(it) }
            if (length < 8) inputs = inputs.flatMap { prefix -> "[]x".map { prefix + it } }
        }
    }

    @Test
    fun floatingPointStringsRoundTripWithEitherDecimalSeparator() {
        checkProperty(iterations = 1000, seed = 12, generate = { nextLong() }) { bits ->
            val double = Double.fromBits(bits)
            val float = Float.fromBits(bits.toInt())
            listOf('.', ',').all { separator ->
                val d = double.toString().replace('.', separator).toDoubleCompat()
                val f = float.toString().replace('.', separator).toFloatCompat()
                d?.toBits() == double.takeIf { it.isFinite() }?.toBits() &&
                    f?.toBits() == float.takeIf { it.isFinite() }?.toBits()
            }
        }
    }

    @Test
    fun rejectsNonFiniteNumbers() {
        verifyForAll(listOf("NaN", "Infinity", "-Infinity", "1e999", "-1e999")) {
            it.toFloatCompat() == null && it.toDoubleCompat() == null
        }
    }


    @ParameterizedTest
    @CsvSource(
        "'', [, ], true",
        "'[]', [, ], true",
        "'[[]]', [, ], true",
        "'[][[]]', [, ], true",
        "'[', [, ], false",
        "']', [, ], false",
        "'[]]', [, ], false",
        "'[[]', [, ], false",
        "'][', [, ], false",
        "'abc', [, ], true",
        "'a[b]c', [, ], true",
        "'a[b[c]d]e', [, ], true",
        "'a[b[c]d]e]', [, ], false",
        "'(())', (, ), true",
        "'(()', (, ), false",
        "')(', (, ), false",
    )
    fun testAreBracketsBalanced(
        input: String,
        openBracket: Char,
        closeBracket: Char,
        expected: Boolean,
    ) {
        assertEquals(expected, input.areBracketsBalanced(openBracket, closeBracket))
    }

}
