package com.kylecorry.luna.testing

import kotlin.random.Random

/** Checks every value in a finite, nonempty domain, stopping at the first counterexample. */
fun <T> verifyForAll(domain: Iterable<T>, property: (T) -> Boolean) {
    val values = domain.iterator()
    require(values.hasNext()) { "The domain must not be empty" }
    while (values.hasNext()) {
        val value = values.next()
        verifyCase({ "input=$value" }) { property(value) }
    }
}

/**
 * Checks the invariant on every state reachable from [initial], including [initial] itself.
 * The reachable graph must be finite. States must have stable equality and hash codes,
 * and equal states must have equivalent successors. Failures include a shortest path.
 */
fun <S> verifyInvariant(initial: S, successors: (S) -> Iterable<S>, invariant: (S) -> Boolean) {
    val parents = mutableMapOf(initial to initial)
    val pending = ArrayDeque<S>()
    pending.addLast(initial)
    while (pending.isNotEmpty()) {
        val state = pending.removeFirst()
        verifyCase({
            val path = mutableListOf(state)
            while (path.last() != initial) {
                path.add(parents.getValue(path.last()))
            }
            "path=${path.asReversed().joinToString(" -> ")}"
        }) { invariant(state) }

        for (next in successors(state)) {
            if (next !in parents) {
                parents[next] = state
                pending.addLast(next)
            }
        }
    }
}

/** Samples [generate] using a seeded random stream. Replay a failure with the reported seed. */
fun <T> checkProperty(
    iterations: Int = 100,
    seed: Int = Random.nextInt(),
    generate: Random.() -> T,
    property: (T) -> Boolean
) {
    require(iterations > 0) { "Iterations must be positive" }
    val random = Random(seed)
    repeat(iterations) { index ->
        val value = withContextOnFailure({ "seed=$seed, iteration=${index + 1}, generating input" }) {
            random.generate()
        }
        verifyCase({ "seed=$seed, iteration=${index + 1}, input=$value" }) { property(value) }
    }
}

/**
 * Runs independent sequences of [steps] operations against a fresh model and system.
 * [generate] may inspect the current model. [step] applies the operation to both and
 * returns whether they agree. Replay a failure with the same seed and sequence length.
 */
fun <M, S, O> checkStateMachine(
    iterations: Int = 100,
    steps: Int = 50,
    seed: Int = Random.nextInt(),
    model: () -> M,
    system: () -> S,
    generate: Random.(M) -> O,
    step: (M, S, O) -> Boolean
) {
    require(iterations > 0) { "Iterations must be positive" }
    require(steps > 0) { "Steps must be positive" }
    val random = Random(seed)
    repeat(iterations) { iteration ->
        val context = "seed=$seed, iteration=${iteration + 1}"
        val expected = withContextOnFailure({ context }, model)
        val actual = withContextOnFailure({ context }, system)
        val history = mutableListOf<O>()
        repeat(steps) { index ->
            val operation = withContextOnFailure({ "$context, step=${index + 1}, generating operation" }) {
                random.generate(expected)
            }
            history.add(operation)
            verifyCase({ "$context, step=${index + 1}, operations=$history" }) {
                step(expected, actual, operation)
            }
        }
    }
}

private inline fun verifyCase(context: () -> String, property: () -> Boolean) {
    if (!withContextOnFailure(context, property)) {
        throw AssertionError("Property failed for ${context()}")
    }
}

private inline fun <T> withContextOnFailure(context: () -> String, block: () -> T): T {
    return try {
        block()
    } catch (e: AssertionError) {
        throw AssertionError("Property failed for ${context()}", e)
    } catch (e: Exception) {
        if (e is java.util.concurrent.CancellationException || e is InterruptedException) throw e
        throw AssertionError("Property threw for ${context()}", e)
    }
}
