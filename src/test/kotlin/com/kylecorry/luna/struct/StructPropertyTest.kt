package com.kylecorry.luna.struct

import com.kylecorry.lynx.anyByte
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyList
import com.kylecorry.lynx.anyLong
import com.kylecorry.lynx.anyOf
import com.kylecorry.lynx.anyString
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import org.junit.jupiter.api.Test
import java.nio.charset.Charset

/**
 * Fixed size fields packed into a byte array.
 * Generated: values for every primitive type, byte arrays and strings in several charsets, with fields
 * which are larger than needed.
 */
class StructPropertyTest {

    // Characters which take different numbers of bytes, some of which contain zero bytes in UTF-16
    private fun anyText() = anyString(0..16, listOf("a", "é", "Ā", "中", "🏕"))

    // The bits shared by every primitive, each of which takes as many as it holds
    private fun anyBits() = anyLong()

    private data class Overwrite(val bytes: ByteArray, val text: String, val padding: Int)

    private fun anyOverwrite() = anyValue {
        Overwrite(
            bytes = anyList(anyByte(), 0..511).value.toByteArray(),
            text = anyText().value,
            padding = anyInt(0, 15).value
        )
    }

    private data class Encoded(val text: String, val charset: Charset, val padding: Int)

    private fun anyCharset() = anyOf(
        Charsets.UTF_8, Charsets.UTF_16, Charsets.UTF_16LE, Charsets.UTF_16BE, Charsets.UTF_32LE
    )

    private fun anyEncoded() = anyValue {
        Encoded(
            text = anyText().value,
            charset = anyCharset().value,
            padding = anyInt(0, 7).value
        )
    }

    @Test
    fun `every primitive reads back the bits which were written`() {
        checkThat(anyBits()).satisfies { bits ->
            val data = createStruct(BYTE, SHORT, INT, LONG, CHAR, FLOAT, DOUBLE, BOOLEAN)
            data.writeByte(0, bits.toByte())
            data.writeShort(1, bits.toShort())
            data.writeInt(2, bits.toInt())
            data.writeLong(3, bits)
            data.writeChar(4, bits.toInt().toChar())
            data.writeFloat(5, Float.fromBits(bits.toInt()))
            data.writeDouble(6, Double.fromBits(bits))
            data.writeBoolean(7, bits < 0)
            data.readByte(0) == bits.toByte() && data.readShort(1) == bits.toShort() &&
                data.readInt(2) == bits.toInt() && data.readLong(3) == bits &&
                data.readChar(4) == bits.toInt().toChar() &&
                data.readFloat(5).toRawBits() == Float.fromBits(bits.toInt()).toRawBits() &&
                data.readDouble(6).toRawBits() == Double.fromBits(bits).toRawBits() &&
                data.readBoolean(7) == (bits < 0)
        }
    }

    // Each field is filled first, so leftovers from the old value would show
    @Test
    fun `overwriting a field clears the old value and leaves its neighbors alone`() {
        checkThat(anyOverwrite()).satisfies { (bytes, text, padding) ->
            val capacity = bytes.size + padding
            val textCapacity = text.toByteArray().size + padding
            val data = createStruct(capacity, textCapacity, INT)
            data.writeInt(2, 42)
            data.writeByteArray(0, ByteArray(capacity) { 1 })
            data.writeString(1, "x".repeat(textCapacity))
            data.writeByteArray(0, bytes)
            data.writeString(1, text)
            data.readByteArray(0).contentEquals(bytes.copyOf(capacity)) &&
                data.readString(1) == text && data.readInt(2) == 42
        }
    }

    @Test
    fun `a string reads back with the charset it was written in`() {
        checkThat(anyEncoded()).satisfies { (text, charset, padding) ->
            val data = createStruct(text.toByteArray(charset).size + padding)
            data.writeString(0, text, charset)
            data.readString(0, charset) == text
        }
    }
}
