package com.kylecorry.luna.subscriptions

import com.kylecorry.luna.subscriptions.generic.Subscription

/**
 * @param bufferSize the number of events held for a busy subscriber, after which its oldest events are dropped
 */
class EventBus<T>(private val bufferSize: Int = 64) {
    private val subscriptions = mutableMapOf<String, Subscription<T>>()
    private val subscriptionLock = Any()

    fun publish(topicId: String, value: T) {
        val subscription = synchronized(subscriptionLock) {
            subscriptions[topicId]
        }
        subscription?.publish(value)
    }

    fun subscribe(topicId: String, callback: suspend (T) -> Unit) {
        synchronized(subscriptionLock) {
            val topic = subscriptions.getOrPut(topicId) {
                Subscription(bufferSize = bufferSize)
            }
            topic.subscribe(callback)
        }
    }

    fun unsubscribe(topicId: String, callback: suspend (T) -> Unit) {
        synchronized(subscriptionLock) {
            val topic = subscriptions[topicId]
            topic?.unsubscribe(callback)
        }
    }
}
