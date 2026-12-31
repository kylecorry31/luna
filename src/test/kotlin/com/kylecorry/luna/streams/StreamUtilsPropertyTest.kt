package com.kylecorry.luna.streams

import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.edgeCaseInt
import com.kylecorry.lynx.everySample
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import kotlin.random.Random

/**
 * Reading parts of a stream up to a delimiter.
 * Generated: byte sequences from a tiny alphabet, so delimiters often partially match, and lines of text
 * including characters which take several bytes.
 */
class StreamUtilsPropertyTest {

    private data class Delimited(val input: List<Byte>, val delimiter: List<Byte>)

    // Half of the inputs are guaranteed to contain the delimiter
    private fun Random.delimited(): Delimited {
        val delimiter = List(edgeCaseInt(1..5)) { nextInt(3).toByte() }
        val input = List(edgeCaseInt(0..24)) { nextInt(3).toByte() }
        return Delimited(if (nextBoolean()) input + delimiter + input else input, delimiter)
    }

    // Anything but a line feed, which ends a line
    private fun Random.line(): String {
        val characters = listOf("a", " ", "\t", "\r", "é", "中", "🏕", "\u0000")
        return List(edgeCaseInt(0..8)) { characters.random(this) }.joinToString("")
    }

    // Lines which often contain the delimiter, in the middle and at the end
    private fun Random.linesWithDelimiter(): List<String> {
        val parts = listOf("a", "b", " ", "END", "EN")
        return List(edgeCaseInt(0..5)) { List(edgeCaseInt(0..4)) { parts.random(this) }.joinToString("") }
    }

    @Test
    fun `reading up to a delimiter stops at its first match and leaves the rest unread`() {
        checkThat(everySample(1000) { delimited() }).satisfies { (input, delimiter) ->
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
        checkThat(everySample(200) { List(edgeCaseInt(1..5)) { line() } }).satisfies { lines ->
            val output = ByteArrayOutputStream()
            lines.forEach { output.write("$it\n") }
            val input = output.toByteArray().inputStream()
            lines.all { input.readLine() == it } && input.available() == 0
        }
    }

    @Test
    fun `reading lines until a delimiter returns everything before the line which ends with it`() {
        checkThat(everySample(500) { linesWithDelimiter() }).satisfies { lines ->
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
