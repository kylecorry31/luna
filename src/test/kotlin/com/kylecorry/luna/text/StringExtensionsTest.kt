package com.kylecorry.luna.text

import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.everyValue
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class StringExtensionsTest {
    @Test
    fun integerParsersRespectSignedBounds() {
        checkThat(everyValue(listOf(Int.MIN_VALUE, Int.MAX_VALUE))).satisfies { it.toString().toIntCompat() == it }
        checkThat(everyValue(listOf(Long.MIN_VALUE, Long.MAX_VALUE))).satisfies { it.toString().toLongCompat() == it }
        checkThat(everyValue(listOf("-2147483649", "2147483648"))).satisfies { it.toIntCompat() == null }
        checkThat(everyValue(listOf("-9223372036854775809", "9223372036854775808"))).satisfies {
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
            checkThat(everyValue(inputs)).satisfies { it.areBracketsBalanced('[', ']') == matchesStack(it) }
            if (length < 8) inputs = inputs.flatMap { prefix -> "[]x".map { prefix + it } }
        }
    }

    @Test
    fun rejectsNonFiniteNumbers() {
        checkThat(everyValue(listOf("NaN", "Infinity", "-Infinity", "1e999", "-1e999"))).satisfies {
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
