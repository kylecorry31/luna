package com.kylecorry.luna.streams

import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * Reads UTF-8 text until a character matches the predicate. The matching character is consumed but not returned.
 */
fun InputStream.readUntil(predicate: (char: Char) -> Boolean): String {
    val builder = StringBuilder()
    val decoder = Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPLACE)
        .onUnmappableCharacter(CodingErrorAction.REPLACE)
    // A character is at most 4 bytes. One byte is read at a time so nothing past the match is consumed.
    val input = ByteBuffer.allocate(4)
    val output = CharBuffer.allocate(4)

    do {
        val byte = read()
        val isEnd = byte == -1
        if (!isEnd) input.put(byte.toByte())
        input.flip()
        decoder.decode(input, output, isEnd)
        input.compact()
        if (isEnd) decoder.flush(output)
        output.flip()
        while (output.hasRemaining()) {
            val char = output.get()
            if (predicate(char)) return builder.toString()
            builder.append(char)
        }
        output.clear()
    } while (!isEnd)

    return builder.toString()
}

fun InputStream.readUntil(stop: Char): String {
    return readUntil { it == stop }
}

fun InputStream.readBytesUntil(
    stopSequence: ByteArray,
    saveContent: Boolean = true,
    trimLines: Boolean = true,
    trimStartAndEndOnly: Boolean = false
): ByteArray {
    val builder = ByteArrayOutputStream()
    val endBuffer = ByteArray(stopSequence.size)

    var endIndex = 0
    while (true) {
        val byte = read()
        if (byte == -1) break

        if (!trimStartAndEndOnly || endIndex == 0) {
            if (trimLines && byte == '\n'.code) continue
            if (trimLines && byte == '\r'.code) continue
        }

        if (saveContent) {
            builder.write(byte)
        }

        if (endIndex == stopSequence.size) {
            // Shift the buffer to the left
            System.arraycopy(endBuffer, 1, endBuffer, 0, stopSequence.size - 1)
            endIndex = stopSequence.size - 1
        }

        endBuffer[endIndex] = byte.toByte()
        endIndex++

        if (endIndex == stopSequence.size && endBuffer.contentEquals(stopSequence)) {
            return if (saveContent) {
                val bytes = builder.toByteArray()
                getContent(bytes, bytes.size - stopSequence.size, trimStartAndEndOnly)
            } else {
                ByteArray(0)
            }
        }
    }
    return if (saveContent) {
        val bytes = builder.toByteArray()
        getContent(bytes, bytes.size, trimStartAndEndOnly)
    } else {
        ByteArray(0)
    }
}

private fun getContent(bytes: ByteArray, size: Int, trimEnd: Boolean): ByteArray {
    var end = size
    if (trimEnd) {
        while (end > 0 && (bytes[end - 1] == '\n'.code.toByte() || bytes[end - 1] == '\r'.code.toByte())) {
            end--
        }
    }
    return bytes.copyOfRange(0, end)
}

fun BufferedReader.readLinesUntil(
    stopSequence: String,
    saveContent: Boolean = true,
    trimLines: Boolean = true
): String {
    val builder = StringBuilder()

    while (true) {
        var line = readLine() ?: break
        if (trimLines) {
            line = line.trim()
        }

        if (saveContent) {
            builder.append(line)
        }

        if (line.trim().endsWith(stopSequence)) {
            return if (saveContent) {
                builder.substring(0, builder.lastIndexOf(stopSequence))
            } else {
                ""
            }
        }
    }

    return builder.toString()
}

fun BufferedReader.readUntil(
    stopSequence: String,
    saveContent: Boolean = true,
    trimLines: Boolean = true
): String {
    val builder = StringBuilder()

    forEachChar { char ->
        if (!trimLines || char != '\n') {
            builder.append(char)
        }

        if (!saveContent && builder.length > stopSequence.length) {
            builder.deleteAt(0)
        }

        if (builder.endsWith(stopSequence)) {
            return if (saveContent) builder.toString().dropLast(stopSequence.length) else ""
        }
    }
    return builder.toString()
}

inline fun BufferedReader.forEachChar(block: (char: Char) -> Unit) {
    var b: Int
    while (read().also { b = it } != -1) {
        block(b.toChar())
    }
}

inline fun InputStream.forEachByte(block: (byte: Int) -> Unit) {
    var b: Int
    while (read().also { b = it } != -1) {
        block(b)
    }
}

fun InputStream.readLine(): String {
    return readUntil { it == '\n' }
}

fun InputStream.readText(charset: Charset = Charsets.UTF_8): String {
    return readBytes().toString(charset)
}

fun OutputStream.write(str: String, charset: Charset = Charsets.UTF_8) {
    writeAll(str.toByteArray(charset))
}

fun OutputStream.writeAll(bytes: ByteArray) {
    write(bytes)
    flush()
}

fun OutputStream.write(byte: Byte) {
    write(byte.toInt())
    flush()
}