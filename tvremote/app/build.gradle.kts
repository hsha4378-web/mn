plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.mn.kurdcast"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.mn.kurdcast"
        minSdk = 21
        targetSdk = 36
        // raise versionCode with every release: the phone updates the TV only to a newer version
        versionCode = 16
        versionName = "2.13"
    }

    // A fixed key (kept out of git) so a new APK installs over the old one; without it, the debug key.
    val keyFile = file("kurdcast.keystore")
    signingConfigs {
        create("kurdcast") {
            storeFile = keyFile
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    val signing = if (keyFile.exists()) signingConfigs.getByName("kurdcast") else signingConfigs.getByName("debug")

    buildTypes {
        debug { signingConfig = signing }
        release {
            isMinifyEnabled = false
            signingConfig = signing
        }
    }

    // same app and key; the phone's APK leaves out what only a TV box needs (src/phone/AndroidManifest.xml)
    flavorDimensions += "device"
    productFlavors {
        create("tv") { dimension = "device" }
        create("phone") { dimension = "device" }
    }

    // one APK per CPU type keeps the download small (VLC is large), plus one universal APK for any device
    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            isUniversalApk = true
        }
    }
    packaging { jniLibs { useLegacyPackaging = true } }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures { buildConfig = true }
}

dependencies {
    val media3 = "1.8.0"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-exoplayer-hls:$media3")
    implementation("androidx.media3:media3-exoplayer-dash:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    implementation("androidx.media3:media3-transformer:$media3")
    implementation("androidx.media3:media3-effect:$media3")
    implementation("org.nanohttpd:nanohttpd:2.3.1")
    implementation("org.nanohttpd:nanohttpd-websocket:2.3.1")
    // second player for files ExoPlayer cannot play (DTS/AC3 sound, old boxes without HEVC, odd containers)
    implementation("org.videolan.android:libvlc-all:3.6.2")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.media:media:1.7.0")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("androidx.webkit:webkit:1.14.0")
    implementation("com.google.android.material:material:1.12.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
