package io.github.harshk160.limen.server

import java.util.concurrent.atomic.AtomicLong

class FakeClock(
    initialMillis: Long = 1_700_000_000_000L,
) : ServerClock {
    private val currentMillis = AtomicLong(initialMillis)

    override fun nowMillis(): Long = currentMillis.get()

    fun set(millis: Long) {
        currentMillis.set(millis)
    }

    fun advanceBy(deltaMillis: Long) {
        currentMillis.addAndGet(deltaMillis)
    }
}
