plugins { id("com.android.application") }

android {
    namespace = "com.mn.zagrosrally"
    compileSdk = 36
    defaultConfig {
        // -Ppub: the game for other people (My Town). Same code; the page is told with "?pub", see MainActivity and js/bank.js
        applicationId = if (project.hasProperty("pub")) "com.mn.mytown" else "com.mn.zagrosrally"
        manifestPlaceholders["label"] = if (project.hasProperty("pub")) "My Town" else "@string/app_name"
        minSdk = 26
        targetSdk = 36
        versionCode = 31
        versionName = "8.12.0"
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            // signed with the debug key so the APK can be installed directly on a phone
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies { implementation("com.google.android.gms:play-services-auth:21.3.0") }
