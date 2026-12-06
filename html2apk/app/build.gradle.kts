import java.util.Properties

plugins {
    id("com.android.application")
}

// everything the user sets lives in ../app.properties
val cfg = Properties().apply {
    rootProject.file("app.properties").reader(Charsets.UTF_8).use { load(it) }
}

android {
    namespace = "com.html2apk.app"
    compileSdk = 36

    defaultConfig {
        applicationId = cfg.getProperty("appId", "com.myapp.html").trim()
        minSdk = 24
        targetSdk = 36
        versionCode = cfg.getProperty("versionCode", "1").trim().toInt()
        versionName = cfg.getProperty("versionName", "1.0").trim()
        resValue("string", "app_name", cfg.getProperty("appName", "My App").trim())
    }

    sourceSets {
        // the HTML project folder and icon.png are packed into the APK as-is
        getByName("main").assets.srcDirs(rootProject.file("build/www-assets"))
        getByName("main").res.srcDirs(rootProject.file("build/icon-res"))
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // signed with the debug key so the APK installs directly on a phone
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// copy www/ to assets/www/ so the app can serve it from /www/
val copyWww by tasks.registering(Sync::class) {
    from(rootProject.file("www"))
    into(rootProject.layout.buildDirectory.dir("www-assets/www"))
}
// icon.png -> launcher icon
val copyIcon by tasks.registering(Sync::class) {
    from(rootProject.file("icon.png")) { rename { "ic_launcher.png" } }
    into(rootProject.layout.buildDirectory.dir("icon-res/mipmap-xxxhdpi"))
}
tasks.named("preBuild") { dependsOn(copyWww, copyIcon) }

dependencies {
    implementation("androidx.webkit:webkit:1.12.1")
}
