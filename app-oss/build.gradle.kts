import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.ezfinance.oss"
    compileSdk = 37
    compileSdkMinor = 1

    defaultConfig {
        applicationId = "com.ezfinance.oss"
        minSdk = 31
        targetSdk = 34
        versionCode = 16
        versionName = "0.3.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
        }
        debug {
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }
    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    implementation(project(":app-shared"))
    implementation(project(":premium:oss"))
    implementation(project(":core:ocr-oss"))
}
