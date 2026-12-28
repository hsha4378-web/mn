plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.mn.ipcamviewer"
    compileSdk = 36
    androidResources { noCompress += "tflite" }

    defaultConfig {
        applicationId = "com.mn.ipcamviewer"
        minSdk = 28
        targetSdk = 36
        versionCode = 5
        versionName = "2.3.0"
    }

    // one fixed key for every build: an update installs over the app only when it is signed with the same
    // key as the installed one (the key of the first APKs, 14 Dec 2026). The key is NOT in git (the repository
    // is public): put it at signing/ipcam.keystore before building an update. Without it the computer's
    // own debug key is used, and such an APK does not install over the published app.
    val ipcamKey = rootProject.file("signing/ipcam.keystore")
    signingConfigs {
        create("ipcam") {
            storeFile = if (ipcamKey.isFile) ipcamKey else file(System.getProperty("user.home") + "/.android/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("ipcam")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("ipcam")
        }
    }

    // one APK per CPU type keeps the download small (libVLC is large); plus one universal APK
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        // Robolectric's Android image: downloaded by Robolectric, or (-Probo.dir=<folder with the jar>) offline
        unitTests.all { t ->
            t.maxHeapSize = "2g"
            t.jvmArgs("-Djava.security.manager=allow")
            t.testLogging.showStandardStreams = true
            t.testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
            (project.findProperty("robo.dir") as String?)?.let { d ->
                t.systemProperty("robolectric.offline", "true")
                t.systemProperty("robolectric.dependency.dir", d)
            }
        }
    }
    packaging {
        jniLibs { useLegacyPackaging = true }
    }
}

dependencies {
    implementation("org.videolan.android:libvlc-all:3.7.8")
    // on-device AI: person / vehicle detection (EfficientDet-Lite0, COCO) and plate text reading
    implementation("com.google.mediapipe:tasks-vision:1.3.0")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("androidx.activity:activity-ktx:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("com.google.android.material:material:1.12.0")
    // fingerprint / face unlock for the PIN lock
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303") // real org.json for JVM tests
    // Android on the JVM: the app is started in a test to catch crashes at start
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
}
