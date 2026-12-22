plugins {
    alias(libs.plugins.kotlin.jvm)
}

// Plain Kotlin with no Android dependency, so the whole engine is testable on any JVM.
kotlin {
    compilerOptions { jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17 }
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.serialization.json)
}

tasks.test {
    val fixtures = rootDir.resolve("../shared/sleep-fixtures")
    inputs.dir(fixtures)
    systemProperty("fixtures", fixtures.path)
}
