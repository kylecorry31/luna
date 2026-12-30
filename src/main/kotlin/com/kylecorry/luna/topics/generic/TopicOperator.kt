package com.kylecorry.luna.topics.generic

import java.util.*

/**
 * @param currentValue calculates the value from the base topic (given the last known value). It is used while there are
 * no subscribers, since the base topic is not observed then. Defaults to the last known value.
 */
class TopicOperator<V: Any, T: Any>(
    private val baseTopic: ITopic<V>,
    initialValue: Optional<T> = Optional.empty(),
    private val onSubscriberAdded: (count: Int, subscriber: Subscriber<T>, result: Topic<T>) -> Unit = { _, _, _ -> },
    private val onSubscriberRemoved: (count: Int, subscriber: Subscriber<T>, result: Topic<T>) -> Unit = { _, _, _ -> },
    private val currentValue: (last: Optional<T>) -> Optional<T> = { it },
    private val onValue: (Topic<T>, ITopic<V>, V) -> Unit,
) :
    BaseTopic<T>() {

    override val topic = Topic(
        { count, subscriber ->
            onSubscriberAdded(count, subscriber)
        },
        { count, subscriber ->
            onSubscriberRemoved(count, subscriber)
        },
        initialValue
    )

    @Volatile
    private var isObservingBase = false

    override val value: Optional<T>
        get() = if (isObservingBase) topic.value else currentValue(topic.value)

    private fun onSubscriberAdded(count: Int, subscriber: Subscriber<T>){
        val publishesBefore = topic.publishCount
        if (count == 1) startObservingBase()
        // A value published while starting to observe the base topic has already reached this subscriber
        if (topic.publishCount == publishesBefore) {
            onSubscriberAdded(count, subscriber, topic)
        }
    }

    private fun startObservingBase() {
        val last = topic.value
        isObservingBase = true
        baseTopic.subscribe(this::onValue)
        val current = currentValue(last)
        // The base topic may have already published a newer value
        if (topic.value === last) {
            topic.value = current
        }
    }

    private fun onSubscriberRemoved(count: Int, subscriber: Subscriber<T>){
        onSubscriberRemoved(count, subscriber, topic)
        if (count == 0) {
            isObservingBase = false
            baseTopic.unsubscribe(this::onValue)
        }
    }

    private fun onValue(value: V): Boolean {
        onValue(topic, baseTopic, value)
        return true
    }
}