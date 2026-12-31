package com.kylecorry.luna.extensions

import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.edgeCaseInt
import com.kylecorry.lynx.everySample
import org.junit.jupiter.api.Test
import kotlin.random.Random

/**
 * Picking items from a list by position.
 * Generated: a list and positions to keep, unsorted, repeated and out of range.
 */
class ListExtensionsPropertyTest {

    private data class Selection(val items: List<Int>, val indices: List<Int>)

    private fun Random.selection(): Selection {
        val items = List(edgeCaseInt(0..24)) { nextInt(10) }
        return Selection(items, List(edgeCaseInt(0..49)) { edgeCaseInt(-5..items.size + 4) })
    }

    @Test
    fun `each selected position is kept once, in list order`() {
        checkThat(everySample { selection() }).satisfies { (items, indices) ->
            items.filterIndices(indices) == indices.toSortedSet().mapNotNull { items.getOrNull(it) }
        }
    }
}
