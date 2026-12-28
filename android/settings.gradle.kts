pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // Google's copy of Maven Central: used when Maven Central refuses (rate limit)
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
    }
}
rootProject.name = "IPCamViewer"
include(":app")
