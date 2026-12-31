package com.kylecorry.luna.struct

import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyList
import com.kylecorry.lynx.anyLong
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import org.junit.jupiter.api.Test

/**
 * Reading integers which are stored one byte plane at a time.
 * Generated: every width, with values up to the largest it holds, after some unrelated bytes.
 */
class BytePlanesPropertyTest {

    private data class Planes(val width: Int, val offset: Int, val values: List<Long>)

    private fun anyPlanes() = anyValue {
        val width = anyInt(1, 7).value
        val values = anyList(anyLong(0, (1L shl (8 * width)) - 1), 0..32).value
        Planes(
            width = width,
            offset = anyInt(0, 15).value,
            values = values
        )
    }

    private fun write(planes: Planes): ByteArray {
        val (width, offset, values) = planes
        val data = ByteArray(offset + width * values.size)
        values.forEachIndexed { index, value ->
            repeat(width) { plane ->
                data[offset + plane * values.size + index] = (value ushr (8 * plane)).toByte()
            }
        }
        return data
    }

    @Test
    fun `values stored in byte planes read back unchanged`() {
        checkThat(anyPlanes()).satisfies { planes ->
            val data = write(planes)
            BytePlanes.readUnsigned(data, planes.offset, planes.values.size, planes.width).toList() == planes.values
        }
    }
}
