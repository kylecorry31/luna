package com.kylecorry.luna.topics.generic

import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.edgeCaseInt
import com.kylecorry.lynx.everySample
import org.junit.jupiter.api.Test
import java.util.Optional
import kotlin.random.Random

/**
 * Topics derived from other topics.
 * Generated: a chain of operators over a source topic which may start with a value, and random sequences
 * of publishing to the source and subscribing to the end of the chain.
 */
class TopicOperatorPropertyTest {

    private enum class Operator { Increment, Even, Distinct, Tap, Replay }

    private sealed interface Event {
        data class Publish(val value: Int) : Event
        data class Subscribe(val subscriber: Int) : Event
        data class Unsubscribe(val subscriber: Int) : Event
    }

    private data class Case(val initial: Int?, val operators: List<Operator>, val events: List<Event>)

    private fun Random.case(operators: List<Operator>) = Case(
        if (nextBoolean()) edgeCaseInt(0..3) else null,
        List(edgeCaseInt(1..4)) { operators.random(this) },
        List(edgeCaseInt(0..15)) {
            when (nextInt(4)) {
                0, 1 -> Event.Publish(edgeCaseInt(0..3))
                2 -> Event.Subscribe(nextInt(2))
                else -> Event.Unsubscribe(nextInt(2))
            }
        }
    )

    private class Chain(case: Case) {
        val source = Topic<Int>(defaultValue = Optional.ofNullable(case.initial))
        val result: ITopic<Int> = case.operators.fold(source as ITopic<Int>) { topic, operator ->
            when (operator) {
                Operator.Increment -> topic.map { it + 1 }
                Operator.Even -> topic.filter { it % 2 == 0 }
                Operator.Distinct -> topic.distinct()
                Operator.Tap -> topic.tap {}
                Operator.Replay -> topic.replay()
            }
        }
        private val subscribers: List<Subscriber<Int>> = List(2) { { _ -> true } }

        fun apply(event: Event) {
            when (event) {
                is Event.Publish -> source.publish(event.value)
                is Event.Subscribe -> result.subscribe(subscribers[event.subscriber])
                is Event.Unsubscribe -> result.unsubscribe(subscribers[event.subscriber])
            }
        }
    }

    // Filters are left out, since which value they last kept depends on when they were subscribed
    @Test
    fun `an operator's value matches its source whether or not it is subscribed`() {
        val operators = Operator.entries - Operator.Even
        checkThat(everySample(500) { case(operators) }).satisfies { case ->
            val chain = Chain(case)
            val increments = case.operators.count { it == Operator.Increment }
            case.events.all { event ->
                chain.apply(event)
                chain.result.value == chain.source.value.map { it + increments }
            }
        }
    }

    @Test
    fun `a filtered value always passes the filter`() {
        val operators = listOf(Operator.Even, Operator.Distinct, Operator.Replay)
        checkThat(everySample(500) { case(operators) }).satisfies { case ->
            val chain = Chain(case)
            val isFiltered = Operator.Even in case.operators
            case.events.all { event ->
                chain.apply(event)
                !isFiltered || chain.result.value.map { it % 2 == 0 }.orElse(true)
            }
        }
    }

    @Test
    fun `a new subscriber of a replaying topic is given the current value exactly once`() {
        checkThat(everySample(500) {
            val case = case(Operator.entries)
            case.copy(operators = case.operators + Operator.Replay)
        }).satisfies { case ->
            val chain = Chain(case)
            case.events.forEach { chain.apply(it) }
            val received = mutableListOf<Int>()
            chain.result.subscribe { received.add(it); true }
            val current = chain.result.value
            received == if (current.isPresent) listOf(current.get()) else emptyList()
        }
    }
}
