plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dev.fit3companion"
    compileSdk = 34

    defaultConfig {
        applicationId = "dev.fit3companion"
        minSdk = 26
        targetSdk = 34
        versionCode = 11
        versionName = "0.3.4"
    }

    // A fixed, public debug key: every build (local or GitHub Actions) has the same signature, so a new
    // APK installs over the old one. It is not a secret and must never sign anything but this debug app.
    signingConfigs {
        getByName("debug") {
            storeFile = file("../debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    buildTypes {
        getByName("debug") { signingConfig = signingConfigs.getByName("debug") }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")   // the real org.json for unit tests (android.jar only has stubs)
}
