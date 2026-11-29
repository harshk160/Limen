package io.github.harshk160.limen.util.logging

import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.dsl.module

/**
 * Shared test [Logger] registered once in Koin so [AppLogger]'s cached logger list works
 * regardless of test execution order within the JVM.
 */
object TestCapturingLogger : Logger {
    val messages = mutableListOf<String>()

    fun ensureStarted() {
        clear()
        if (GlobalContext.getOrNull() == null) {
            startKoin {
                modules(
                    module {
                        single<Logger> { this@TestCapturingLogger }
                    },
                )
            }
        }
    }

    fun clear() {
        messages.clear()
    }

    override fun initialize(isDebug: Boolean) {}

    override fun e(
        message: String,
        throwable: Throwable?,
        tag: String?,
    ) {
        messages += "E:$message:${throwable?.message.orEmpty()}"
    }

    override fun d(
        message: String,
        throwable: Throwable?,
        tag: String?,
    ) {
        messages += "D:$message:${throwable?.message.orEmpty()}"
    }

    override fun i(
        message: String,
        throwable: Throwable?,
        tag: String?,
    ) {
        messages += "I:$message:${throwable?.message.orEmpty()}"
    }
}
