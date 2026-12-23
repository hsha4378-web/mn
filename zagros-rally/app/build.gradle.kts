plugins { id("com.android.application") }

android {
    namespace = "com.mn.zagrosrally"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.mn.zagrosrally"
        minSdk = 26
        targetSdk = 36
        versionCode = 15
        versionName = "3.8.0"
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
