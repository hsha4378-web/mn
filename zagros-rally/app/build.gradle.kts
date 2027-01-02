plugins { id("com.android.application") }

android {
    namespace = "com.mn.zagrosrally"
    compileSdk = 36
    defaultConfig {
        // -Ppub: the game for other people (My Town). Same code; the page is told with "?pub", see MainActivity and js/bank.js
        applicationId = if (project.hasProperty("coins")) "com.mn.mytown.coins" else if (project.hasProperty("pub")) "com.mn.mytown" else "com.mn.zagrosrally"
        // three apps on one phone must not be mistaken for each other: each has its own name and picture
        manifestPlaceholders["label"] = if (project.hasProperty("pub")) "My Town" else "گەڕانی من"
        manifestPlaceholders["icon"] = if (project.hasProperty("pub")) "@mipmap/ic_launcher" else "@mipmap/ic_launcher_own"
        minSdk = 26
        targetSdk = 36
        // games: a later full APK keeps code 39, so that one and the same update serves it and the 8.20.0 ones (tools/publish.py --also)
        versionCode = if (project.hasProperty("coins")) 43 else 39
        versionName = if (project.hasProperty("coins")) "8.38.0" else "8.78.5"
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

// -Pcoins: a small app of its own, the owner's control app: its page, and of the game only what that page needs
if (project.hasProperty("coins")) {
    val web = layout.buildDirectory.dir("coinsAssets")
    val pack = tasks.register<Sync>("coinsAssets") {
        from("src/coins/www") { into("www") }
        from("src/main/assets/www") { include("js/cloud.js", "js/bank.js", "js/model.js", "js/three.module.min.js", "js/three-LICENSE.txt", "cloud.json", "fonts/vazirmatn-*.ttf", "fonts/marhey-700.ttf"); into("www") }
        into(web)
    }
    android.sourceSets.getByName("main") {
        assets.setSrcDirs(listOf(web))
        manifest.srcFile("src/coins/AndroidManifest.xml")
    }
    tasks.named("preBuild") { dependsOn(pack) }
}

dependencies { implementation("com.google.android.gms:play-services-auth:21.3.0") }
