package com.kylecorry.luna.struct

import com.kylecorry.luna.testing.checkProperty
import com.kylecorry.luna.testing.verifyForAll
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class BytePlanesTest {
    @Test
    fun reconstructsUnsignedValuesAtEveryWidth() {
        verifyForAll(1..7) { width ->
            checkProperty(seed = width, generate = {
                nextInt(16) to List(nextInt(33)) { nextLong(1L shl (8 * width)) }
            }) { (offset, values) ->
                val data = ByteArray(offset + width * values.size)
                values.forEachIndexed { index, value ->
                    repeat(width) { plane ->
                        data[offset + plane * values.size + index] = (value ushr (8 * plane)).toByte()
                    }
                }
                BytePlanes.readUnsigned(data, offset, values.size, width).toList() == values
            }
            true
        }
    }


    @Test
    fun readsValuesStoredByByte() {
        // A header byte, then byte 0 of 0x0102, 0x03FF, 0xFF00, then byte 1 of each
        val data = byteArrayOf(0x55, 0x02, 0xFF.toByte(), 0x00, 0x01, 0x03, 0xFF.toByte())

        assertArrayEquals(longArrayOf(0x0102, 0x03FF, 0xFF00), BytePlanes.readUnsigned(data, 1, 3, 2))
        assertArrayEquals(longArrayOf(0x02, 0xFF), BytePlanes.readUnsigned(data, 1, 2, 1))
    }

    @Test
    fun rejectsPlanesPastTheEnd() {
        assertThrows(IllegalArgumentException::class.java) { BytePlanes.readUnsigned(ByteArray(5), 0, 3, 2) }
        assertThrows(IllegalArgumentException::class.java) { BytePlanes.readUnsigned(ByteArray(5), 0, 1, 8) }
    }
}
