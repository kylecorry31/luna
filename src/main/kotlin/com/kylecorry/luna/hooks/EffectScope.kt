package com.kylecorry.luna.hooks

/**
 * What the action of an effect can do besides its work
 */
class EffectScope {
    private val cleanups = mutableListOf<() -> Unit>()

    /**
     * @param cleanup runs before the effect runs again, or when what it belongs to is removed
     */
    fun onDispose(cleanup: () -> Unit) {
        cleanups.add(cleanup)
    }

    /**
     * Runs the cleanups, with the newest first. They only run once.
     */
    fun dispose() {
        val cleanupsToRun = cleanups.reversed()
        cleanups.clear()
        cleanupsToRun.forEach { it() }
    }
}
