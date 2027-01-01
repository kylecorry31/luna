package com.kylecorry.luna.hooks

import com.kylecorry.luna.equality.EqualityChangeDetector

/**
 * The hooks of a component that describes itself with an update function, such as a screen. Each hook is found by its position
 * in the update, so the same ones have to be called in the same order every time.
 *
 * Everything lasts until [reset], except for what is in the [RetainedHooks].
 *
 * State can be set from any thread. Everything else has to be called from one thread.
 *
 * @param retained holds the state and retained values
 * @param isOrderChecked true to throw an [IllegalStateException] when the order of the hooks changes. Otherwise, the hooks that
 * moved start over.
 * @param onUpdateNeeded called each time state changes. It should schedule an [update].
 */
class ComponentHooks(
    private val retained: RetainedHooks = RetainedHooks(),
    private val isOrderChecked: Boolean = true,
    private val onUpdateNeeded: () -> Unit
) {

    private class PendingEffect(val effect: ScopedEffect, val action: EffectScope.() -> Unit)

    private class ScopedEffect {
        val changes = EqualityChangeDetector()
        var scope = EffectScope()
    }

    private val hooks = mutableListOf<Any>()
    private var position = 0
    private val pendingEffects = ArrayDeque<PendingEffect>()

    /**
     * True before the first update, and after state changes
     */
    @Volatile
    var needsUpdate = true
        private set

    init {
        retained.onStateChanged = ::requestUpdate
    }

    /**
     * Runs the [action], which calls the hooks, and then the effects whose values changed. The effects that are being replaced
     * are all cleaned up first, in reverse order.
     */
    fun update(action: () -> Unit) {
        needsUpdate = false
        position = 0
        action()
        runPendingEffects()
    }

    /**
     * Cleans up the effects, and forgets everything that isn't retained
     */
    fun reset() {
        val effects = hooks.filterIsInstance<ScopedEffect>()
        hooks.clear()
        pendingEffects.clear()
        needsUpdate = true
        effects.reversed().forEach { it.scope.dispose() }
    }

    /**
     * Runs the [action] after the update if the values changed
     */
    fun effect(vararg values: Any?, action: EffectScope.() -> Unit) {
        val effect = hook { ScopedEffect() }
        if (effect.changes.hasChanges(values)) {
            pendingEffects.add(PendingEffect(effect, action))
        }
    }

    /**
     * Creates the value again only if the values changed
     */
    fun <T> memo(vararg values: Any?, value: () -> T): T {
        return hook { MemoizedValue<T>() }.getOrPut(*values, value = value)
    }

    /**
     * A [memo] that is kept by the [RetainedHooks]
     */
    fun <T> retainedMemo(vararg values: Any?, value: () -> T): T {
        return hook { retained.value<T>(position) }.getOrPut(*values, value = value)
    }

    /**
     * State that lasts until [reset]
     */
    fun <T> state(initialValue: T): State<T> {
        return hook { State(initialValue, ::requestUpdate) }
    }

    /**
     * State that is kept by the [RetainedHooks]
     */
    fun <T> retainedState(initialValue: T): State<T> {
        return hook { retained.state(position, initialValue) }
    }

    fun <T> ref(initialValue: T): Ref<T> {
        return hook { Ref(initialValue) }
    }

    private fun requestUpdate() {
        needsUpdate = true
        onUpdateNeeded()
    }

    private fun runPendingEffects() {
        pendingEffects.reversed().forEach { it.effect.scope.dispose() }
        // An effect can reset the hooks, such as by closing the screen, which clears the effects that are left
        while (pendingEffects.isNotEmpty()) {
            val pending = pendingEffects.removeFirst()
            pending.effect.scope = EffectScope()
            pending.action(pending.effect.scope)
        }
    }

    private inline fun <reified T : Any> hook(create: () -> T): T {
        val existing = hooks.getOrNull(position)
        if (existing !is T) {
            check(existing == null || !isOrderChecked) {
                "Hooks have to be called in the same order every update. Hook $position was a " +
                        "${existing?.javaClass?.simpleName}, but is now a ${T::class.java.simpleName}."
            }
            (existing as? ScopedEffect)?.scope?.dispose()
            val created = create()
            if (existing == null) hooks.add(created) else hooks[position] = created
        }
        return hooks[position++] as T
    }
}
