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
        versionCode = 1901
        versionName = "0.19.1"
    }

    // One fixed key for every build, so a new APK installs over the previous one.
    // It is public and only for installing the APK directly from GitHub. Google Play uses the private upload key.
    signingConfigs {
        create("sideload") {
            storeFile = rootProject.file("signing/sideload.keystore")
            storePassword = "rubbleguard"
            keyAlias = "rubbleguard"
            keyPassword = "rubbleguard"
        }
        // Google Play upload key, from GitHub secrets, never from the repo. Used only with -Pplay=true.
        val uploadStore = System.getenv("UPLOAD_KEYSTORE_PATH")
        if (uploadStore != null && file(uploadStore).exists()) {
            create("upload") {
                storeFile = file(uploadStore)
                storePassword = System.getenv("UPLOAD_STORE_PASSWORD")
                keyAlias = System.getenv("UPLOAD_KEY_ALIAS")
                keyPassword = System.getenv("UPLOAD_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug { signingConfig = signingConfigs.getByName("sideload") }
        release {
            isMinifyEnabled = false
            val forPlay = project.hasProperty("play") && signingConfigs.findByName("upload") != null
            signingConfig = signingConfigs.getByName(if (forPlay) "upload" else "sideload")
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
