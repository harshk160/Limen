plugins {
    id("configure-kmp-library-module")
    alias(libs.plugins.kotlinx.serialization)
}

kotlin {
    jvmToolchain(17)

    android {
        namespace = "io.github.harshk160.limen.core"
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }

        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
