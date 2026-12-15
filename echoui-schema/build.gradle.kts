plugins {
  id("org.jetbrains.kotlin.jvm")
  alias(libs.plugins.kotlin.serialization)
}

kotlin { jvmToolchain(21) }

dependencies {
  api("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
  testImplementation(libs.junit)
}
