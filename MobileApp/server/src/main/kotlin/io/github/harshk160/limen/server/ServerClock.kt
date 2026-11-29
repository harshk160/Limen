package io.github.harshk160.limen.server

interface ServerClock {
    fun nowMillis(): Long
}

object SystemServerClock : ServerClock {
    override fun nowMillis(): Long = System.currentTimeMillis()
}
