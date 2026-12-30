plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.ldlywt.hkbuseta"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ldlywt.hkbuseta"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "2.0.0"
        // Only ship the three app languages; strips library translations.
        resConfigs("en", "zh-rCN", "zh-rHK")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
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
        compose = true
    }
    // Per-ABI split APKs: MapLibre's native lib is 11.4 MB (arm64) /
    // 8.3 MB (armeabi-v7a) uncompressed, so a single-ABI APK is several
    // MB smaller than the universal one. Universal APK is still built
    // for direct sharing. Debug on an x86_64 emulator: pass -PnoSplits.
    splits {
        abi {
            isEnable = !project.hasProperty("noSplits")
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = true
        }
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        jniLibs {
            // Compress native libs inside the APK (extracted at install).
            // Smaller download than page-aligned uncompressed storage;
            // AAB distribution overrides this per-device anyway.
            useLegacyPackaging = true
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    // ui-graphics comes transitively via ui/material3; no explicit dep.
    implementation("androidx.compose.material3:material3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Modern networking stack: Retrofit + OkHttp + Kotlinx Serialization.
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-kotlinx-serialization:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")

    // MapLibre (same map engine as the web version). No Firebase, no
    // ads/analytics. Tiles come from OpenFreeMap (OpenStreetMap data).
    implementation("org.maplibre.gl:android-sdk:11.8.0")
}
