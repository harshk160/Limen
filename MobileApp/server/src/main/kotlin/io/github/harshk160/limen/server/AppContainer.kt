package io.github.harshk160.limen.server

/** Manual composition root for the Limen server (no DI library, per ADR-0004). */
class AppContainer(
    val config: ServerConfig,
)
