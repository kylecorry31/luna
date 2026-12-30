package com.kylecorry.luna.extensions

fun <K, V> Map<K, V>.changes(other: Map<K, V>): Collection<K> {
    return (keys + other.keys).filterTo(mutableSetOf()) {
        containsKey(it) != other.containsKey(it) || this[it] != other[it]
    }
}