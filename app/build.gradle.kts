
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.chickenroadobserver"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.chickenroadobserver"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "0.2"
    }
}
