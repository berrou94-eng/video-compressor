plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "ma.berrou.tunnelbridge"
    compileSdk = 35

    defaultConfig {
        applicationId = "ma.berrou.tunnelbridge"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }
}
