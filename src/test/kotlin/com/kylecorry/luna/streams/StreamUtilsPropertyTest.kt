package com.kylecorry.luna.streams

import com.kylecorry.lynx.anyBoolean
import com.kylecorry.lynx.anyByte
import com.kylecorry.lynx.anyList
import com.kylecorry.lynx.anyString
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream

/**
 * Reading parts of a stream up to a delimiter.
 * Generated: byte sequences from a tiny alphabet, so delimiters often partially match, and lines of text
 * including characters which take several bytes.
 */
class StreamUtilsPropertyTest {

    private data class Delimited(val input: List<Byte>, val delimiter: List<Byte>)

    // Half of the inputs are guaranteed to contain the delimiter
    private fun anyDelimited() = anyValue {
        val delimiter = anyList(anyByte(0, 2), 1..5).value
        val input = anyList(anyByte(0, 2), 0..24).value
        Delimited(
            input = if (anyBoolean().value) input + delimiter + input else input,
            delimiter = delimiter
        )
    }

    // Anything but a line feed, which ends a line
    private fun anyLine() = anyString(0..8, listOf("a", " ", "\t", "\r", "é", "中", "🏕", "\u0000"))

    private fun anyLines() = anyList(anyLine(), 1..5)

    // Lines which often contain the delimiter, in the middle and at the end
    private fun anyLinesWithDelimiter() = anyList(anyString(0..4, listOf("a", "b", " ", "END", "EN")), 0..5)

    @Test
    fun `reading up to a delimiter stops at its first match and leaves the rest unread`() {
        checkThat(anyDelimited()).satisfies { (input, delimiter) ->
            val start = input.windowed(delimiter.size).indexOf(delimiter)
            val expected = if (start < 0) input else input.take(start)
            val remaining = if (start < 0) emptyList() else input.drop(start + delimiter.size)
            val stream = input.toByteArray().inputStream()
            val result = stream.readBytesUntil(delimiter.toByteArray(), trimLines = false)
            result.toList() == expected && stream.readBytes().toList() == remaining
        }
    }

    @Test
    fun `written lines read back unchanged`() {
        checkThat(anyLines()).satisfies { lines ->
            val output = ByteArrayOutputStream()
            lines.forEach { output.write("$it\n") }
            val input = output.toByteArray().inputStream()
            lines.all { input.readLine() == it } && input.available() == 0
        }
    }

    @Test
    fun `reading lines until a delimiter returns everything before the line which ends with it`() {
        checkThat(anyLinesWithDelimiter()).satisfies { lines ->
            val trimmed = lines.map { it.trim() }
            val last = trimmed.indexOfFirst { it.endsWith("END") }
            val expected = if (last < 0) {
                trimmed.joinToString("")
            } else {
                trimmed.take(last + 1).joinToString("").removeSuffix("END")
            }
            lines.joinToString("\n").reader().buffered().readLinesUntil("END") == expected
        }
    }
}
