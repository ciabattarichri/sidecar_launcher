plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "dev.vq.sidecarlauncher"
    compileSdk = 37

    defaultConfig {
        applicationId = "dev.vq.sidecarlauncher"
        minSdk = 33
        targetSdk = 36
        versionCode = 13
        versionName = "0.6.5"
    }
    buildTypes {
        release {
            // R8 + resource shrinking: Compose runs several times faster than in debug.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Same key as debug so it installs over the existing app (personal sideload).
            signingConfig = signingConfigs.getByName("debug")
            // Names and line numbers kept: the crash log users share stays readable.
            proguardFiles("proguard-rules.pro")
        }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.12.4")
    implementation("androidx.core:core-ktx:1.19.0")
    // Material You colour utilities (palettes from a seed colour); R8 strips the rest.
    implementation("com.google.android.material:material:1.10.0")
}
