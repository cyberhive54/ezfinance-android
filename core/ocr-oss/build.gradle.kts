plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.ezfinance.core.ocr.oss"
    compileSdk = 37
    compileSdkMinor = 1

    defaultConfig {
        minSdk = 31
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    api(project(":core:ocr-api"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.tess.two)
}
