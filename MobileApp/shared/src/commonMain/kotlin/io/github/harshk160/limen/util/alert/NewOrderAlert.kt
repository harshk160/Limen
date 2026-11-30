package io.github.harshk160.limen.util.alert

interface NewOrderAlert {
    fun play()
}

object NoOpNewOrderAlert : NewOrderAlert {
    override fun play() = Unit
}
