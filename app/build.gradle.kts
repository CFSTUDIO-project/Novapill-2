import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "app.novapill.android"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.novapill.android"
        minSdk = 26
        targetSdk = 36
        versionCode = 5
        versionName = "3.0.2"
    }

    signingConfigs {
        // Every build is signed with the same debug key, kept in this repository, so a new build installs over the
        // one before it and keeps the app's data. Android requires the same key for an update.
        // It is a public key with the usual debug passwords: it does not prove who built a file. To publish the
        // app for other people, sign a release build with a key of your own and keep that key out of the repository.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            // The release type is what the GitHub releases ship. It is not debuggable, which makes Compose animations
            // noticeably smoother than in the debug type, and nothing is shrunk or renamed, so nothing can break at
            // run time. It is signed with the same shared key as the debug type, so either one installs over the other.
            // That key is public. A build for a store needs a key of your own, kept out of this repository.
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    lint {
        abortOnError = false
        // The CI lint run reads the debug type; the release build does not stop to run the "vital" subset again.
        checkReleaseBuilds = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.datastore.preferences)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.animation)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)

    // The floating camera: preview, photo and video through CameraX's Camera2 backend.
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.video)
    implementation(libs.androidx.camera.view)

    // Optional integration: status detection only (never required).
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
