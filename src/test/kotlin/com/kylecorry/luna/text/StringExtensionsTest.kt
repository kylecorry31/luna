package com.kylecorry.luna.text

import com.kylecorry.lynx.forAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class StringExtensionsTest {
    @Test
    fun integerParsersRespectSignedBounds() {
        forAll(listOf(Int.MIN_VALUE, Int.MAX_VALUE)).holds { it.toString().toIntCompat() == it }
        forAll(listOf(Long.MIN_VALUE, Long.MAX_VALUE)).holds { it.toString().toLongCompat() == it }
        forAll(listOf("-2147483649", "2147483648")).holds { it.toIntCompat() == null }
        forAll(listOf("-9223372036854775809", "9223372036854775808")).holds {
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
            forAll(inputs).holds { it.areBracketsBalanced('[', ']') == matchesStack(it) }
            if (length < 8) inputs = inputs.flatMap { prefix -> "[]x".map { prefix + it } }
        }
    }

    @Test
    fun rejectsNonFiniteNumbers() {
        forAll(listOf("NaN", "Infinity", "-Infinity", "1e999", "-1e999")).holds {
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
