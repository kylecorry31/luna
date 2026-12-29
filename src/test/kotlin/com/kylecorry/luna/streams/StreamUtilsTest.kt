package com.kylecorry.luna.streams

import com.kylecorry.lynx.checkProperty
import org.junit.jupiter.params.provider.ValueSource
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.StringReader

class StreamUtilsTest {
    @Test
    fun matchesFirstDelimiterAndLeavesRemainingBytesUnread() {
        checkProperty(iterations = 1000, seed = 38, generate = {
            val delimiter = List(nextInt(1, 6)) { nextInt(3).toByte() }
            val input = List(nextInt(25)) { nextInt(3).toByte() }
            (if (nextBoolean()) input + delimiter + input else input) to delimiter
        }) { (input, delimiter) ->
            val start = input.windowed(delimiter.size).indexOf(delimiter)
            val expected = if (start < 0) input else input.take(start)
            val remaining = if (start < 0) emptyList() else input.drop(start + delimiter.size)
            val stream = input.toByteArray().inputStream()
            val result = stream.readBytesUntil(delimiter.toByteArray(), trimLines = false)
            result.toList() == expected && stream.readBytes().toList() == remaining
        }
    }


    @Test
    fun testInputStreamReadUntilChar() {
        val input = ByteArrayInputStream("hello,world".toByteArray())

        val output = input.readUntil(',')

        assertEquals("hello", output)
    }

    @Test
    fun testReadBytesUntilReturnsBytesBeforeStopSequence() {
        val input = ByteArrayInputStream("abc<END>def".toByteArray())

        val output = input.readBytesUntil("<END>".toByteArray())

        assertArrayEquals("abc".toByteArray(), output)
    }

    @Test
    fun testReadBytesUntilSaveContentFalse() {
        val input = ByteArrayInputStream("abc<END>def".toByteArray())

        val output = input.readBytesUntil("<END>".toByteArray(), saveContent = false)

        assertArrayEquals(ByteArray(0), output)
        assertEquals("def", input.readText())
    }

    @Test
    fun testReadBytesUntilTrimLines() {
        val input = ByteArrayInputStream("a\nb\rc<END>".toByteArray())

        val output = input.readBytesUntil("<END>".toByteArray())

        assertArrayEquals("abc".toByteArray(), output)
    }

    @Test
    fun testReadBytesUntilTrimStartAndEndOnly() {
        val input = ByteArrayInputStream("\nA\nB\r\n<END>".toByteArray())

        val output = input.readBytesUntil(
            "<END>".toByteArray(),
            trimLines = true,
            trimStartAndEndOnly = true
        )

        assertArrayEquals("A\nB".toByteArray(), output)
    }

    @Test
    fun testReadLinesUntil() {
        val input = BufferedReader(StringReader(" one \n twoEND \n three"))

        val output = input.readLinesUntil("END")

        assertEquals("onetwo", output)
    }

    @Test
    fun testReadLinesUntilSaveContentFalse() {
        val input = BufferedReader(StringReader("one\ntwoEND\nthree"))

        val output = input.readLinesUntil("END", saveContent = false)

        assertEquals("", output)
    }

    @Test
    fun testBufferedReaderReadUntil() {
        val input = BufferedReader(StringReader("ab\ncd<end>ef"))

        val output = input.readUntil("<end>")

        assertEquals("abcd", output)
    }

    @Test
    fun testForEachCharIteratesAllChars() {
        val input = BufferedReader(StringReader("abc"))
        val chars = mutableListOf<Char>()

        input.forEachChar { chars.add(it) }

        assertEquals(listOf('a', 'b', 'c'), chars)
    }

    @Test
    fun testForEachByteIteratesAllBytes() {
        val input = ByteArrayInputStream(byteArrayOf(1, 2, 3))
        val bytes = mutableListOf<Int>()

        input.forEachByte { bytes.add(it) }

        assertEquals(listOf(1, 2, 3), bytes)
    }

    @Test
    fun testInputStreamReadUntilPredicate() {
        val input = ByteArrayInputStream("abc123".toByteArray())

        val output = input.readUntil { it.isDigit() }

        assertEquals("abc", output)
    }

    @Test
    fun testInputStreamReadLine() {
        val input = ByteArrayInputStream("line1\nline2".toByteArray())

        val output = input.readLine()

        assertEquals("line1", output)
    }

    @Test
    fun testInputStreamReadTextDefaultCharset() {
        val input = ByteArrayInputStream("hello".toByteArray())

        val output = input.readText()

        assertEquals("hello", output)
    }

    @Test
    fun testBufferedReaderReadUntilSaveContentFalse() {
        val input = BufferedReader(StringReader("ab<end>cd"))

        val output = input.readUntil("<end>", saveContent = false)

        assertEquals("", output)
    }

    @Test
    fun testBufferedReaderReadUntilDoesNotTrimNewlinesWhenDisabled() {
        val input = BufferedReader(StringReader("a\nb<end>"))

        val output = input.readUntil("<end>", trimLines = false)

        assertEquals("a\nb", output)
    }

    @Test
    fun testReadLinesUntilDoesNotTrimLinesWhenDisabled() {
        val input = BufferedReader(StringReader(" one \n twoEND"))

        val output = input.readLinesUntil("END", trimLines = false)

        assertEquals(" one  two", output)
    }

    @Test
    fun testOutputStreamWriteString() {
        val output = ByteArrayOutputStream()

        output.write("hello")

        assertArrayEquals("hello".toByteArray(), output.toByteArray())
    }

    @Test
    fun testOutputStreamWriteAll() {
        val output = ByteArrayOutputStream()

        output.writeAll(byteArrayOf(1, 2, 3))

        assertArrayEquals(byteArrayOf(1, 2, 3), output.toByteArray())
    }

    @Test
    fun testOutputStreamWriteByte() {
        val output = ByteArrayOutputStream()

        output.write(0x41.toByte())

        assertArrayEquals(byteArrayOf(0x41), output.toByteArray())
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "h", "hello"])
    fun testReadBytesUntilReturnsEverythingWhenStopSequenceIsMissing(text: String) {
        assertEquals(text, text.byteInputStream().readBytesUntil("END".toByteArray()).decodeToString())
        assertEquals(
            text,
            "\n$text\r\n".byteInputStream()
                .readBytesUntil("END".toByteArray(), trimStartAndEndOnly = true)
                .decodeToString()
        )
        assertEquals(
            0,
            text.byteInputStream().readBytesUntil("END".toByteArray(), saveContent = false).size
        )
    }
}
