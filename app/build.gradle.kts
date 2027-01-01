plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.gms.google-services")
}

android {
    namespace = "com.kinpin.messenger"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.kinpin.messenger"
        minSdk = 26
        targetSdk = 35
        versionCode = (project.findProperty("appVersionCode") as? String)?.toIntOrNull() ?: 30002
        versionName = (project.findProperty("appVersionName") as? String) ?: "0.3.0-alpha.2"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    val ciKeystorePath = System.getenv("SIGNING_KEYSTORE_PATH")
    val ciKeystorePass = System.getenv("SIGNING_KEYSTORE_PASSWORD")
    val ciKeyAlias = System.getenv("SIGNING_KEY_ALIAS")
    val ciKeyPass = System.getenv("SIGNING_KEY_PASSWORD")
    val hasPersistentSigning = !ciKeystorePath.isNullOrBlank() &&
        !ciKeystorePass.isNullOrBlank() &&
        !ciKeyAlias.isNullOrBlank() &&
        !ciKeyPass.isNullOrBlank()

    signingConfigs {
        if (hasPersistentSigning) {
            create("kinpin") {
                storeFile = file(ciKeystorePath!!)
                storePassword = ciKeystorePass
                keyAlias = ciKeyAlias
                keyPassword = ciKeyPass
            }
        }
    }

    buildTypes {
        debug {
            if (hasPersistentSigning) {
                signingConfig = signingConfigs.getByName("kinpin")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasPersistentSigning) {
                signingConfig = signingConfigs.getByName("kinpin")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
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
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    // Core AndroidX
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-splashscreen:1.0.1")

    // Jetpack Compose + Material 3
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.8.5")

    // Firebase (Auth + Firestore Enterprise named DB)
    val firebaseBom = platform("com.google.firebase:firebase-bom:33.7.0")
    implementation(firebaseBom)
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-messaging")

    // Credential Manager for native Google Sign-In
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")

    // QR Code generation (pure Java, tiny & zero Android bloat)
    implementation("com.google.zxing:core:3.5.3")

    // CameraX (for QR scanning preview)
    val cameraxVersion = "1.4.1"
    implementation("androidx.camera:camera-core:$cameraxVersion")
    implementation("androidx.camera:camera-camera2:$cameraxVersion")
    implementation("androidx.camera:camera-lifecycle:$cameraxVersion")
    implementation("androidx.camera:camera-view:$cameraxVersion")
    implementation("com.google.guava:guava:33.3.1-android")

    // Image loading
    implementation("io.coil-kt:coil-compose:2.7.0")

    // WebRTC for real-time 1:1 voice and video calls
    implementation("io.getstream:stream-webrtc-android:1.3.10")

    // Debug tooling
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
