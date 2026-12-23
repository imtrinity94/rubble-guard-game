plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// The game itself is the index.html at the top of the repo, the same file the website serves.
val gameFiles = tasks.register<Sync>("gameFiles") {
    from(rootProject.file("..")) {
        include("index.html", "fonts/**")
    }
    into(layout.buildDirectory.dir("game"))
}

android {
    namespace = "com.imtrinity94.rubbleguard"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.imtrinity94.rubbleguard"
        minSdk = 26
        targetSdk = 36
        versionCode = 1800
        versionName = "0.18.0"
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

    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("game").get().asFile)

    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

tasks.named("preBuild") { dependsOn(gameFiles) }

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.webkit:webkit:1.12.1")
    implementation("androidx.window:window:1.3.0")
    implementation("com.google.android.gms:play-services-games-v2:22.1.0")
}
