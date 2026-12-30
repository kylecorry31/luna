package com.kylecorry.luna.struct

import com.kylecorry.lynx.checkProperty
import com.kylecorry.lynx.verifyForAll
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class StructTest {
    @Test
    fun usesEnoughBytesForTheLargestFieldOffset() {
        verifyForAll(listOf(0, 255, 256, 32512, 65535, 65536, 0xFFFFFF, 0x1000000)) { offset ->
            val data = createStruct(offset, INT)
            val width = when (offset) {
                in 0..255 -> 1
                in 256..65535 -> 2
                in 65536..0xFFFFFF -> 3
                else -> 4
            }
            data.writeInt(1, 42)
            data.size == 2 + 2 * width + offset + INT &&
                data.getFieldSize(0) == offset && data.readInt(1) == 42
        }
    }

    @Test
    fun rejectsInvalidLayoutsBeforeAllocation() {
        assertThrows(IllegalArgumentException::class.java) { createStruct(*IntArray(256)) }
        assertThrows(IllegalArgumentException::class.java) { createStruct(4, -1, 2) }
        assertThrows(IllegalArgumentException::class.java) { createStruct(Int.MAX_VALUE) }
        assertThrows(IllegalArgumentException::class.java) { createStruct(Int.MAX_VALUE, 1) }
    }

    @Test
    fun roundTripsAllDocumentedFieldCounts() {
        verifyForAll(1..255) { count ->
            val data = createStruct(*IntArray(count) { INT })
            repeat(count) { data.writeInt(it, it) }
            (0 until count).all { data.readInt(it) == it }
        }
    }

    @Test
    fun roundTripsMixedPrimitiveFields() {
        checkProperty(seed = 23, generate = { nextLong() }) { bits ->
            val data = createStruct(BYTE, SHORT, INT, LONG, CHAR, FLOAT, DOUBLE, BOOLEAN)
            val float = Float.fromBits(bits.toInt())
            val double = Double.fromBits(bits)
            data.writeByte(0, bits.toByte())
            data.writeShort(1, bits.toShort())
            data.writeInt(2, bits.toInt())
            data.writeLong(3, bits)
            data.writeChar(4, bits.toInt().toChar())
            data.writeFloat(5, float)
            data.writeDouble(6, double)
            data.writeBoolean(7, bits < 0)
            data.readByte(0) == bits.toByte() && data.readShort(1) == bits.toShort() &&
                data.readInt(2) == bits.toInt() && data.readLong(3) == bits &&
                data.readChar(4) == bits.toInt().toChar() &&
                data.readFloat(5).toBits() == float.toBits() &&
                data.readDouble(6).toBits() == double.toBits() && data.readBoolean(7) == (bits < 0)
        }
    }


    @Test
    fun testByte() {
        val struct = createStruct(BYTE)
        struct.writeByte(0, 0x7F.toByte())
        assertEquals(0x7F.toByte(), struct.readByte(0))
    }

    @Test
    fun testShort() {
        val struct = createStruct(SHORT)
        struct.writeShort(0, 0x7FFF.toShort())
        assertEquals(0x7FFF.toShort(), struct.readShort(0))
    }

    @Test
    fun testInt() {
        val struct = createStruct(INT)
        struct.writeInt(0, 0x7FFFFFFF)
        assertEquals(0x7FFFFFFF, struct.readInt(0))
    }

    @Test
    fun testLong() {
        val struct = createStruct(LONG)
        struct.writeLong(0, 0x7FFFFFFFFFFFFFFF)
        assertEquals(0x7FFFFFFFFFFFFFFF, struct.readLong(0))
    }

    @Test
    fun testChar() {
        val struct = createStruct(CHAR)
        struct.writeChar(0, 'a')
        assertEquals('a', struct.readChar(0))
    }

    @Test
    fun testFloat() {
        val struct = createStruct(FLOAT)
        struct.writeFloat(0, 1.234f)
        assertEquals(1.234f, struct.readFloat(0))
    }

    @Test
    fun testDouble() {
        val struct = createStruct(DOUBLE)
        struct.writeDouble(0, 1.234)
        assertEquals(1.234, struct.readDouble(0))
    }

    @Test
    fun testBoolean() {
        val struct = createStruct(BOOLEAN)
        struct.writeBoolean(0, true)
        assertTrue(struct.readBoolean(0))
    }

    @Test
    fun testMultiple() {
        val struct = createStruct(BYTE, INT, LONG, CHAR, FLOAT, DOUBLE, BOOLEAN)
        struct.writeByte(0, 0x7F.toByte())
        struct.writeInt(1, 0x7FFFFFFF)
        struct.writeLong(2, 0x7FFFFFFFFFFFFFFF)
        struct.writeChar(3, 'a')
        struct.writeFloat(4, 1.234f)
        struct.writeDouble(5, 1.234)
        struct.writeBoolean(6, true)

        assertEquals(0x7F.toByte(), struct.readByte(0))
        assertEquals(0x7FFFFFFF, struct.readInt(1))
        assertEquals(0x7FFFFFFFFFFFFFFF, struct.readLong(2))
        assertEquals('a', struct.readChar(3))
        assertEquals(1.234f, struct.readFloat(4))
        assertEquals(1.234, struct.readDouble(5))
        assertTrue(struct.readBoolean(6))
    }

    @Test
    fun testBytes() {
        val struct = createStruct(4)
        struct.writeByteArray(0, byteArrayOf(0x7F, 0x7F, 0x7F, 0x7F))
        assertArrayEquals(byteArrayOf(0x7F, 0x7F, 0x7F, 0x7F), struct.readByteArray(0))

        struct.writeByteArray(0, byteArrayOf(0x01, 0x02))
        assertArrayEquals(byteArrayOf(0x01, 0x02, 0, 0), struct.readByteArray(0))

        assertThrows(IllegalArgumentException::class.java) {
            struct.writeByteArray(0, byteArrayOf(0x01, 0x02, 0x03, 0x04, 0x05))
        }
    }

    @Test
    fun testString() {
        val struct = createStruct(5)
        struct.writeString(0, "Hi")
        assertEquals("Hi", struct.readString(0))

        struct.writeString(0, "Hello")
        assertEquals("Hello", struct.readString(0))

        assertThrows(IllegalArgumentException::class.java) {
            struct.writeString(0, "Hello!")
        }
    }

    @Test
    fun outOfBounds() {
        val struct = createStruct(BYTE)
        assertThrows(IndexOutOfBoundsException::class.java) {
            struct.writeByte(1, 0x7F.toByte())
        }
        assertThrows(IndexOutOfBoundsException::class.java) {
            struct.readByte(1)
        }
    }

    @Test
    fun wrongSize() {
        val struct = createStruct(0)
        // Byte
        assertThrows(IllegalArgumentException::class.java) {
            struct.writeByte(0, 0x7F)
        }
        assertThrows(IllegalArgumentException::class.java) {
            struct.readByte(0)
        }
        // Int
        assertThrows(IllegalArgumentException::class.java) {
            struct.writeInt(0, 0x7FFFFFFF)
        }
        assertThrows(IllegalArgumentException::class.java) {
            struct.readInt(0)
        }
        // Long
        assertThrows(IllegalArgumentException::class.java) {
            struct.writeLong(0, 0x7FFFFFFFFFFFFFFF)
        }
        assertThrows(IllegalArgumentException::class.java) {
            struct.readLong(0)
        }
        // Short
        assertThrows(IllegalArgumentException::class.java) {
            struct.writeShort(0, 0x7FFF)
        }
        assertThrows(IllegalArgumentException::class.java) {
            struct.readShort(0)
        }
        // Char
        assertThrows(IllegalArgumentException::class.java) {
            struct.writeChar(0, 'a')
        }
        assertThrows(IllegalArgumentException::class.java) {
            struct.readChar(0)
        }
        // Float
        assertThrows(IllegalArgumentException::class.java) {
            struct.writeFloat(0, 1.234f)
        }
        assertThrows(IllegalArgumentException::class.java) {
            struct.readFloat(0)
        }
        // Double
        assertThrows(IllegalArgumentException::class.java) {
            struct.writeDouble(0, 1.234)
        }
        assertThrows(IllegalArgumentException::class.java) {
            struct.readDouble(0)
        }
        // Boolean
        assertThrows(IllegalArgumentException::class.java) {
            struct.writeBoolean(0, true)
        }
        assertThrows(IllegalArgumentException::class.java) {
            struct.readBoolean(0)
        }
    }

}