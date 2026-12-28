plugins {
    id("com.android.application")
}

android {
    namespace = "com.zlc.kabao"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.zlc.kabao"
        minSdk = 24
        targetSdk = 34
        versionCode = 12
        versionName = "1.8.2"
        // The phone this is for is arm64; armeabi-v7a keeps older phones working. Cuts the ML Kit model's other copies.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    signingConfigs {
        getByName("debug") {
            storeFile = rootProject.file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // On-device Chinese + Latin text recognition for statement screenshots (model bundled in the APK, works offline).
    implementation("com.google.mlkit:text-recognition-chinese:16.0.1")
}
