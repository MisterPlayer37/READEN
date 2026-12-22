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
        versionCode = 6
        versionName = "0.1.5-beta"

        ndk {
            abiFilters += listOf("armeabi-v7a")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
}
