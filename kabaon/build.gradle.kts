plugins {
    id("com.android.application")
}

// 卡包記賬 native (Android Views, no web page). Test build: own app id and sample data, so it sits beside the
// current app and never touches its records.
android {
    namespace = "com.zlc.kabao.nat"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.zlc.kabao.preview"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "2.0-試用1"
    }

    signingConfigs {
        getByName("debug") {
            storeFile = rootProject.file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
