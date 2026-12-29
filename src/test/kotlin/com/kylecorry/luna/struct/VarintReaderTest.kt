package com.kylecorry.luna.struct

import com.kylecorry.luna.testing.checkProperty
import com.kylecorry.luna.testing.verifyForAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class VarintReaderTest {
    @Test
    fun roundTripsUnsignedValuesAndConsumesExactlyOneEncoding() {
        checkProperty(iterations = 1000, seed = 31, generate = { nextLong() }) { value ->
            var remaining = value.toULong()
            val bytes = mutableListOf<Byte>()
            while (remaining >= 128uL) {
                bytes.add((remaining % 128uL + 128uL).toByte())
                remaining /= 128uL
            }
            bytes.add(remaining.toByte())
            val reader = VarintReader(bytes.toByteArray() + 42.toByte())
            reader.nextLong() == value && reader.offset == bytes.size && reader.nextInt() == 42
        }
    }

    @Test
    fun onlyOnePayloadBitFitsInTheTenthByte() {
        verifyForAll(0..255) { last ->
            val reader = VarintReader(ByteArray(9) { 0x80.toByte() } + last.toByte())
            if (last <= 1) {
                reader.nextLong() == (last.toLong() shl 63) && reader.offset == 10
            } else {
                assertThrows(IllegalArgumentException::class.java) { reader.nextLong() }
                true
            }
        }
    }


    @Test
    fun readsVarintsInOrder() {
        val data = byteArrayOf(0x00, 0x7F, 0x80.toByte(), 0x01, 0xE5.toByte(), 0x8E.toByte(), 0x26)
        val reader = VarintReader(data)

        assertEquals(0, reader.nextInt())
        assertEquals(127, reader.nextInt())
        assertEquals(128, reader.nextInt())
        assertEquals(624485L, reader.nextLong())
        assertEquals(data.size, reader.offset)
    }

    @Test
    fun startsAtTheOffset() {
        assertEquals(1, VarintReader(byteArrayOf(0x7F, 0x01), offset = 1).nextInt())
    }

    @Test
    fun rejectsValuesThatDoNotFit() {
        val tooLarge = byteArrayOf(0x80.toByte(), 0x80.toByte(), 0x80.toByte(), 0x80.toByte(), 0x10)
        assertThrows(IllegalArgumentException::class.java) { VarintReader(tooLarge).nextInt() }
        assertThrows(IllegalArgumentException::class.java) { VarintReader(ByteArray(11) { 0x80.toByte() }).nextLong() }
        assertThrows(IndexOutOfBoundsException::class.java) { VarintReader(byteArrayOf(0x80.toByte())).nextLong() }
    }
}
