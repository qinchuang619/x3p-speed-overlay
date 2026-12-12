plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.x3p.speedoverlay"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.x3p.speedoverlay"
        minSdk = 29          // AAOS 10+
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        viewBinding = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.lifecycle:lifecycle-service:2.8.4")
    // CarPropertyManager 由 android.car 提供。AAOS 系统镜像自带 android.car.jar，
    // 普通 SDK 需通过 platform SDK 或厂商 SDK 引入；见 ai-bootstrap.md「先决条件」。
    compileOnly(files("libs/android.car.jar"))
}
