# Luna
A library of useful Kotlin utilities.

## Installation (Gradle)
Available on [JitPack](https://jitpack.io/#kylecorry31/luna).

```gradle
repositories {
    maven { url 'https://jitpack.io' }
}

dependencies {
    implementation 'com.github.kylecorry31:luna:<version>'
}
```

## Verification and property testing

The helpers in `com.kylecorry.luna.testing` throw `AssertionError` on the first counterexample and work without a test framework.

```kotlin
// Check every input in a nonempty finite domain.
verifyForAll(-100..100) { x -> x * x >= 0 }

// Check every reachable state of a three-position dial, including its initial state.
verifyInvariant(initial = 0, successors = { position ->
    listOf((position + 1) % 3, (position + 2) % 3)
}) { position -> position in 0..2 }

// Sample inputs. Pass the reported seed to replay a failure.
checkProperty(iterations = 1000, generate = { nextInt() }) { x ->
    x.toString().toInt() == x
}
```

Exhaustive checks establish the property only for the supplied domain or model. State exploration stores each distinct reachable state and reports a shortest path to a violation. Use immutable states and a finite graph. Random sampling cannot prove a property for all inputs. For reproducible tests, use the generator's random receiver and keep the property deterministic.

Use `checkStateMachine` to compare a system with a reference model after each generated operation. Each iteration starts with fresh instances. A failure reports the seed, iteration, step, and operation history.

```kotlin
checkStateMachine(
    model = { mutableListOf<Int>() },
    system = { java.util.PriorityQueue<Int>() },
    generate = { model -> if (model.isEmpty() || nextBoolean()) nextInt() else null }
) { model, queue, value ->
    if (value == null) {
        model.sort()
        model.removeAt(0) == queue.poll()
    } else {
        model.add(value)
        queue.add(value)
        model.size == queue.size
    }
}
```
