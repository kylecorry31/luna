package com.kylecorry.luna.struct

import com.kylecorry.lynx.checkProperty
import com.kylecorry.lynx.edgeInt
import com.kylecorry.lynx.edgeLong
import org.junit.jupiter.api.Test
import kotlin.random.Random

/**
 * Reading integers which are stored one byte plane at a time.
 * Generated: every width, with values up to the largest it holds, after some unrelated bytes.
 */
class BytePlanesPropertyTest {

    private data class Planes(val width: Int, val offset: Int, val values: List<Long>)

    private fun Random.planes(): Planes {
        val width = edgeInt(1..7)
        val values = List(edgeInt(0..32)) { edgeLong(0L..<(1L shl (8 * width))) }
        return Planes(width, edgeInt(0..15), values)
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
        checkProperty(500, seed = 1, generate = { planes() }) { planes ->
            val data = write(planes)
            BytePlanes.readUnsigned(data, planes.offset, planes.values.size, planes.width).toList() == planes.values
        }
    }
}
