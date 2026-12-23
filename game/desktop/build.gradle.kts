plugins {
    id("org.jetbrains.kotlin.jvm")
    application
}
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    implementation(project(":core"))
    implementation("com.badlogicgames.gdx:gdx-backend-lwjgl3:1.14.2")
    implementation("com.badlogicgames.gdx:gdx-platform:1.14.2:natives-desktop")
    implementation("com.badlogicgames.gdx:gdx-freetype-platform:1.14.2:natives-desktop")
}
application { mainClass.set("com.imtrinity94.rubbleguard.DesktopKt") }
tasks.named<JavaExec>("run") { workingDir = rootProject.file("assets") }
