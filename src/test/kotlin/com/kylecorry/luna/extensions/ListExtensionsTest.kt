package com.kylecorry.luna.extensions

import com.kylecorry.lynx.checkProperty
import org.junit.jupiter.api.Test

class ListExtensionsTest {

    @Test
    fun filterIndicesKeepsEachSelectedPositionOnceInSourceOrder() {
        checkProperty(seed = 83, generate = {
            val items = List(nextInt(25)) { nextInt(10) }
            items to List(nextInt(50)) { nextInt(-5, items.size + 5) }
        }) { (items, indices) ->
            val expected = indices.toSortedSet().mapNotNull { items.getOrNull(it) }
            items.filterIndices(indices) == expected
        }
    }
}
