package com.kylecorry.luna.struct

import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.edgeCaseInt
import com.kylecorry.lynx.edgeCaseLong
import com.kylecorry.lynx.everySample
import org.junit.jupiter.api.Test
import kotlin.random.Random

/**
 * Reading integers which are stored one byte plane at a time.
 * Generated: every width, with values up to the largest it holds, after some unrelated bytes.
 */
class BytePlanesPropertyTest {

    private data class Planes(val width: Int, val offset: Int, val values: List<Long>)

    private fun Random.planes(): Planes {
        val width = edgeCaseInt(1..7)
        val values = List(edgeCaseInt(0..32)) { edgeCaseLong(0L..<(1L shl (8 * width))) }
        return Planes(width, edgeCaseInt(0..15), values)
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
        checkThat(everySample(500) { planes() }).satisfies { planes ->
            val data = write(planes)
            BytePlanes.readUnsigned(data, planes.offset, planes.values.size, planes.width).toList() == planes.values
        }
    }
}
