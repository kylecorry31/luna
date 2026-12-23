package com.kylecorry.luna.time

class Throttle(private val maxTimeMs: Long) {

    private var lastTimeNanos: Long? = null

    fun isThrottled(): Boolean {
        val now = System.nanoTime()
        val throttled = lastTimeNanos?.let { (now - it) / 1_000_000 < maxTimeMs } ?: false
        if (!throttled) {
            lastTimeNanos = now
        }
        return throttled
    }

}