plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.serialization")
}
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    api("com.badlogicgames.gdx:gdx:1.14.2")
    api("com.badlogicgames.gdx:gdx-freetype:1.14.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
}
