import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "app.efitmi.android"

    // The Android API the code is *compiled against*. It is not the oldest
    // phone we support (minSdk) or the behaviour we opt into (targetSdk).
    // Current Compose and core-ktx need API 37.1 or newer to compile.
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "app.efitmi"
        // 28 (Android 9) is where ImageDecoder appears; it reads a photo and
        // applies the camera's rotation flag for us.
        minSdk = 28
        targetSdk = 36
        versionCode = 2
        versionName = "0.2.0"

        // The segmentation engine is a ~15-20 MB native library per CPU type.
        // Keep the two 64-bit kinds: arm64-v8a (every current phone) and
        // x86_64 (the emulator on an Intel/AMD PC). Both are built for 16 KB
        // memory pages, which newer phones use. The 32-bit builds are not, so
        // dropping them removes the one library that could fail to load.
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }

    buildFeatures { compose = true }

    // Same Java level as :core, so the two compile to compatible bytecode.
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

dependencies {
    // The measurement code, exactly as validated on BodyM.
    implementation(project(":core"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.core.ktx)

    // The in-app camera (CameraX): live preview and taking the photo.
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)

    // Person segmentation. The model ships inside the library, so photos are
    // processed on the phone and nothing is downloaded or uploaded.
    implementation(libs.mlkit.segmentation.selfie)
    implementation(libs.kotlinx.coroutines.play.services)

    // Plain-JVM tests: no phone or emulator needed.
    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test.junit)
}
