plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}
kotlin {
    jvmToolchain(17)
    compilerOptions { optIn.add("kotlin.time.ExperimentalTime") }
}
dependencies {
    api(libs.kotlinx.datetime)
    api(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
}
