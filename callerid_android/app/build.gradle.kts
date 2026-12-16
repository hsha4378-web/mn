plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "krd.fawj3.callerid"
    compileSdk = 34

    defaultConfig {
        applicationId = "krd.fawj3.callerid"
        minSdk = 26
        targetSdk = 34
        versionCode = 2
        versionName = "2.0"
    }

    // Same key for every build so updates install over the old app without losing data.
    // signing/debug.keystore is git-ignored: keep a copy of it safe.
    val sharedKey = rootProject.file("signing/debug.keystore")
    if (sharedKey.exists()) signingConfigs.getByName("debug") { storeFile = sharedKey }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    androidResources { noCompress += listOf("vcf") }
}

// No libraries: only the Android framework and the Kotlin standard library.
