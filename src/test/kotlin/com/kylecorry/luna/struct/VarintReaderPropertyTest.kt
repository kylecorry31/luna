package com.kylecorry.luna.struct

import com.kylecorry.lynx.anyLong
import com.kylecorry.lynx.checkThat
import org.junit.jupiter.api.Test

/**
 * Reading variable length integers.
 * Generated: any 64 bit value, read as unsigned.
 */
class VarintReaderPropertyTest {

    // Read as unsigned, so negative numbers are the largest values
    private fun anyUnsigned() = anyLong()

    private fun encode(value: Long): ByteArray {
        var remaining = value.toULong()
        val bytes = mutableListOf<Byte>()
        while (remaining >= 128uL) {
            bytes.add((remaining % 128uL + 128uL).toByte())
            remaining /= 128uL
        }
        bytes.add(remaining.toByte())
        return bytes.toByteArray()
    }

    // A second value follows, to show where the first one ended
    @Test
    fun `an encoded value reads back and only its own bytes are consumed`() {
        checkThat(anyUnsigned()).satisfies { value ->
            val bytes = encode(value)
            val reader = VarintReader(bytes + 42.toByte())
            reader.nextLong() == value && reader.offset == bytes.size && reader.nextInt() == 42
        }
    }
}
