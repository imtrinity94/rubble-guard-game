plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.imtrinity94.rubbleguard"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.imtrinity94.rubbleguard"
        minSdk = 26
        targetSdk = 36
        versionCode = 1903
        versionName = "0.19.3"
    }

    // The sideload key is in this repo, so anyone can sign with it. It is only for test builds.
    signingConfigs {
        create("sideload") {
            storeFile = rootProject.file("signing/sideload.keystore")
            storePassword = "rubbleguard"
            keyAlias = "rubbleguard"
            keyPassword = "rubbleguard"
        }
        // The private key for public releases and Google Play, from GitHub secrets, never from the repo.
        val privateStore = System.getenv("UPLOAD_KEYSTORE_PATH")
        if (privateStore != null && file(privateStore).exists()) {
            create("private") {
                storeFile = file(privateStore)
                storePassword = System.getenv("UPLOAD_STORE_PASSWORD")
                keyAlias = System.getenv("UPLOAD_KEY_ALIAS").orEmpty().ifEmpty { "rubbleguard" }
                keyPassword = System.getenv("UPLOAD_KEY_PASSWORD").orEmpty().ifEmpty { storePassword }
            }
        }
    }

    buildTypes {
        debug { signingConfig = signingConfigs.getByName("sideload") }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("private") ?: signingConfigs.getByName("sideload")
        }
    }

    sourceSets["main"].assets.srcDir(rootProject.file("assets"))
    sourceSets["main"].jniLibs.srcDir(layout.buildDirectory.dir("natives").get().asFile)

    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

val abis = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
val natives = abis.associateWith { configurations.create("natives-$it") { isTransitive = false } }

dependencies {
    implementation(project(":core"))
    implementation("com.badlogicgames.gdx:gdx-backend-android:1.14.2")
    implementation("com.google.android.gms:play-services-games-v2:22.1.0")
    for ((abi, into) in natives) for (lib in listOf("gdx-platform", "gdx-freetype-platform")) into("com.badlogicgames.gdx:$lib:1.14.2:natives-$abi")
}

// libGDX ships its native code in jars, one per processor type; Android wants a folder for each
val copyNatives = tasks.register<Sync>("copyNatives") {
    for ((abi, from) in natives) from(provider { from.map { zipTree(it) } }) { include("*.so"); into(abi) }
    into(layout.buildDirectory.dir("natives"))
}
tasks.named("preBuild") { dependsOn(copyNatives) }
