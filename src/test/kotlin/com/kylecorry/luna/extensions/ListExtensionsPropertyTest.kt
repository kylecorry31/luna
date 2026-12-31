package com.kylecorry.luna.extensions

import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyList
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import org.junit.jupiter.api.Test

/**
 * Picking items from a list by position.
 * Generated: a list and positions to keep, unsorted, repeated and out of range.
 */
class ListExtensionsPropertyTest {

    private data class Selection(val items: List<Int>, val indices: List<Int>)

    private fun anySelection() = anyValue {
        val items = anyList(anyInt(0, 9), 0..24).value
        Selection(
            items = items,
            indices = anyList(anyInt(-5, items.size + 4), 0..49).value
        )
    }

    @Test
    fun `each selected position is kept once, in list order`() {
        checkThat(anySelection()).satisfies { (items, indices) ->
            items.filterIndices(indices) == indices.toSortedSet().mapNotNull { items.getOrNull(it) }
        }
    }
}
