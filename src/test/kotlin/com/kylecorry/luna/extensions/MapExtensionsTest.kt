package com.kylecorry.luna.extensions

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MapExtensionsTest {

    @Test
    fun changesReturnsAddedRemovedAndChangedKeys() {
        val before = mapOf("same" to 1, "changed" to 1, "removed" to 1)
        val after = mapOf("same" to 1, "changed" to 2, "added" to 1)

        assertEquals(setOf("changed", "removed", "added"), after.changes(before).toSet())
    }

    @Test
    fun changesIncludesKeysWithNullValuesWhichWereAddedOrRemoved() {
        val withNull = mapOf<String, Int?>("key" to null)

        assertEquals(setOf("key"), withNull.changes(emptyMap()).toSet())
        assertEquals(setOf("key"), emptyMap<String, Int?>().changes(withNull).toSet())
    }
}
