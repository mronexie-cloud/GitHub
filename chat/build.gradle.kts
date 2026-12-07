plugins {
    id("com.android.application")
}

android {
    namespace = "com.zlc.chat"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.zlc.chat"
        minSdk = 24
        targetSdk = 34
        versionCode = 10
        versionName = "1.9"
        // built-in key for online speech-to-text, taken from the GROQ_KEY Actions secret at build time
        resValue("string", "stt_key", (System.getenv("GROQ_KEY") ?: "").filter { it.isLetterOrDigit() || it == '_' || it == '-' })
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
