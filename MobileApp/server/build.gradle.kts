plugins {
    id("org.jetbrains.kotlin.jvm")
    alias(libs.plugins.kotlinx.serialization)
    application
}

kotlin {
    jvmToolchain(17)
}

application {
    mainClass.set("io.github.harshk160.limen.server.ApplicationKt")
}

dependencies {
    implementation(project(":libs:core"))
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.netty)
    implementation(libs.ktor.server.auth)
    implementation(libs.ktor.server.auth.jwt)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.server.status.pages)
    implementation(libs.ktor.server.call.id)
    implementation(libs.ktor.server.call.logging)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.logback.classic)

    testImplementation(libs.ktor.server.test.host)
    testImplementation(kotlin("test"))
}
