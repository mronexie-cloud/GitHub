plugins {
    id("com.android.application")
}

// 卡包記賬 native (Android Views, no web page). Test build: own app id and sample data, so it sits beside the
// current app and never touches its records.
android {
    namespace = "com.zlc.kabao.nat"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.zlc.kabao"
        minSdk = 24
        targetSdk = 34
        versionCode = 26
        versionName = "2.2.3"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    // preview: own app id and sample data, sits beside the old app. full: replaces the old app (same id and key)
    // and brings its data over on first start.
    flavorDimensions += "app"
    productFlavors {
        create("preview") {
            dimension = "app"
            applicationId = "com.zlc.kabao.preview"
            versionNameSuffix = "-試用9"
            resValue("string", "app_name", "卡包原生試用")
        }
        create("full") {
            dimension = "app"
            resValue("string", "app_name", "卡包記賬")
        }
    }

    // the bill readers (CSV, Excel, PDF) are shared with the web version
    sourceSets["main"].assets.srcDirs("src/main/assets", "../kabao/src/main/assets")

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

dependencies {
    // on-device Chinese + Latin text recognition for statement screenshots (model inside the APK, works offline)
    implementation("com.google.mlkit:text-recognition-chinese:16.0.1")
}
