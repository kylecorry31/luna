package com.kylecorry.luna.extensions

import com.kylecorry.lynx.checkProperty
import com.kylecorry.lynx.edgeInt
import org.junit.jupiter.api.Test
import kotlin.random.Random

/**
 * Picking items from a list by position.
 * Generated: a list and positions to keep, unsorted, repeated and out of range.
 */
class ListExtensionsPropertyTest {

    private data class Selection(val items: List<Int>, val indices: List<Int>)

    private fun Random.selection(): Selection {
        val items = List(edgeInt(0..24)) { nextInt(10) }
        return Selection(items, List(edgeInt(0..49)) { edgeInt(-5..items.size + 4) })
    }

    @Test
    fun `each selected position is kept once, in list order`() {
        checkProperty(seed = 1, generate = { selection() }) { (items, indices) ->
            items.filterIndices(indices) == indices.toSortedSet().mapNotNull { items.getOrNull(it) }
        }
    }
}
