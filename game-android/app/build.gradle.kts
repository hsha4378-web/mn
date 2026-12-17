plugins {
    id("com.android.application")
}

android {
    namespace = "com.mn.monsters"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.mn.monsters"
        minSdk = 24
        targetSdk = 36
        versionCode = 3
        versionName = "1.2.0"
    }

    // The game itself is the web page in ../../game (the same file as the web version),
    // packed into the APK so it works offline.
    sourceSets["main"].assets.srcDir("../../game")

    signingConfigs {
        // A fixed key kept in the repository, so every build (local or CI) has the same
        // signature and a new APK installs as an update over the old one.
        create("game") {
            storeFile = file("../game.keystore")
            storePassword = "monsters"
            keyAlias = "game"
            keyPassword = "monsters"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("game")
        }
        debug {
            signingConfig = signingConfigs.getByName("game")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
