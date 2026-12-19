plugins {
    id("com.android.application")
}

android {
    namespace = "com.readen.legacy"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.readen.legacy"
        minSdk = 19
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0-legacy"

        ndk {
            abiFilters += listOf("armeabi-v7a")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
}
