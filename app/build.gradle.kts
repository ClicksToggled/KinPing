plugins {
    id("com.android.application")
}

android {
    namespace = "com.kinping.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.kinping.app"
        minSdk = 27
        targetSdk = 36
        versionCode = 3
        versionName = "1.1.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
