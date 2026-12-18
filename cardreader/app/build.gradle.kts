import java.net.URI

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.fawj3.cardreader"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.fawj3.cardreader"
        minSdk = 26
        targetSdk = 36
        versionCode = 4
        versionName = "1.4.0"
    }

    // a small APK per CPU type (arm64 = all recent phones, e.g. Galaxy S22) plus one universal APK
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = true
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // signed with the debug key so the APK installs directly on a phone
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    androidResources { noCompress += "traineddata" }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions { unitTests.isReturnDefaultValues = true }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

// The Arabic Tesseract model (12 MB, tessdata_best) is not stored in git: it is downloaded once
// into .tessdata/ and packaged as a generated asset (assets/tessdata/ara.traineddata).
abstract class DownloadTessdata : DefaultTask() {
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction fun run() {
        val out = outputDir.get().file("tessdata/ara.traineddata").asFile
        if (out.exists() && out.length() > 1_000_000) return
        out.parentFile.mkdirs()
        val tmp = File(out.path + ".part")
        URI("https://raw.githubusercontent.com/tesseract-ocr/tessdata_best/main/ara.traineddata")
            .toURL().openStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
        check(tmp.length() > 1_000_000) { "ara.traineddata download incomplete" }
        tmp.renameTo(out)
    }
}

val downloadTessdata = tasks.register<DownloadTessdata>("downloadTessdata") {
    outputDir.set(rootProject.layout.projectDirectory.dir(".tessdata"))
}

androidComponents {
    onVariants { v -> v.sources.assets?.addGeneratedSourceDirectory(downloadTessdata, DownloadTessdata::outputDir) }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.06.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
    implementation("androidx.navigation:navigation-compose:2.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")

    // storage + background work
    implementation("androidx.room:room-runtime:2.7.2")
    implementation("androidx.room:room-ktx:2.7.2")
    ksp("androidx.room:room-compiler:2.7.2")
    implementation("androidx.work:work-runtime-ktx:2.10.2")
    implementation("androidx.security:security-crypto:1.1.0")
    implementation("androidx.exifinterface:exifinterface:1.4.1")
    implementation("androidx.biometric:biometric:1.1.0")
    // Ed25519 verification of activation codes (minSdk 26 has no platform Ed25519)
    implementation("org.bouncycastle:bcprov-jdk18on:1.80")

    // OCR: Latin/digits on-device (ML Kit, bundled model) + Arabic script (Tesseract, offline)
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("com.github.adaptech-cz.tesseract4android:tesseract4android-openmp:4.9.0")

    // camera
    implementation("androidx.camera:camera-camera2:1.4.2")
    implementation("androidx.camera:camera-lifecycle:1.4.2")
    implementation("androidx.camera:camera-view:1.4.2")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
